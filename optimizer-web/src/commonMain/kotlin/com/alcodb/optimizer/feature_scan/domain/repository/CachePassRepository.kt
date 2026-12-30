package com.alcodb.optimizer.feature_scan.domain.repository

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.models.CachePassRecord
import com.alcodb.optimizer.feature_scan.domain.models.CachePassState
import com.alcodb.optimizer.feature_scan.domain.models.CacheProgress
import com.alcodb.optimizer.feature_scan.domain.models.CacheStopReason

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
