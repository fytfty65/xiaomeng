package com.omniroute.app.feature.trip

import com.omniroute.app.core.ui.theme.spatialIsland
import com.omniroute.app.core.planning.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import com.omniroute.app.core.ui.theme.world

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.omniroute.app.core.ui.theme.LocalJourneySeason
import com.omniroute.app.core.ui.theme.edition
import androidx.compose.foundation.layout.*
import com.omniroute.app.core.ui.components.CoverBack
import com.omniroute.app.core.ui.components.CoverStatusShade
import androidx.compose.material3.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import com.omniroute.app.core.ui.components.ItineraryDayPicker
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.omniroute.app.core.ui.theme.LocalAppPalette
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.omniroute.app.AppContainer
import com.omniroute.app.R
import com.omniroute.app.core.planning.TripItinerary
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.ui.ContentMaxWidth
import com.omniroute.app.core.ui.components.ItineraryDayCard
import com.omniroute.app.core.ui.wheelScroll
import com.omniroute.app.feature.auth.ErrorBg
import com.omniroute.app.feature.auth.ErrorFg
import com.omniroute.app.feature.auth.InlineBanner
import com.omniroute.app.feature.plan.RouteEditorScreen

/**
 * 行程详情页：多端同步数据展示与按天动线预览
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TripDetailScreen(
    focus:String="",
    container: AppContainer,
    tripId: String,
    onReplanNode: (String, String) -> Unit,
    onOpenJourney: () -> Unit,
    onOpenBudget: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // 页面状态统一由 ViewModel 持有：旋转、进程重建都不会丢弹窗与编辑草稿。
    val viewModel: TripDetailViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                TripDetailViewModel(
                    container,
                    createSavedStateHandle(),
                    context.applicationContext,
                    tripId,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshTools() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                TripDetailEvent.Deleted -> onDeleted()
                is TripDetailEvent.Message ->
                    Toast.makeText(context, event.text, Toast.LENGTH_LONG).show()
            }
        }
    }

    val trip = state.trip
    var panel by rememberSaveable(tripId) { mutableStateOf(focus) }
    val d=panel.split(":").getOrNull(1)?.toIntOrNull()?:1
    val index=panel.split(":").getOrNull(2)?.toIntOrNull()?:0
    val user=container.authRepository.user?.id.orEmpty()
    val prefs=remember{context.getSharedPreferences("active-route",Context.MODE_PRIVATE)}
    var pinned by remember{mutableStateOf(prefs.getString(user,null)==tripId)}
    fun closePanel(){
        if(focus.isNotEmpty() && panel==focus) onBack() else panel=""
    }
    LaunchedEffect(trip,panel,state.pending){
        if(trip!=null && panel.startsWith("edit:") && !state.editorOpen && state.pending==null){
            viewModel.openEditor()
            panel="editing:"+d
        }
    }
    if(state.pending?.draft!=null){
        OfflineRoute(state.pending!!,state.actionBusy,viewModel::loadBaseMap,onBack,viewModel::retry,viewModel::discard){latest->
            viewModel.commit(state.pending!!.draft!!.content,state.pending!!.draft!!.day,latest)
        }
        return
    }
    val copy = state.offlineTrip
    if (trip == null && copy != null && user.isNotBlank()) {
        OfflineLibrary(user, listOf(copy), state.loading, viewModel::load, "返回行程", onBack)
        return
    }
    if(panel == "stay" && trip != null) {
        StayPlanner(container, trip, close = ::closePanel)
        return
    }
    if(state.editorOpen && trip!=null){
        RouteEditorScreen(city=trip.destCity,nodes=state.editorNodes,
            dayCount=maxOf(trip.days,state.editorNodes.maxOfOrNull{it.day}?:1,1),notes=state.editorNotes,
            onNoteChange=viewModel::onNoteChange,loadBaseMap=viewModel::loadBaseMap,
            onClose={viewModel.closeEditor();if(focus.startsWith("edit:"))onBack() else panel=""},
            onApply=viewModel::applyEdits,initialDay=d,date=trip.start(),
            onVisit={day,i->viewModel.closeEditor();panel="stop:"+day+":"+i})
        if(state.actionBusy)LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding())
        return
    }
    if(trip!=null && panel.startsWith("stop:")){
        val stops=remember(trip,d){TripContentEditor.readNodes(trip.content).filter{it.day==d}}
        val stop=stops.getOrNull(index)
        if(stop!=null){
            VisitScreen(trip,stops,index,state,viewModel,onClose=::closePanel,
                next={viewModel.clearCard();panel="stop:"+d+":"+(index+1)},
                route={viewModel.clearCard();panel="edit:"+d},
                more={
                    TripItinerary.parse(trip.content).days.firstOrNull{it.dayNumber==d}?.items?.getOrNull(index)?.let{
                        viewModel.openItem(d,it)
                    }
                })
            if(state.actionItem==null)return
        }
    }

    if(!panel.startsWith("stop:") || state.actionItem==null) Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // 平板/扩展屏上限制正文宽度，行程卡片不再被拉成长条。
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = ContentMaxWidth)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
        ) {
            val share: () -> Unit = {
                val shareText = trip?.let { buildTripShareText(context, it) }.orEmpty()
                if (shareText.isBlank()) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.trip_share_empty),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, trip?.title.orEmpty())
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(
                        Intent.createChooser(
                            send,
                            context.getString(R.string.trip_share_chooser),
                        ),
                    )
                }
            }
            val toolbar: @Composable () -> Unit = {
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    CoverBack(onBack)
                    Box {
                        Surface(onClick = { menu = true }, enabled = trip != null && !state.actionBusy,
                            color = Color.Black.copy(alpha = 0.45f), shape = CircleShape) {
                            Text("•••", color = Color.White, modifier = Modifier.semantics { contentDescription = "更多行程操作" }
                                .padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            listOf(R.string.trip_share to share, R.string.trip_rename_desc to { viewModel.openRename() },
                                R.string.trip_delete_desc to { viewModel.openDelete() }).forEach { (label, act) ->
                                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { menu = false; act() })
                            }
                        }
                    }
                }
            }

            val itinerary = remember(trip?.content) {
                trip?.let { TripItinerary.parse(it.content) }
            }
            val listState = rememberLazyListState()
            var selectedDay by rememberSaveable(tripId) { mutableStateOf<Int?>(null) }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .wheelScroll(listState),
                contentPadding = PaddingValues(0.dp),
            ) {
                if (trip == null) {
                    item { Box(Modifier.fillMaxWidth().background(LocalJourneySeason.current.edition.anchor)) { toolbar() } }
                    item(key = "detail_state") {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).spatialIsland().padding(14.dp)) {
                            Spacer(modifier = Modifier.height(10.dp))
                            state.actionError?.let {
                                InlineBanner(text = it, bg = ErrorBg, fg = ErrorFg, icon = Icons.Filled.Warning)
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            when {
                                state.loading -> ShimmerLoadingView()
                                state.errorText != null -> RefinedErrorBlock(
                                    message = state.errorText.orEmpty(),
                                    onRetry = { viewModel.load() },
                                )
                            }
                        }
                    }
                } else {
                    item(key = "cover") { GuideCover(trip, toolbar) }
                    item(key = "detail_header") {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).spatialIsland().padding(14.dp)) {
                            Spacer(modifier = Modifier.height(10.dp))
                            state.actionError?.let {
                                InlineBanner(text = it, bg = ErrorBg, fg = ErrorFg, icon = Icons.Filled.Warning)
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            TextButton(onClick={
                                pinned=!pinned
                                if(pinned)prefs.edit().putString(user,tripId).apply() else prefs.edit().remove(user).apply()
                            }){Text(if(pinned)"✓ 已设为当前旅程 · 取消置顶" else "设为首页当前旅程",color=LocalAppPalette.current.ink)}
                            TripDetailHeader(
                                trip = trip,
                                summary = itinerary?.summary,
                                hasContent = itinerary?.hasContent() == true,
                                daysCount = itinerary?.days?.size ?: 0,
                                journeyProgress = state.journeyProgress,
                                budgetProgress = state.budgetProgress,
                                onEditRoute = { viewModel.openEditor() },
                                onOpenJourney = onOpenJourney,
                                onOpenBudget = onOpenBudget,
                            )
                        }
                    }
                    item(key = "stay_and_checks") {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            StayEntry(container, trip) { panel = "stay" }
                            DepartureChecks(trip.content)
                        }
                    }
                    // 最多 30 天也只在可视范围内组合卡片；dayNumber 作为稳定 key 避免滚动时重建。
                    if (itinerary != null && itinerary.hasContent()) {
                        stickyHeader(key = "day_picker") {
                            Box(Modifier.fillMaxWidth().background(LocalAppPalette.current.surface)
                                .then(if (listState.firstVisibleItemIndex >= 3) Modifier.statusBarsPadding() else Modifier)
                                .padding(horizontal = 20.dp)) {
                                Column {
                                    ItineraryDayPicker(itinerary.days.map { it.dayNumber }, selectedDay, { selectedDay = it }, overview = true)
                                    if (itinerary.days.any { day -> day.items.any { it.isEstimated && it.priceLabel != null } }) {
                                        Text("费用含估算，以实际价格为准", color = LocalAppPalette.current.muted,
                                            fontSize = 11.sp, modifier = Modifier.padding(bottom = 7.dp))
                                    }
                                }
                            }
                        }
                        items(
                            items = itinerary.days.filter { selectedDay == null || it.dayNumber == selectedDay },
                            key = { day -> "detail_day_${day.dayNumber}" },
                        ) { day ->
                            Column {
                                ItineraryDayCard(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    day = day,
                                    showEstimatedNote = false,
                                    isBooked = { item ->
                                        state.bookingMarks.isBooked(day.dayNumber, item.name.orEmpty(), item.visitKey)
                                    },
                                    onItemClick = { item -> panel="stop:"+day.dayNumber+":"+day.items.indexOf(item) },
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
                item(key = "detail_bottom") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
        CoverStatusShade()
    }

    if (state.renameOpen && trip != null) {
        RenameTripDialog(
            draft = state.renameDraft,
            busy = state.actionBusy,
            errorText = state.actionError,
            onDraftChange = { viewModel.onRenameDraftChange(it) },
            onConfirm = { viewModel.rename() },
            onDismiss = { viewModel.dismissRename() },
        )
    }

    if (state.deleteOpen && trip != null) {
        DeleteTripDialog(
            title = tripTitle(context, trip),
            busy = state.actionBusy,
            errorText = state.actionError,
            onConfirm = { viewModel.delete() },
            onDismiss = { viewModel.dismissDelete() },
        )
    }

    // 行程节点操作闭环：官方预订、导航、地址复制、日历、已预订、重新规划
    val item = state.actionItem
    if (trip != null && item != null) {
        TripItemActionSheet(
            item = item,
            city = trip.destCity,
            isBooked = state.bookingMarks.isBooked(state.actionDay, item.name.orEmpty(), item.visitKey),
            onOpenBooking = {
                val url = item.bookingUrl.orEmpty()
                val ok = openExternal(context, url)
                if (!ok) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.trip_open_booking_error),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onNavigate = {
                val ok = navigateToItem(context, item)
                if (!ok) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.trip_navigate_error),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onCopyAddress = {
                val address = item.address.orEmpty()
                if (address.isBlank()) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.trip_no_address),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    copyText(context, address, context.getString(R.string.trip_label_address))
                }
            },
            onAddCalendar = {
                val ok = addToCalendar(context, item)
                if (!ok) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.trip_calendar_error),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onToggleBooked = {
                val nowBooked = viewModel.toggleBooked()
                Toast.makeText(
                    context,
                    context.getString(
                        if (nowBooked) {
                            R.string.trip_booked_marked
                        } else {
                            R.string.trip_booked_unmarked
                        },
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onReplan = {
                onReplanNode(trip.destCity.orEmpty(), item.name)
            },
            onDismiss = { viewModel.dismissItem() },
        )
    }
}

/** 生成纯文本快照用于系统分享，不依赖后端新增分享接口。 */
private fun buildTripShareText(context: Context, trip: TripPlanDto): String {
    val itinerary = TripItinerary.parse(trip.content)
    if (!itinerary.hasContent()) return ""
    val builder = StringBuilder()
    val title = trip.title?.takeIf { it.isNotBlank() }
        ?: itinerary.city?.takeIf { it.isNotBlank() }
        ?: trip.destCity.orEmpty()
    if (title.isNotBlank()) {
        builder.append(title).append('\n')
    }
    itinerary.days.forEach { day ->
        builder.append('\n')
            .append(context.getString(R.string.trip_share_day, day.dayNumber))
            .append('\n')
        day.items.forEach { item ->
            builder.append("· ")
            val time = item.time
            if (!time.isNullOrBlank()) {
                builder.append(time).append(' ')
            }
            builder.append(item.name.orEmpty())
            if (item.durationMinutes > 0) {
                builder.append(context.getString(R.string.trip_share_duration, item.durationMinutes))
            }
            builder.append('\n')
        }
    }
    builder.append('\n').append(context.getString(R.string.trip_share_footer))
    return builder.toString()
}
