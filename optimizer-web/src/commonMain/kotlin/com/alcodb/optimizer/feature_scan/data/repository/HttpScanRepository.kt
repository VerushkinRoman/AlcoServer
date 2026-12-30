package com.alcodb.optimizer.feature_scan.data.repository

import com.alcodb.optimizer.common.data.network.ApiClient
import com.alcodb.optimizer.common.data.network.getResult
import com.alcodb.optimizer.common.data.network.postEmpty
import com.alcodb.optimizer.common.data.network.postEmptyBody
import com.alcodb.optimizer.common.data.network.postResult
import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.common.domain.utils.map
import com.alcodb.optimizer.feature_scan.data.network.toDto
import com.alcodb.optimizer.feature_scan.data.network.toModel
import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry
import com.alcodb.optimizer.feature_scan.domain.models.CacheProgress
import com.alcodb.optimizer.feature_scan.domain.models.DeleteAllResult
import com.alcodb.optimizer.feature_scan.domain.models.InactiveUser
import com.alcodb.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import com.alcodb.optimizer.feature_scan.domain.models.LostDataSearchResult
import com.alcodb.optimizer.feature_scan.domain.models.OrphanedRegistryUser
import com.alcodb.optimizer.feature_scan.domain.repository.DEFAULT_MAX_READS
import com.alcodb.optimizer.feature_scan.domain.repository.ScanProgressState
import com.alcodb.optimizer.feature_scan.domain.repository.ScanRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import ru.alcoserver.optimizer.api.BackupEntriesResponse
import ru.alcoserver.optimizer.api.CacheProgressDto
import ru.alcoserver.optimizer.api.DeleteAllResultDto
import ru.alcoserver.optimizer.api.DeleteUserRequest
import ru.alcoserver.optimizer.api.DeletionProgressDto
import ru.alcoserver.optimizer.api.EmailRequest
import ru.alcoserver.optimizer.api.ExportFailedRequest
import ru.alcoserver.optimizer.api.InactiveUsersResponse
import ru.alcoserver.optimizer.api.IncrementalRefreshRequest
import ru.alcoserver.optimizer.api.LostDataSearchRequest
import ru.alcoserver.optimizer.api.MaxReadsRequest
import ru.alcoserver.optimizer.api.MessageResponse
import ru.alcoserver.optimizer.api.OrphanedRegistryResponse
import ru.alcoserver.optimizer.api.RegistryRemoveAllRequest
import ru.alcoserver.optimizer.api.RestoreUserRequest
import ru.alcoserver.optimizer.api.ScanProgressDto
import ru.alcoserver.optimizer.api.StringListResponse
import ru.alcoserver.optimizer.api.StringResponse
import ru.alcoserver.optimizer.api.UidLookupRequest
import ru.alcoserver.optimizer.api.UidLookupResponse
import ru.alcoserver.optimizer.api.UidRequest
import ru.alcoserver.optimizer.api.LostDataSearchResultDto

private const val POLL_DELAY_MS = 1000L

internal class HttpScanRepository(
    private val api: ApiClient,
) : ScanRepository {

    override fun getInactiveUsers(): Flow<Result<List<InactiveUser>, Error>> = flow {
        while (true) {
            val result = api.getResult<InactiveUsersResponse>("/admin/api/scan/inactive-users")
                .map { response -> response.users.map { it.toModel() } }
            emit(result)
            delay(POLL_DELAY_MS)
        }
    }

    override fun getScanProgress(): Flow<ScanProgressState> = flow {
        while (true) {
            val result = api.getResult<ScanProgressDto>("/admin/api/scan/progress")
            emit(
                when (result) {
                    is Result.Success -> result.data.toModel()
                    is Result.Error -> ScanProgressState(maxReads = DEFAULT_MAX_READS)
                },
            )
            delay(POLL_DELAY_MS)
        }
    }

    override fun getCacheProgress(): Flow<CacheProgress> = flow {
        while (true) {
            val result = api.getResult<CacheProgressDto>("/admin/api/scan/cache-progress")
            emit(
                when (result) {
                    is Result.Success -> result.data.toModel()
                    is Result.Error -> CacheProgress()
                },
            )
            delay(POLL_DELAY_MS)
        }
    }

    override fun getDeletionProgress(): Flow<Pair<Int, Int>> = flow {
        while (true) {
            val result = api.getResult<DeletionProgressDto>("/admin/api/scan/deletion-progress")
            emit(
                when (result) {
                    is Result.Success -> result.data.deleted to result.data.total
                    is Result.Error -> 0 to 0
                },
            )
            delay(POLL_DELAY_MS)
        }
    }

    override suspend fun startScan(maxReads: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/scan/start", MaxReadsRequest(maxReads))

    override suspend fun startIncrementalRefresh(maxReads: Int, staleLimit: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/scan/start-incremental", IncrementalRefreshRequest(maxReads, staleLimit))

    override suspend fun startFullRefresh(maxReads: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/scan/start-full", MaxReadsRequest(maxReads))

    override suspend fun stopScan(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/stop")

    override suspend fun pauseScan(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/pause")

    override suspend fun resumeScan(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/resume")

    override suspend fun refreshInactiveUsers(): EmptyResult<Error> =
        api.postEmpty("/admin/api/scan/refresh-inactive")

    override suspend fun resetCounter(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/reset-counter")

    override suspend fun resetAll(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/reset-all")

    override suspend fun retryFailed(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/retry-failed")

    override suspend fun resetCache(): EmptyResult<Error> = api.postEmpty("/admin/api/scan/reset-cache")

    override suspend fun deleteAllInactiveUsers(): Result<DeleteAllResult, Error> =
        api.postResult<MessageResponse, DeleteAllResultDto>("/admin/api/users/delete-all", MessageResponse())
            .map { it.toModel() }

    override suspend fun deleteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/users/delete", DeleteUserRequest(userId, isAnonymous))

    override suspend fun exportFailedUsers(users: List<InactiveUser>): Result<String, Error> =
        api.postResult<ExportFailedRequest, StringResponse>(
            "/admin/api/users/export-failed",
            ExportFailedRequest(users.map { it.toDto() }),
        ).map { it.value }

    override fun getDeletionLog(): Flow<List<String>> = flow {
        while (true) {
            val result = api.getResult<StringListResponse>("/admin/api/scan/deletion-log")
            emit(
                when (result) {
                    is Result.Success -> result.data.items
                    is Result.Error -> emptyList()
                },
            )
            delay(POLL_DELAY_MS)
        }
    }

    override suspend fun pauseDeletion(): EmptyResult<Error> = api.postEmpty("/admin/api/deletion/pause")

    override suspend fun resumeDeletion(): EmptyResult<Error> = api.postEmpty("/admin/api/deletion/resume")

    override suspend fun stopDeletion(): EmptyResult<Error> = api.postEmpty("/admin/api/deletion/stop")

    override suspend fun findUidByEmail(email: String): Result<String?, Error> =
        api.postResult<UidLookupRequest, UidLookupResponse>(
            "/admin/api/uid-lookup",
            UidLookupRequest(email),
        ).map { it.uid }

    override suspend fun getBackupEntries(): Result<List<BackupEntry>, Error> =
        api.getResult<BackupEntriesResponse>("/admin/api/backups")
            .map { response -> response.entries.map { it.toModel() } }

    override suspend fun restoreUser(entry: BackupEntry): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/backups/restore", RestoreUserRequest(entry.toDto()))

    override suspend fun findOrphanedRegistryUsers(): Result<Pair<Int, List<OrphanedRegistryUser>>, Error> =
        api.getResult<OrphanedRegistryResponse>("/admin/api/registry/orphaned")
            .map { response -> response.total to response.users.map { it.toModel() } }

    override suspend fun removeRegistryUser(email: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/registry/remove", EmailRequest(email))

    override suspend fun removeAllOrphanedRegistryUsers(
        users: List<OrphanedRegistryUser>,
    ): EmptyResult<Error> =
        api.postEmptyBody(
            "/admin/api/registry/remove-all",
            RegistryRemoveAllRequest(users.map { it.toDto() }),
        )

    override suspend fun findOrphanedAuthUsers(): Result<List<String>, Error> =
        api.getResult<StringListResponse>("/admin/api/auth-cleanup/orphaned").map { it.items }

    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/auth-cleanup/delete-by-email", EmailRequest(email))

    override suspend fun deleteAuthUserByIdentifier(id: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/auth-cleanup/delete-by-id", UidRequest(id))

    override suspend fun searchLostData(criteria: LostDataSearchCriteria): Result<LostDataSearchResult, Error> =
        api.postResult<LostDataSearchRequest, LostDataSearchResultDto>(
            "/admin/api/lost-data/search",
            LostDataSearchRequest(criteria.toDto()),
        ).map { it.toModel() }
}
