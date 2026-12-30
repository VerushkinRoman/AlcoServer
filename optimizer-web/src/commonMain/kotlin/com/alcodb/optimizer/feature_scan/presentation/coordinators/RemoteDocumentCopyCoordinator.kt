package com.alcodb.optimizer.feature_scan.presentation.coordinators

import com.alcodb.optimizer.common.data.datasource.FirestoreDocumentDataSource
import com.alcodb.optimizer.common.domain.utils.DataError
import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.EmptySuccessResult
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.repository.ScanCacheRepository
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class RemoteDocumentCopyCoordinator(
    private val firestore: FirestoreDocumentDataSource,
    private val cache: ScanCacheRepository? = null,
) {
    suspend fun searchCollections(query: String): Result<List<String>, Error> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.Success(emptyList())
        return when (val result = firestore.listCollections()) {
            is Result.Error -> result
            is Result.Success -> Result.Success(
                result.data.filter { it.contains(trimmed, ignoreCase = true) },
            )
        }
    }

    suspend fun listDocuments(collection: String): Result<List<String>, Error> =
        firestore.listDocumentsByPath(collection)

    suspend fun getDocument(collection: String, document: String): Result<Map<String, Any>?, Error> =
        firestore.getDocument(collection, document)

    suspend fun copy(
        sourceCollection: String,
        sourceDocument: String,
        targetCollection: String,
        targetDocument: String,
    ): EmptyResult<Error> {
        val source = firestore.getDocument(sourceCollection, sourceDocument)
        return when (source) {
            is Result.Error -> source
            is Result.Success -> {
                val data = source.data ?: return Result.Error(DataError.ReadError)
                when (val remote = firestore.setDocumentMerge(targetCollection, targetDocument, data)) {
                    is Result.Error -> remote
                    is Result.Success -> updateCache(targetCollection, targetDocument, data)
                }
            }
        }
    }

    private suspend fun updateCache(
        targetCollection: String,
        targetDocument: String,
        data: Map<String, Any>,
    ): EmptyResult<Error> {
        val localCache = cache ?: return EmptySuccessResult
        val path = "$targetCollection/$targetDocument"
        val payload = datesPayload(data)
        when (val saved = localCache.saveDocument(path, payload, payload.length)) {
            is Result.Error -> return saved
            is Result.Success -> Unit
        }
        return localCache.projectDocument(path, payload)
    }

    private fun datesPayload(data: Map<String, Any>): String =
        buildJsonObject {
            data.forEach { (dayKey, dayValue) ->
                val fields = dayValue as? Map<*, *> ?: return@forEach
                put(
                    dayKey,
                    buildJsonObject {
                        fields.forEach { (rawField, rawValue) ->
                            val field = rawField as? String ?: return@forEach
                            when (rawValue) {
                                is Number -> put(field, rawValue.toLong())
                                is String -> put(field, rawValue)
                            }
                        }
                    },
                )
            }
        }.toString()
}
