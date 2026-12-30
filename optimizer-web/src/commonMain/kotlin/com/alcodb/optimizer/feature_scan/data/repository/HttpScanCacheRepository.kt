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
import com.alcodb.optimizer.feature_scan.domain.models.CacheCounts
import com.alcodb.optimizer.feature_scan.domain.models.CachePassRecord
import com.alcodb.optimizer.feature_scan.domain.models.CachePassState
import com.alcodb.optimizer.feature_scan.domain.models.CacheProgress
import com.alcodb.optimizer.feature_scan.domain.models.CacheStopReason
import com.alcodb.optimizer.feature_scan.domain.models.CachedDay
import com.alcodb.optimizer.feature_scan.domain.models.CachedDocument
import com.alcodb.optimizer.feature_scan.domain.models.CachedRegistryUser
import com.alcodb.optimizer.feature_scan.domain.models.LogicalUser
import com.alcodb.optimizer.feature_scan.domain.models.ManifestObject
import com.alcodb.optimizer.feature_scan.domain.models.UserCalendarSummary
import com.alcodb.optimizer.feature_scan.domain.repository.ScanCacheRepository
import ru.alcoserver.optimizer.api.CacheCountsResponse
import ru.alcoserver.optimizer.api.CachePassRecordResponse
import ru.alcoserver.optimizer.api.CacheProgressDto
import ru.alcoserver.optimizer.api.CachedDaysResponse
import ru.alcoserver.optimizer.api.CachedDocumentResponse
import ru.alcoserver.optimizer.api.CachedDocumentsResponse
import ru.alcoserver.optimizer.api.CachedRegistryUserResponse
import ru.alcoserver.optimizer.api.DaysForUserRequest
import ru.alcoserver.optimizer.api.DeleteObjectsRequest
import ru.alcoserver.optimizer.api.DeleteUserDataRequest
import ru.alcoserver.optimizer.api.EmailRequest
import ru.alcoserver.optimizer.api.FinishPassRequest
import ru.alcoserver.optimizer.api.IntResponse
import ru.alcoserver.optimizer.api.LimitRequest
import ru.alcoserver.optimizer.api.LogicalUsersResponse
import ru.alcoserver.optimizer.api.ManifestObjectResponse
import ru.alcoserver.optimizer.api.MessageResponse
import ru.alcoserver.optimizer.api.ManifestObjectsResponse
import ru.alcoserver.optimizer.api.MarkDoneRequest
import ru.alcoserver.optimizer.api.MarkFailedRequest
import ru.alcoserver.optimizer.api.MarkStaleRequest
import ru.alcoserver.optimizer.api.OpenPassRequest
import ru.alcoserver.optimizer.api.PathRequest
import ru.alcoserver.optimizer.api.ProjectDocumentRequest
import ru.alcoserver.optimizer.api.SaveDocumentMetadataRequest
import ru.alcoserver.optimizer.api.SaveDocumentRequest
import ru.alcoserver.optimizer.api.StringListResponse
import ru.alcoserver.optimizer.api.SummariesResponse
import ru.alcoserver.optimizer.api.UpdateReadsRequest

internal class HttpScanCacheRepository(
    private val api: ApiClient,
) : ScanCacheRepository {

    // CacheMirrorRepository

    override suspend fun document(path: String): Result<CachedDocument?, Error> =
        api.postResult<PathRequest, CachedDocumentResponse>("/admin/api/cache/document", PathRequest(path))
            .map { it.document?.toModel() }

    override suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error> =
        api.postResult<PathRequest, CachedDocumentsResponse>("/admin/api/cache/documents-under", PathRequest(prefix))
            .map { response -> response.documents.map { it.toModel() } }

    override suspend fun saveDocument(path: String, payload: String, sizeBytes: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/save-document", SaveDocumentRequest(path, payload, sizeBytes))

    override suspend fun saveDocumentMetadata(path: String, sizeBytes: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/save-document-metadata", SaveDocumentMetadataRequest(path, sizeBytes))

    override suspend fun deleteDocumentByPath(path: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/delete-document", PathRequest(path))

    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/delete-subtree", PathRequest(path))

    // CacheProjectionRepository

    override suspend fun projectDocument(path: String, payload: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/project-document", ProjectDocumentRequest(path, payload))

    override suspend fun daysForUser(userId: String): Result<List<CachedDay>, Error> =
        api.postResult<DaysForUserRequest, CachedDaysResponse>(
            "/admin/api/cache/days-for-user",
            DaysForUserRequest(userId),
        ).map { response -> response.days.map { it.toModel() } }

    override suspend fun userIdsWithDays(): Result<List<String>, Error> =
        api.getResult<StringListResponse>("/admin/api/cache/user-ids-with-days").map { it.items }

    override suspend fun summaries(): Result<List<UserCalendarSummary>, Error> =
        api.getResult<SummariesResponse>("/admin/api/cache/summaries")
            .map { response -> response.summaries.map { it.toModel() } }

    override suspend fun dayRecordCount(): Result<Int, Error> =
        api.getResult<IntResponse>("/admin/api/cache/day-record-count").map { it.value }

    override suspend fun logicalUsers(): Result<List<LogicalUser>, Error> =
        api.getResult<LogicalUsersResponse>("/admin/api/cache/logical-users")
            .map { response -> response.users.map { it.toModel() } }

    override suspend fun registryUser(email: String): Result<CachedRegistryUser?, Error> =
        api.postResult<EmailRequest, CachedRegistryUserResponse>("/admin/api/cache/registry-user", EmailRequest(email))
            .map { it.user?.toModel() }

    override suspend fun saveRegistryUser(user: CachedRegistryUser): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/save-registry-user", user.toDto())

    override suspend fun deleteRegistryUser(email: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/delete-registry-user", EmailRequest(email))

    override suspend fun deleteUserData(userId: String, email: String?, uid: String?): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/delete-user-data", DeleteUserDataRequest(userId, email, uid))

    // CachePassRepository

    override suspend fun progress(): Result<CacheProgress, Error> =
        api.getResult<CacheProgressDto>("/admin/api/scan/cache-progress").map { it.toModel() }

    override suspend fun openPass(readsDay: Long, readsToday: Int, maxReads: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/pass/open", OpenPassRequest(readsDay, readsToday, maxReads))

    override suspend fun currentPass(): Result<CachePassRecord?, Error> =
        api.getResult<CachePassRecordResponse>("/admin/api/cache/pass/current")
            .map { it.record?.toModel() }

    override suspend fun markManifestReady(at: Long): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/pass/mark-manifest-ready", MarkDoneRequest("", at))

    override suspend fun pausePass(): EmptyResult<Error> = api.postEmpty("/admin/api/cache/pass/pause")

    override suspend fun resumePass(): EmptyResult<Error> = api.postEmpty("/admin/api/cache/pass/resume")

    override suspend fun updateReads(readsUsed: Int, readsToday: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/pass/update-reads", UpdateReadsRequest(readsUsed, readsToday))

    override suspend fun finishPass(
        state: CachePassState,
        stopReason: CacheStopReason?,
        finishedAt: Long,
    ): EmptyResult<Error> = api.postEmptyBody(
        "/admin/api/cache/pass/finish",
        FinishPassRequest(state.toDto(), stopReason?.toDto(), finishedAt),
    )

    // CacheManifestRepository

    override suspend fun addManifestObject(manifestObject: ManifestObject): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/manifest/add", manifestObject.toDto())

    override suspend fun nextPending(limit: Int): Result<List<ManifestObject>, Error> =
        api.postResult<LimitRequest, ManifestObjectsResponse>("/admin/api/cache/manifest/next-pending", LimitRequest(limit))
            .map { response -> response.objects.map { it.toModel() } }

    override suspend fun nextPendingCollection(): Result<ManifestObject?, Error> =
        api.getResult<ManifestObjectResponse>("/admin/api/cache/manifest/next-pending-collection")
            .map { it.manifestObject?.toModel() }

    override suspend fun nextFailed(limit: Int): Result<List<ManifestObject>, Error> =
        api.postResult<LimitRequest, ManifestObjectsResponse>("/admin/api/cache/manifest/next-failed", LimitRequest(limit))
            .map { response -> response.objects.map { it.toModel() } }

    override suspend fun markDone(path: String, at: Long): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/manifest/mark-done", MarkDoneRequest(path, at))

    override suspend fun markCollectionDone(path: String, at: Long): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/manifest/mark-collection-done", MarkDoneRequest(path, at))

    override suspend fun markFailed(path: String, attempts: Int, error: String, at: Long): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/manifest/mark-failed", MarkFailedRequest(path, attempts, error, at))

    override suspend fun resetFailedToPending(): EmptyResult<Error> =
        api.postEmpty("/admin/api/cache/manifest/reset-failed")

    override suspend fun resetCollectionsToPending(): EmptyResult<Error> =
        api.postEmpty("/admin/api/cache/manifest/reset-collections")

    override suspend fun markStaleCalendarsPending(olderThan: Long, limit: Int): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/manifest/mark-stale", MarkStaleRequest(olderThan, limit))

    override suspend fun markAllCalendarsPending(): EmptyResult<Error> =
        api.postEmpty("/admin/api/cache/manifest/mark-all-calendars")

    override suspend fun allObjectPaths(): Result<List<String>, Error> =
        api.getResult<StringListResponse>("/admin/api/cache/manifest/all-paths").map { it.items }

    override suspend fun deleteObjects(paths: List<String>): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/cache/manifest/delete-objects", DeleteObjectsRequest(paths))

    override suspend fun purgePhantomObjects(): Result<Int, Error> =
        api.postResult<MessageResponse, IntResponse>(
            "/admin/api/cache/manifest/purge-phantom",
            MessageResponse(),
        ).map { it.value }

    override suspend fun counts(): Result<CacheCounts, Error> =
        api.getResult<CacheCountsResponse>("/admin/api/cache/manifest/counts").map { it.counts.toModel() }

    // CacheResetRepository

    override suspend fun resetCache(): EmptyResult<Error> = api.postEmpty("/admin/api/cache/reset")

    override suspend fun markAllDocumentsPending(): EmptyResult<Error> =
        api.postEmpty("/admin/api/cache/mark-all-documents-pending")
}
