package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.data.datasource.LocalStorageDataSource
import ru.alcoserver.optimizer.common.domain.utils.DataError
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheStopReason
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanProgressState
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import kotlin.time.Clock
import kotlin.concurrent.Volatile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime

/**
 * Проход наполнения локального кэша: открытие/продолжение pass, построение
 * манифеста, загрузка документов и обновление списка неактивных из кэша.
 */
internal class ScanRunner(
    private val cache: ScanCacheRepository,
    private val manifest: ManifestBuilder,
    private val loader: DocumentLoader,
    private val firestoreDataSource: FirestoreDocumentDataSource,
    private val localStorageDataSource: LocalStorageDataSource,
    private val dispatchers: Dispatchers,
    private val state: ScanStateStore,
    private val inactiveReader: InactiveUserReader,
) {
    private val scanMutex = Mutex()
    private val control = PassControl()

    @Volatile
    private var passActive = false

    suspend fun startScan(maxReads: Int): EmptyResult<Error> = scanMutex.withLock {
        startScanLocked(maxReads, RefreshMode.None)
    }

    suspend fun startIncrementalRefresh(
        maxReads: Int,
        staleLimit: Int = 0,
    ): EmptyResult<Error> = scanMutex.withLock {
        startScanLocked(maxReads, RefreshMode.Incremental, staleLimit)
    }

    suspend fun startFullRefresh(maxReads: Int): EmptyResult<Error> = scanMutex.withLock {
        startScanLocked(maxReads, RefreshMode.Full)
    }

    private suspend fun startScanLocked(
        maxReads: Int,
        refreshMode: RefreshMode = RefreshMode.None,
        staleLimit: Int = 0,
    ): EmptyResult<Error> {
        // Сбрасываем намерение до перехода на IO: иначе быстрый Stop/Pause сразу после
        // старта мог быть перетёрт этим resume и проход продолжался бы вопреки нажатию.
        control.resume()
        passActive = true
        return try {
            withContext(dispatchers.io) {
            val effectiveMaxReads = maxReads.coerceAtLeast(1)
            try {
                if (!firestoreDataSource.isInitialized()) {
                    return@withContext Result.Error(ScanError.FirebaseNotInitialized)
                }

                val today = getTodayStart()
                val lastScanDate = localStorageDataSource.getLastScanDate().getOrNull() ?: 0L
                val readsToday = if (lastScanDate >= today) {
                    localStorageDataSource.getReadsUsedToday().getOrNull() ?: 0
                } else {
                    localStorageDataSource.setReadsUsedToday(0)
                    localStorageDataSource.setLastScanDate(today)
                    0
                }

                if (readsToday >= effectiveMaxReads) {
                    state.progress = state.progress.copy(
                        isScanning = false,
                        readsUsed = readsToday,
                        maxReads = effectiveMaxReads,
                        canScanToday = false,
                    )
                    return@withContext Result.Error(ScanError.DailyLimitReached)
                }

                passActive = true
                val reads = ScanReadCounter(
                    initialReads = readsToday,
                    maxReads = effectiveMaxReads,
                ) { used ->
                    localStorageDataSource.setReadsUsedToday(used)
                    cache.updateReads(readsUsed = used, readsToday = used)
                    state.progress = state.progress.copy(readsUsed = used)
                }
                val pass = cache.currentPass().getOrNull()
                if (pass == null || pass.status !in RESUMABLE_STATUSES) {
                    when (
                        val opened = cache.openPass(
                            readsDay = today,
                            readsToday = readsToday,
                            maxReads = effectiveMaxReads,
                        )
                    ) {
                        is Result.Error -> {
                            AppLog.log("[Scan] open pass failed: ${opened.error}")
                            passActive = false
                            return@withContext Result.Error(opened.error.toScanError())
                        }
                        is Result.Success -> Unit
                    }
                    // Новый проход: перечитать манифест, обновить структуру и заново
                    // прочитать все документы, чтобы освежить данные в кэше.
                    when (val reset = cache.resetCollectionsToPending()) {
                        is Result.Error -> {
                            AppLog.log("[Scan] reset collections failed: ${reset.error}")
                            passActive = false
                            return@withContext Result.Error(reset.error.toScanError())
                        }
                        is Result.Success -> Unit
                    }
                    when (val resetDocs = cache.markAllDocumentsPending()) {
                        is Result.Error -> {
                            AppLog.log("[Scan] reset documents failed: ${resetDocs.error}")
                            passActive = false
                            return@withContext Result.Error(resetDocs.error.toScanError())
                        }
                        is Result.Success -> Unit
                    }
                } else {
                    // Продолжение существующего прохода (paused/stopped/manifest/running):
                    // возвращаем статус running, чтобы прогресс и UI снова видели сканирование.
                    cache.resumePass()
                }

                when (val purged = cache.purgePhantomObjects()) {
                    is Result.Error -> AppLog.log("[Scan] purge phantoms failed: ${purged.error}")
                    is Result.Success -> if (purged.data > 0) AppLog.log("[Scan] purged phantoms: ${purged.data}")
                }
                when (val pruned = manifest.pruneDeadObjects()) {
                    is Result.Error -> AppLog.log("[Scan] prune dead objects failed: ${pruned.error}")
                    is Result.Success -> Unit
                }

                val current = cache.currentPass().getOrNull()
                if (current?.manifestAt == null) {
                    state.progress = state.progress.copy(
                        isScanning = true,
                        readsUsed = readsToday,
                        maxReads = effectiveMaxReads,
                        isComplete = false,
                        isManifestPhase = true,
                        manifestCurrentPath = "",
                        manifestCollectionsProcessed = 0,
                        manifestCollectionsTotal = 0,
                    )
                    val onManifestProgress: suspend (ManifestWalkProgress) -> Unit = { progress ->
                        state.progress = state.progress.copy(
                            isManifestPhase = true,
                            manifestCurrentPath = progress.currentPath,
                            manifestCollectionsProcessed = progress.collectionsProcessed,
                            manifestCollectionsTotal = progress.collectionsTotal,
                            objectsFound = progress.objectsFound,
                            calendarsFound = progress.calendarsFound,
                        )
                    }
                    when (val walked = manifest.walk(control, reads, onManifestProgress)) {
                        is Result.Error -> {
                            AppLog.log("[Scan] manifest walk failed: ${walked.error}")
                            passActive = false
                            state.progress = state.progress.copy(isScanning = false)
                            return@withContext Result.Error(walked.error.toScanError())
                        }

                        is Result.Success -> when (walked.data) {
                            WalkOutcome.Stopped -> {
                                finishStoppedPass()
                                passActive = false
                                state.progress = state.progress.copy(isScanning = false, isPaused = false)
                                return@withContext Result.Error(ScanError.ScanStopped)
                            }

                            WalkOutcome.Paused -> {
                                cache.pausePass()
                                passActive = false
                                state.progress = state.progress.copy(isScanning = false, isPaused = true)
                                return@withContext Result.Error(ScanError.ScanPaused)
                            }

                            WalkOutcome.LimitReached -> {
                                cache.finishPass(
                                    state = CachePassState.Stopped,
                                    stopReason = CacheStopReason.DailyLimit,
                                    finishedAt = Clock.System.now().toEpochMilliseconds(),
                                )
                                passActive = false
                                state.progress = state.progress.copy(
                                    isScanning = false,
                                    isPaused = false,
                                    readsUsed = reads.readsUsed,
                                    canScanToday = false,
                                    isComplete = false,
                                )
                                return@withContext Result.Error(ScanError.DailyLimitReached)
                            }

                            WalkOutcome.Complete -> Unit
                        }
                    }
                }

                when (refreshMode) {
                    RefreshMode.Incremental -> {
                        val counts = countsOrNull()
                        val doneCalendars = counts?.calendarsDone ?: 0
                        val limit = if (staleLimit > 0) staleLimit else (doneCalendars / 10).coerceAtLeast(1)
                        val threshold = Clock.System.now().toEpochMilliseconds() - STALE_CALENDAR_THRESHOLD_MS
                        cache.markStaleCalendarsPending(olderThan = threshold, limit = limit)
                    }

                    RefreshMode.Full -> cache.markAllCalendarsPending()
                    RefreshMode.None -> Unit
                }

                state.progress = ScanProgressState(
                    isScanning = true,
                    collectionsTotal = countsOrNull()?.documentsTotal ?: 0,
                    collectionsProcessed = countsOrNull()?.documentsDone ?: 0,
                    readsUsed = reads.readsUsed,
                    maxReads = effectiveMaxReads,
                    lastScanDate = today,
                    canScanToday = true,
                    isRefreshMode = refreshMode != RefreshMode.None,
                )

                val result = loader.load(
                    reads = reads,
                    control = control,
                ) { used ->
                    val live = countsOrNull()
                    state.progress = state.progress.copy(
                        readsUsed = used,
                        collectionsProcessed = live?.documentsDone ?: state.progress.collectionsProcessed,
                        collectionsTotal = live?.documentsTotal ?: state.progress.collectionsTotal,
                    )
                }

                localStorageDataSource.setReadsUsedToday(result.readsUsed)
                cache.updateReads(readsUsed = result.readsUsed, readsToday = result.readsUsed)

                if (result.stop == LoadStop.Paused) {
                    cache.pausePass()
                    passActive = false
                    state.progress = state.progress.copy(isScanning = false, isPaused = true)
                    return@withContext Result.Error(ScanError.ScanPaused)
                }

                val now = Clock.System.now().toEpochMilliseconds()
                val passState = when (result.stop) {
                    LoadStop.Completed -> CachePassState.Complete
                    LoadStop.CompletedWithErrors -> CachePassState.CompleteWithErrors
                    else -> CachePassState.Stopped
                }
                cache.finishPass(
                    state = passState,
                    stopReason = result.stop.toStopReason(),
                    finishedAt = now,
                )
                passActive = false

                refreshInactiveUsersInternal()

                val finalCounts = countsOrNull()
                state.progress = state.progress.copy(
                    isScanning = false,
                    collectionsProcessed = finalCounts?.documentsDone ?: state.progress.collectionsProcessed,
                    collectionsTotal = finalCounts?.documentsTotal ?: state.progress.collectionsTotal,
                    readsUsed = result.readsUsed,
                    canScanToday = result.readsUsed < effectiveMaxReads,
                    isComplete = result.stop == LoadStop.Completed ||
                        result.stop == LoadStop.CompletedWithErrors,
                )

                result.stop.toScanError()?.let { Result.Error(it) } ?: EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Scan] FATAL ERROR: ${e.message}")
                AppLog.log(e.stackTraceToString())
                passActive = false
                state.progress = state.progress.copy(isScanning = false)
                Result.Error(ScanError.FailedToReadDatabase)
            }
            }
        } finally {
            passActive = false
        }
    }

    /** Идёт ли проход в этом процессе: на холодном старте кэш может хранить running/manifest. */
    val isPassActive: Boolean
        get() = passActive

    /** Текущее намерение прохода: нужно UI, чтобы не показывать сканирование после Stop/Pause. */
    val passIntent: PassControlState
        get() = control.state

    suspend fun stopScan(): EmptyResult<Error> = withContext(dispatchers.io) {
        control.requestStop()
        if (!passActive) finishStoppedPass()
        state.progress = state.progress.copy(isScanning = false, isPaused = false, canScanToday = true)
        EmptySuccessResult
    }

    suspend fun pauseScan(): EmptyResult<Error> = withContext(dispatchers.io) {
        control.requestPause()
        if (!passActive) cache.pausePass()
        state.progress = state.progress.copy(isScanning = false, isPaused = true, canScanToday = true)
        EmptySuccessResult
    }

    private suspend fun finishStoppedPass() {
        cache.finishPass(
            state = CachePassState.Stopped,
            stopReason = CacheStopReason.UserStopped,
            finishedAt = Clock.System.now().toEpochMilliseconds(),
        )
    }

    suspend fun resumeScan(): EmptyResult<Error> = withContext(dispatchers.io) {
        control.resume()
        cache.resumePass()
        state.progress = state.progress.copy(isScanning = true, isPaused = false)
        EmptySuccessResult
    }

    suspend fun refreshInactiveUsers(): EmptyResult<Error> = withContext(dispatchers.io) {
        refreshInactiveUsersInternal()
        EmptySuccessResult
    }

    suspend fun resetCounter(): EmptyResult<Error> = withContext(dispatchers.io) {
        localStorageDataSource.setReadsUsedToday(0)
        localStorageDataSource.setLastScanDate(0L)
        cache.updateReads(readsUsed = 0, readsToday = 0)
        val counts = countsOrNull()
        state.progress = state.progress.copy(
            readsUsed = 0,
            collectionsProcessed = counts?.documentsDone ?: state.progress.collectionsProcessed,
            collectionsTotal = counts?.documentsTotal ?: state.progress.collectionsTotal,
            maxReads = state.progress.maxReads,
            lastScanDate = 0L,
            isComplete = false,
            canScanToday = true,
        )
        EmptySuccessResult
    }

    suspend fun resetAll(): EmptyResult<Error> = withContext(dispatchers.io) {
        cache.resetCache()
        localStorageDataSource.clearProgress()
        state.inactiveUsers = emptyList()
        state.progress = ScanProgressState()
        EmptySuccessResult
    }

    private suspend fun refreshInactiveUsersInternal() {
        val users = inactiveReader.read().getOrNull() ?: return
        state.inactiveUsers = users
    }

    private suspend fun countsOrNull() = when (val result = cache.counts()) {
        is Result.Error -> null
        is Result.Success -> result.data
    }

    private fun LoadStop.toStopReason(): CacheStopReason? = when (this) {
        LoadStop.LimitReached -> CacheStopReason.DailyLimit
        LoadStop.SuspectedLimit -> CacheStopReason.SuspectedLimit
        LoadStop.PermissionDenied -> CacheStopReason.PermissionDenied
        LoadStop.Unavailable -> CacheStopReason.ServiceUnavailable
        LoadStop.UserStopped -> CacheStopReason.UserStopped
        LoadStop.Completed, LoadStop.CompletedWithErrors, LoadStop.Paused -> null
    }

    private fun Error.toScanError(): Error = when (this) {
        DataError.QuotaExceeded -> ScanError.QuotaExceeded
        DataError.PermissionDenied -> ScanError.PermissionDenied
        DataError.Unavailable -> ScanError.ServiceUnavailable
        DataError.NotInitialized -> ScanError.FirebaseNotInitialized
        else -> ScanError.FailedToReadDatabase
    }

    private fun LoadStop.toScanError(): Error? = when (this) {
        LoadStop.LimitReached -> ScanError.DailyLimitReached
        LoadStop.SuspectedLimit -> ScanError.DailyLimitReached
        LoadStop.PermissionDenied -> ScanError.PermissionDenied
        LoadStop.Unavailable -> ScanError.ServiceUnavailable
        LoadStop.UserStopped -> ScanError.ScanStopped
        LoadStop.Paused -> ScanError.ScanPaused
        LoadStop.Completed, LoadStop.CompletedWithErrors -> null
    }

    private fun getTodayStart(): Long {
        val today = Clock.System.now()
            .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
            .date
        return today.toEpochDays() * 86_400_000L
    }

    private enum class RefreshMode { None, Incremental, Full }

    private companion object {
        val RESUMABLE_STATUSES = setOf("manifest", "running", "paused", "stopped")

        /** Порог устаревания календаря для инкрементального обновления: 7 дней. */
        const val STALE_CALENDAR_THRESHOLD_MS = 7L * 24 * 60 * 60 * 1000
    }
}
