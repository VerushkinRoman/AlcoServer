package com.alcodb.optimizer.feature_scan.domain.repository

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.models.CachedDocument

interface CacheMirrorRepository {
    suspend fun document(path: String): Result<CachedDocument?, Error>
    suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error>
    suspend fun saveDocument(path: String, payload: String, sizeBytes: Int): EmptyResult<Error>
    suspend fun saveDocumentMetadata(path: String, sizeBytes: Int): EmptyResult<Error>
    suspend fun deleteDocumentByPath(path: String): EmptyResult<Error>
    suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error>
}
