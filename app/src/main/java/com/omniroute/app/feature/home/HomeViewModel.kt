package com.omniroute.app.feature.home

import android.content.Context
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.data.RouteDatabase
import com.omniroute.app.core.data.RouteSync
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omniroute.app.AppContainer
import com.omniroute.app.R
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.network.dto.UserDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 首页的完整可观察状态，旋转屏幕或短暂离开页面都不会丢失。 */
internal data class HomeUiState(
    val user: UserDto? = null,
    val loadingProfile: Boolean = true,
    val profileError: String? = null,
    val loggingOut: Boolean = false,
    val current: ActiveDay? = null,
    val hasDraft:String? = null,
    val trips: List<TripPlanDto> = emptyList(),
    val loadingTrips: Boolean = true,
    val tripsError: String? = null,
    val alerts: HomeAlerts? = null,
    val alertsUnavailable: Boolean = false,
    val refreshing: Boolean = false,
)

internal data class ActiveDay(val trip:TripPlanDto, val stops:List<RouteNode>, val position:Int, val day:Int)
internal data class HomeAlerts(val unreadCount: Int, val hasWarning: Boolean)
private val WarningSeverities = setOf("medium", "moderate", "high", "critical", "severe")

internal sealed interface HomeEvent {
    /** 退出登录完成：页面据此回到登录页。 */
    data object LoggedOut : HomeEvent
}

/**
 * 首页状态持有者。
 *
 * <p>页面只渲染 {@link HomeUiState} 并调用事件方法：旋转、分屏或从子页面返回
 * 都复用同一份数据，不再依赖 Composable 里的 remember。
 */
internal class HomeViewModel(
    private val container: AppContainer,
    private val context: Context,
    initialUser: UserDto?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        HomeUiState(user = initialUser ?: container.authRepository.user),
    )
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()
    private var alertsJob: Job? = null
    private var tripsJob: Job? = null

    init {
        loadProfile()
        viewModelScope.launch { RouteSync.changes.collect { requestTrips() } }
    }

    /** 下拉刷新：行程与未读数一起重拉，失败时保留旧列表只提示错误。 */
    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        val alerts = loadAlerts()
        val trips = requestTrips()
        viewModelScope.launch {
            trips.join()
            alerts.join()
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun loadProfile() {
        // 已有用户快照时后台刷新，不闪加载态。
        if (_state.value.user == null) _state.update { it.copy(loadingProfile = true) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { container.authRepository.loadProfile() }
            }
            outcome.onSuccess { user ->
                _state.update { it.copy(user = user, profileError = null, loadingProfile = false) }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        profileError = error.message ?: context.getString(R.string.home_error_profile),
                        loadingProfile = false,
                    )
                }
            }
        }
    }

    fun loadTrips() {
        requestTrips()
    }

    private fun active(trips:List<TripPlanDto>, owner:String): ActiveDay? {
        val prefs=context.getSharedPreferences("active-route",Context.MODE_PRIVATE)
        val pinned=prefs.getString(owner,null)
        val trip=trips.find { it.id == pinned } ?: trips.find { it.today()!=null } ?: return null
        val all=TripContentEditor.readNodes(trip.content)
        if (all.isEmpty()) return null
        val completed=runCatching { container.planningRepository.journeyState(trip.id).execution.states.orEmpty()
            .filter { it.status=="visited" || it.status=="skipped" }.map { it.nodeKey }.toSet()
        }.getOrNull() ?: prefs.getStringSet(owner+":"+trip.id,emptySet()).orEmpty()
        prefs.edit().putStringSet(owner+":"+trip.id,completed).apply()
        val day=trip.today() ?: all.filterNot { it.key in completed }.minOfOrNull { it.day } ?: all.last().day
        val stops=all.filter { it.day==day }
        if(stops.isEmpty()) return null
        return ActiveDay(trip,stops,stops.indexOfFirst { it.key !in completed },day)
    }

    private fun requestTrips(): Job {
        tripsJob?.cancel()
        _state.update { it.copy(loadingTrips = true) }
        return viewModelScope.launch {
            val owner=container.authRepository.user?.id.orEmpty()
            val draft = withContext(Dispatchers.IO) { RouteDatabase.open(context).latest(owner)?.trip }
            _state.update { it.copy(hasDraft=draft) }
            val outcome = withContext(Dispatchers.IO) {
                runCatching { container.planningRepository.listTrips() }
            }
            outcome.onSuccess { trips ->
                val activeDay=withContext(Dispatchers.IO){ active(trips,owner) }
                _state.update { it.copy(current=activeDay,trips = trips, tripsError = null, loadingTrips = false) }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        tripsError = error.message ?: context.getString(R.string.home_error_trips),
                        loadingTrips = false,
                    )
                }
            }
        }.also { tripsJob = it }
    }

    fun loadAlerts(): Job {
        alertsJob?.cancel()
        return viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { container.notificationRepository.unreadRiskNotifications() }
            }
            outcome.onSuccess { response ->
                val warning = response.notifications.any { item ->
                    val type = item.type.orEmpty().lowercase()
                    type.startsWith("weather") || type.startsWith("traffic") ||
                        item.severity?.lowercase() in WarningSeverities
                }
                val count = maxOf(response.unreadCount, response.notifications.size)
                _state.update { it.copy(alerts = HomeAlerts(count, warning), alertsUnavailable = false) }
            }.onFailure {
                _state.update { it.copy(alertsUnavailable = true) }
            }
        }.also { alertsJob = it }
    }

    fun logout() {
        if (_state.value.loggingOut) return
        _state.update { it.copy(loggingOut = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { container.authRepository.logout() } }
            _state.update { it.copy(loggingOut = false) }
            _events.emit(HomeEvent.LoggedOut)
        }
    }
}
