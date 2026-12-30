package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassRecord
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheProgress
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheStopReason

interface CachePassRepository {
    suspend fun progress(): Result<CacheProgress, Error>
    suspend fun openPass(readsDay: Long, readsToday: Int, maxReads: Int): EmptyResult<Error>
    suspend fun currentPass(): Result<CachePassRecord?, Error>
    suspend fun markManifestReady(at: Long): EmptyResult<Error>
    suspend fun pausePass(): EmptyResult<Error>
    suspend fun resumePass(): EmptyResult<Error>
    suspend fun updateReads(readsUsed: Int, readsToday: Int): EmptyResult<Error>
    suspend fun finishPass(
        state: CachePassState,
        stopReason: CacheStopReason?,
        finishedAt: Long,
    ): EmptyResult<Error>
}
