package com.alcodb.optimizer.feature_scan.testing

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.EmptySuccessResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry
import com.alcodb.optimizer.feature_scan.domain.models.CacheProgress
import com.alcodb.optimizer.feature_scan.domain.models.DeleteAllResult
import com.alcodb.optimizer.feature_scan.domain.models.InactiveUser
import com.alcodb.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import com.alcodb.optimizer.feature_scan.domain.models.LostDataSearchResult
import com.alcodb.optimizer.feature_scan.domain.models.OrphanedRegistryUser
import com.alcodb.optimizer.feature_scan.domain.repository.ScanProgressState
import com.alcodb.optimizer.feature_scan.domain.repository.ScanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal class TestScanRepository : ScanRepository {
    var startScanCalls = 0
    var stopScanCalls = 0
    var pauseScanCalls = 0
    var resumeScanCalls = 0
    private val progress = MutableStateFlow(ScanProgressState())

    override fun getInactiveUsers(): Flow<Result<List<InactiveUser>, Error>> =
        flowOf(Result.Success(emptyList()))

    override fun getScanProgress(): Flow<ScanProgressState> = progress
    override fun getCacheProgress(): Flow<CacheProgress> = flowOf(CacheProgress())
    override fun getDeletionProgress(): Flow<Pair<Int, Int>> = flowOf(0 to 0)

    override suspend fun startScan(maxReads: Int): EmptyResult<Error> {
        startScanCalls++
        return EmptySuccessResult
    }

    override suspend fun startIncrementalRefresh(maxReads: Int, staleLimit: Int): EmptyResult<Error> =
        EmptySuccessResult

    override suspend fun startFullRefresh(maxReads: Int): EmptyResult<Error> = EmptySuccessResult

    override suspend fun stopScan(): EmptyResult<Error> {
        stopScanCalls++
        progress.value = ScanProgressState(isScanning = false)
        return EmptySuccessResult
    }

    override suspend fun pauseScan(): EmptyResult<Error> {
        pauseScanCalls++
        progress.value = ScanProgressState(isScanning = false, isPaused = true)
        return EmptySuccessResult
    }

    override suspend fun resumeScan(): EmptyResult<Error> {
        resumeScanCalls++
        progress.value = ScanProgressState(isScanning = true)
        return EmptySuccessResult
    }

    override suspend fun refreshInactiveUsers(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun resetCounter(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun resetAll(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun retryFailed(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun resetCache(): EmptyResult<Error> = EmptySuccessResult

    override suspend fun deleteAllInactiveUsers(): Result<DeleteAllResult, Error> =
        Result.Success(DeleteAllResult(deleted = 0, total = 0, failedUsers = emptyList()))

    override suspend fun deleteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error> =
        EmptySuccessResult

    override suspend fun exportFailedUsers(users: List<InactiveUser>): Result<String, Error> =
        Result.Success("")

    override fun getDeletionLog(): Flow<List<String>> = flowOf(emptyList())
    override suspend fun pauseDeletion(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun resumeDeletion(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun stopDeletion(): EmptyResult<Error> = EmptySuccessResult

    override suspend fun getBackupEntries(): Result<List<BackupEntry>, Error> =
        Result.Success(emptyList())

    override suspend fun restoreUser(entry: BackupEntry): EmptyResult<Error> = EmptySuccessResult

    override suspend fun findOrphanedRegistryUsers():
        Result<Pair<Int, List<OrphanedRegistryUser>>, Error> = Result.Success(0 to emptyList())

    override suspend fun removeRegistryUser(email: String): EmptyResult<Error> = EmptySuccessResult

    override suspend fun removeAllOrphanedRegistryUsers(
        users: List<OrphanedRegistryUser>,
    ): EmptyResult<Error> = EmptySuccessResult

    override suspend fun findOrphanedAuthUsers(): Result<List<String>, Error> =
        Result.Success(emptyList())

    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> = EmptySuccessResult

    override suspend fun deleteAuthUserByIdentifier(id: String): EmptyResult<Error> = EmptySuccessResult

    override suspend fun searchLostData(
        criteria: LostDataSearchCriteria,
    ): Result<LostDataSearchResult, Error> = Result.Success(
        LostDataSearchResult(
            collections = emptyList(),
            checkedCollections = 0,
            totalCollections = 0,
            stoppedByLimit = false,
        ),
    )

    override suspend fun findUidByEmail(email: String): Result<String?, Error> =
        Result.Success(null)
}
