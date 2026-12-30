package com.alcodb.optimizer.common.data.datasource

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result

interface FirestoreDocumentDataSource {
    suspend fun listCollections(): Result<List<String>, Error>
    suspend fun listDocumentsByPath(collectionPath: String): Result<List<String>, Error>
    suspend fun listSubcollections(documentPath: String): Result<List<String>, Error>
    suspend fun getDocumentByPath(path: String): Result<Map<String, Any>?, Error>
    suspend fun deleteDocumentByPath(path: String): EmptyResult<Error>
    suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error>
    suspend fun listDocuments(collection: String): Result<List<String>, Error>
    suspend fun getDocument(collection: String, document: String): Result<Map<String, Any>?, Error>
    suspend fun deleteDocument(collection: String, document: String): EmptyResult<Error>
    suspend fun deleteCollectionRecursive(collection: String): EmptyResult<Error>
    suspend fun setDocumentMerge(
        collection: String,
        document: String,
        data: Map<String, Any?>,
    ): EmptyResult<Error>
}
