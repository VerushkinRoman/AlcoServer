package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheCounts
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject

interface ManifestCacheDataSource {
    suspend fun insertManifestObject(manifestObject: ManifestObject): EmptyResult<Error>
    suspend fun nextPending(limit: Int): Result<List<ManifestObject>, Error>
    suspend fun nextPendingCollection(): Result<ManifestObject?, Error>
    suspend fun markCollectionDone(path: String, at: Long): EmptyResult<Error>
    suspend fun allObjectPaths(): Result<List<String>, Error>
    suspend fun deleteObjects(paths: List<String>): EmptyResult<Error>
    suspend fun nextFailed(limit: Int): Result<List<ManifestObject>, Error>
    suspend fun markDone(path: String, at: Long): EmptyResult<Error>
    suspend fun markFailed(
        path: String,
        attempts: Int,
        error: String,
        at: Long,
    ): EmptyResult<Error>

    suspend fun resetFailedToPending(): EmptyResult<Error>
    suspend fun resetCollectionsToPending(): EmptyResult<Error>
    suspend fun markStaleCalendarsPending(olderThan: Long, limit: Int): EmptyResult<Error>
    suspend fun markAllCalendarsPending(): EmptyResult<Error>
    suspend fun markAllDocumentsPending(): EmptyResult<Error>

    suspend fun counts(): Result<CacheCounts, Error>
}
