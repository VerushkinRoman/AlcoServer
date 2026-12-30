package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument

interface CacheMirrorRepository {
    suspend fun document(path: String): Result<CachedDocument?, Error>
    suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error>
    suspend fun saveDocument(path: String, payload: String, sizeBytes: Int): EmptyResult<Error>
    suspend fun saveDocumentMetadata(path: String, sizeBytes: Int): EmptyResult<Error>
    suspend fun deleteDocumentByPath(path: String): EmptyResult<Error>
    suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error>
}
