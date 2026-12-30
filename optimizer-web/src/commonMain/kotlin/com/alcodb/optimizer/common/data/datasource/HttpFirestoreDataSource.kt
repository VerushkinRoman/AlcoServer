package com.alcodb.optimizer.common.data.datasource

import com.alcodb.optimizer.common.data.network.ApiClient
import com.alcodb.optimizer.common.data.network.getResult
import com.alcodb.optimizer.common.data.network.postEmpty
import com.alcodb.optimizer.common.data.network.postEmptyBody
import com.alcodb.optimizer.common.data.network.postResult
import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.common.domain.utils.map
import com.alcodb.optimizer.feature_scan.data.network.jsonObjectToMap
import kotlinx.serialization.json.JsonObject
import com.alcodb.optimizer.feature_scan.data.network.mapToJsonObject
import ru.alcoserver.optimizer.api.AuthUserRecordsResponse
import ru.alcoserver.optimizer.api.CollectionRequest
import ru.alcoserver.optimizer.api.DeleteFieldRequest
import ru.alcoserver.optimizer.api.DocumentRequest
import ru.alcoserver.optimizer.api.DocumentResponse
import ru.alcoserver.optimizer.api.EmailRequest
import ru.alcoserver.optimizer.api.LongResponse
import ru.alcoserver.optimizer.api.MessageResponse
import ru.alcoserver.optimizer.api.PathRequest
import ru.alcoserver.optimizer.api.SetDocumentRequest
import ru.alcoserver.optimizer.api.SetRegistryUserRequest
import ru.alcoserver.optimizer.api.StringListResponse
import ru.alcoserver.optimizer.api.UidRequest

internal class HttpFirestoreDataSource(
    private val api: ApiClient,
) : FirestoreDataSource {
    private var initialized: Boolean = false
    private var localReadCount: Long = 0L

    override suspend fun initialize(): EmptyResult<Error> {
        val result = api.postResult<MessageResponse, MessageResponse>(
            "/admin/api/firestore/initialize",
            MessageResponse(),
        )
        if (result is Result.Success) initialized = true
        return when (result) {
            is Result.Success -> Result.Success(Unit)
            is Result.Error -> Result.Error(result.error)
        }
    }

    override fun isInitialized(): Boolean = initialized

    override fun getReadCount(): Long = localReadCount

    override fun resetReadCount() {
        localReadCount = 0L
    }

    override suspend fun listCollections(): Result<List<String>, Error> =
        api.getResult<StringListResponse>("/admin/api/firestore/collections").map { it.items }

    override suspend fun listDocumentsByPath(collectionPath: String): Result<List<String>, Error> =
        api.postResult<PathRequest, StringListResponse>(
            "/admin/api/firestore/documents-by-path",
            PathRequest(collectionPath),
        ).map { it.items }

    override suspend fun listSubcollections(documentPath: String): Result<List<String>, Error> =
        api.postResult<PathRequest, StringListResponse>(
            "/admin/api/firestore/subcollections",
            PathRequest(documentPath),
        ).map { it.items }

    override suspend fun getDocumentByPath(path: String): Result<Map<String, Any>?, Error> =
        api.postResult<PathRequest, DocumentResponse>(
            "/admin/api/firestore/document-by-path",
            PathRequest(path),
        ).map { response -> toMap(response.data) }

    override suspend fun deleteDocumentByPath(path: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-document-by-path", PathRequest(path))

    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-subtree", PathRequest(path))

    override suspend fun listDocuments(collection: String): Result<List<String>, Error> =
        api.postResult<CollectionRequest, StringListResponse>(
            "/admin/api/firestore/documents",
            CollectionRequest(collection),
        ).map { it.items }

    override suspend fun getDocument(collection: String, document: String): Result<Map<String, Any>?, Error> =
        api.postResult<DocumentRequest, DocumentResponse>(
            "/admin/api/firestore/document",
            DocumentRequest(collection, document),
        ).map { response -> toMap(response.data) }

    override suspend fun deleteDocument(collection: String, document: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-document", DocumentRequest(collection, document))

    override suspend fun deleteCollectionRecursive(collection: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-collection", CollectionRequest(collection))

    override suspend fun setDocumentMerge(
        collection: String,
        document: String,
        data: Map<String, Any?>,
    ): EmptyResult<Error> = api.postEmptyBody(
        "/admin/api/firestore/set-document",
        SetDocumentRequest(collection, document, mapToJsonObject(data)),
    )

    override suspend fun deleteField(path: String, field: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-field", DeleteFieldRequest(path, field))

    override suspend fun getRegistryEmails(): Result<List<String>, Error> =
        api.getResult<StringListResponse>("/admin/api/firestore/registry-emails").map { it.items }

    override suspend fun getRegistryUserData(email: String): Result<Map<String, Any>?, Error> =
        api.postResult<EmailRequest, DocumentResponse>(
            "/admin/api/firestore/registry-data",
            EmailRequest(email),
        ).map { response -> toMap(response.data) }

    override suspend fun setRegistryUserData(email: String, data: Map<String, Any?>): EmptyResult<Error> =
        api.postEmptyBody(
            "/admin/api/firestore/set-registry-data",
            SetRegistryUserRequest(email, mapToJsonObject(data)),
        )

    override suspend fun deleteRegistryEmail(email: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-registry-email", EmailRequest(email))

    override suspend fun deleteAuthUser(uid: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-auth-user", UidRequest(uid))

    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/firestore/delete-auth-user-by-email", EmailRequest(email))

    override suspend fun listAllAuthUsers(): Result<List<String>, Error> =
        api.getResult<StringListResponse>("/admin/api/firestore/auth-users").map { it.items }

    override suspend fun listAllAuthUserRecords(): Result<List<AuthUserRecord>, Error> =
        api.getResult<AuthUserRecordsResponse>("/admin/api/firestore/auth-user-records")
            .map { response -> response.users.map { AuthUserRecord(it.uid, it.email) } }
}


@Suppress("UNCHECKED_CAST")
private fun toMap(data: JsonObject?): Map<String, Any>? =
    data?.let { jsonObjectToMap(it) as Map<String, Any> }
