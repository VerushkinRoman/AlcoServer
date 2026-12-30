package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheProgress
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheStopReason

/**
 * Собирает прогресс кэша из счётчиков манифеста, прохода и проекций.
 */
internal class CacheProgressReader(
    private val cache: ScanCacheDataSource,
) {
    suspend fun read(): Result<CacheProgress, Error> {
        val pass = when (val result = cache.currentPass()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        val counts = when (val result = cache.counts()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        val users = when (val result = cache.logicalUsers()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        val days = when (val result = cache.dayCount()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }

        val state = pass?.status.toPassState()
        return Result.Success(
            CacheProgress(
                documentsTotal = counts.documentsTotal,
                documentsDone = counts.documentsDone,
                documentsFailed = counts.documentsFailed,
                calendarsTotal = counts.calendarsTotal,
                calendarsDone = counts.calendarsDone,
                usersCount = users.size,
                dayRecordsCount = days,
                objectsFound = counts.objectsTotal,
                collectionsTotal = counts.collectionsTotal,
                collectionsDone = counts.collectionsDone,
                readsUsed = pass?.readsUsed ?: 0,
                maxReads = pass?.maxReads ?: 0,
                lastFullPassAt = if (state == CachePassState.Complete) {
                    pass?.finishedAt ?: 0L
                } else {
                    0L
                },
                state = state,
                stopReason = pass?.stopReason?.toStopReason(),
                isManifestPhase = pass != null && pass.manifestAt == null,
            ),
        )
    }

    private fun String?.toPassState(): CachePassState = when (this) {
        "manifest" -> CachePassState.Manifest
        "running" -> CachePassState.Running
        "paused" -> CachePassState.Paused
        "complete" -> CachePassState.Complete
        "complete_with_errors" -> CachePassState.CompleteWithErrors
        "stopped" -> CachePassState.Stopped
        else -> CachePassState.Idle
    }

    private fun String?.toStopReason(): CacheStopReason? = when (this) {
        CacheStopReason.DailyLimit.name -> CacheStopReason.DailyLimit
        CacheStopReason.SuspectedLimit.name -> CacheStopReason.SuspectedLimit
        CacheStopReason.PermissionDenied.name -> CacheStopReason.PermissionDenied
        CacheStopReason.ServiceUnavailable.name -> CacheStopReason.ServiceUnavailable
        CacheStopReason.UserStopped.name -> CacheStopReason.UserStopped
        else -> null
    }
}
