package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument

/**
 * Роль зеркала: сохраняет документ с payload либо только его метаданные.
 */
internal class CacheMirror(
    private val cache: ScanCacheDataSource,
) {
    suspend fun saveDocument(path: String, payload: String): EmptyResult<Error> =
        cache.upsertDocument(
            document = CachedDocument(path = path, payload = payload, payloadSkipped = false),
            sizeBytes = payload.length,
        )

    suspend fun saveMetadata(path: String, sizeBytes: Int): EmptyResult<Error> =
        cache.upsertDocument(
            document = CachedDocument(path = path, payload = null, payloadSkipped = true),
            sizeBytes = sizeBytes,
        )

    suspend fun document(path: String): Result<CachedDocument?, Error> = cache.document(path)

    suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error> =
        cache.documentsUnder(prefix)

    suspend fun deleteDocument(path: String): EmptyResult<Error> = cache.deleteDocument(path)

    suspend fun deleteSubtree(path: String): EmptyResult<Error> =
        cache.deleteDocumentSubtree(path)
}
