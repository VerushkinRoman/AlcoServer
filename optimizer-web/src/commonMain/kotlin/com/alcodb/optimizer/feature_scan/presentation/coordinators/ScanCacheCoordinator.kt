package com.alcodb.optimizer.feature_scan.presentation.coordinators

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.feature_scan.domain.models.CachePassState
import com.alcodb.optimizer.feature_scan.domain.models.CacheProgress
import com.alcodb.optimizer.feature_scan.domain.repository.ScanSessionRepository
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState

/**
 * Состояние карточки кэша и операции сброса/повтора. Не хранит состояние:
 * принимает текущий State и возвращает новый.
 */
internal class ScanCacheCoordinator(
    private val repository: ScanSessionRepository,
) {
    fun applyProgress(state: ScanScreenState, progress: CacheProgress): ScanScreenState = state.copy(
        cacheDocumentsTotal = progress.documentsTotal,
        cacheDocumentsDone = progress.documentsDone,
        cacheDocumentsFailed = progress.documentsFailed,
        cacheCalendarsTotal = progress.calendarsTotal,
        cacheCalendarsDone = progress.calendarsDone,
        cacheUsersCount = progress.usersCount,
        cacheDayRecordsCount = progress.dayRecordsCount,
        cacheObjectsFound = progress.objectsFound,
        cachePercent = progress.cachePercent,
        cacheCalendarsPercent = progress.calendarsPercent,
        cacheLastFullPassAt = progress.lastFullPassAt,
        cacheState = progress.state,
        cacheStopReason = progress.stopReason,
    )

    fun cleared(state: ScanScreenState): ScanScreenState = state.copy(
        cacheDocumentsTotal = 0,
        cacheDocumentsDone = 0,
        cacheDocumentsFailed = 0,
        cacheCalendarsTotal = 0,
        cacheCalendarsDone = 0,
        cacheUsersCount = 0,
        cacheDayRecordsCount = 0,
        cacheObjectsFound = 0,
        cachePercent = 0,
        cacheCalendarsPercent = 0,
        cacheLastFullPassAt = 0L,
        cacheState = CachePassState.Idle,
        cacheStopReason = null,
        isComplete = false,
        isScanning = false,
    )

    suspend fun reset(): EmptyResult<Error> = repository.resetCache()

    suspend fun retryFailed(): EmptyResult<Error> = repository.retryFailed()
}
