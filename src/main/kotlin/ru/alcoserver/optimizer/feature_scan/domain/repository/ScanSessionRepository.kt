package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheProgress
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import kotlinx.coroutines.flow.Flow

const val DEFAULT_MAX_READS = 10000

interface ScanSessionRepository {
    fun getInactiveUsers(): Flow<Result<List<InactiveUser>, Error>>
    fun getScanProgress(): Flow<ScanProgressState>
    fun getCacheProgress(): Flow<CacheProgress>
    fun getDeletionProgress(): Flow<Pair<Int, Int>>
    suspend fun startScan(maxReads: Int = DEFAULT_MAX_READS): EmptyResult<Error>
    suspend fun startIncrementalRefresh(maxReads: Int = DEFAULT_MAX_READS, staleLimit: Int = 0): EmptyResult<Error>
    suspend fun startFullRefresh(maxReads: Int = DEFAULT_MAX_READS): EmptyResult<Error>
    suspend fun stopScan(): EmptyResult<Error>
    suspend fun pauseScan(): EmptyResult<Error>
    suspend fun resumeScan(): EmptyResult<Error>
    suspend fun refreshInactiveUsers(): EmptyResult<Error>
    suspend fun resetCounter(): EmptyResult<Error>
    suspend fun resetAll(): EmptyResult<Error>
    suspend fun retryFailed(): EmptyResult<Error>
    suspend fun resetCache(): EmptyResult<Error>
}

data class ScanProgressState(
    val isScanning: Boolean = false,
    val isPaused: Boolean = false,
    val isManifestPhase: Boolean = false,
    val objectsFound: Int = 0,
    val calendarsFound: Int = 0,
    val manifestCollectionsProcessed: Int = 0,
    val manifestCollectionsTotal: Int = 0,
    val manifestCurrentPath: String = "",
    val collectionsTotal: Int = 0,
    val collectionsProcessed: Int = 0,
    val readsUsed: Int = 0,
    val maxReads: Int = DEFAULT_MAX_READS,
    val lastScanDate: Long = 0L,
    val canScanToday: Boolean = true,
    val isComplete: Boolean = false,
    val isRefreshMode: Boolean = false,
)
