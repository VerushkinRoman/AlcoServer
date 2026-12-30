package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument

interface DocumentCacheDataSource {
    suspend fun upsertDocument(document: CachedDocument, sizeBytes: Int): EmptyResult<Error>
    suspend fun document(path: String): Result<CachedDocument?, Error>
    suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error>
    suspend fun deleteDocument(path: String): EmptyResult<Error>
    suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error>
    suspend fun deleteAllDocuments(): EmptyResult<Error>
}
