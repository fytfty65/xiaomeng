package com.omniroute.app.core.data

import android.content.Context
import androidx.work.*
import com.google.gson.JsonParser
import com.omniroute.app.AppContainer
import com.omniroute.app.core.network.dto.TripPlanDto
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class SyncResult(
    val draft: RouteDatabase.Draft? = null,
    val conflict: TripPlanDto? = null,
    val reason: String? = null,
)

internal object RouteSync {
    private val mutex = Mutex()
    val changes = MutableSharedFlow<String>(extraBufferCapacity = 8)

    suspend fun commit(
        context: Context,
        container: AppContainer,
        trip: TripPlanDto,
        day: Int,
        content: String,
    ): SyncResult =
        withContext(Dispatchers.IO) {
            val draft =
                RouteDatabase.Draft().apply {
                    owner = requireNotNull(container.authRepository.user?.id)
                    require(
                        owner.isNotBlank() && (trip.userId.isNullOrBlank() || owner == trip.userId)
                    )
                    this.trip = trip.id
                    this.day = day
                    base = trip.content
                    revision = UUID.randomUUID().toString()
                    this.content = content
                }
            mutex.withLock { RouteDatabase.open(context).put(draft) }
            val request =
                OneTimeWorkRequestBuilder<RouteSyncWorker>()
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                    )
                    .setInitialDelay(20, java.util.concurrent.TimeUnit.SECONDS)
                    .setInputData(workDataOf("owner" to draft.owner, "trip" to draft.trip))
                    .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    "route:" + draft.owner + ":" + trip.id,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            sync(context, container, draft)
        }

    suspend fun sync(
        context: Context,
        container: AppContainer,
        draft: RouteDatabase.Draft,
    ): SyncResult =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val dao = RouteDatabase.open(context)
                if (container.authRepository.user?.id != draft.owner)
                    return@withLock SyncResult(draft, reason = "登录状态已变化")
                val stored = dao.get(draft.owner, draft.trip)
                if (stored?.revision != draft.revision) return@withLock SyncResult(stored)
                val repo = container.planningRepository
                fun same(a: String, b: String) =
                    a == b || JsonParser.parseString(a) == JsonParser.parseString(b)
                try {
                    val server = repo.getTrip(draft.trip)
                    if (!same(server.content, draft.content)) {
                        if (!same(server.content, draft.base))
                            return@withLock SyncResult(draft, server)
                        if (container.authRepository.user?.id != draft.owner)
                            return@withLock SyncResult(draft)
                        repo.updateTripContent(draft.trip, draft.content)
                        val saved = repo.getTrip(draft.trip)
                        if (!same(saved.content, draft.content))
                            return@withLock SyncResult(draft, saved)
                    }
                    dao.remove(draft.owner, draft.trip, draft.revision)
                    SyncResult()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    SyncResult(draft, reason = e.message)
                }
            }
        }

    suspend fun discard(context: Context, draft: RouteDatabase.Draft) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                RouteDatabase.open(context).remove(draft.owner, draft.trip, draft.revision)
            }
        }
}

class RouteSyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val owner = inputData.getString("owner") ?: return@withContext Result.failure()
            val id = inputData.getString("trip") ?: return@withContext Result.failure()
            val draft =
                RouteDatabase.open(applicationContext).get(owner, id)
                    ?: return@withContext Result.success()
            val container = AppContainer(applicationContext)
            // A cold worker has a saved token but no in-memory profile. Never write
            // across accounts when the user switches during an offline period.
            val user =
                runCatching { container.authRepository.loadProfile() }.getOrNull()
                    ?: return@withContext if (runAttemptCount < 6) Result.retry()
                    else Result.failure()
            if (user.id != owner) return@withContext Result.success()
            val result = RouteSync.sync(applicationContext, container, draft)
            if (result.draft == null) RouteSync.changes.emit(id)
            if (result.draft != null && result.conflict == null && runAttemptCount < 6)
                Result.retry()
            else Result.success()
        }
}
