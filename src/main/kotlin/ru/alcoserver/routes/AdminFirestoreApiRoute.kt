package ru.alcoserver.routes

import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.optimizer.OptimizerEngine
import ru.alcoserver.optimizer.api.AuthUserRecordDto
import ru.alcoserver.optimizer.api.AuthUserRecordsResponse
import ru.alcoserver.optimizer.api.BoolResponse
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
import ru.alcoserver.optimizer.common.domain.utils.DataError

/** Общие операции Firestore/Auth для веб-интерфейса (копирование документов, справка). */
fun Route.adminFirestoreApiRoutes(engine: OptimizerEngine, sessions: AdminSessionStore) {
    val firestore = engine.firestore

    get("/firestore/initialized") {
        if (!call.requireAdmin(sessions)) return@get
        call.respond(BoolResponse(firestore.isInitialized()))
    }
    post("/firestore/initialize") {
        if (!call.requireAdmin(sessions)) return@post
        if (firestore.isInitialized()) {
            call.respond(MessageResponse())
        } else {
            call.respondError(DataError.InitializationError)
        }
    }
    get("/firestore/read-count") {
        if (!call.requireAdmin(sessions)) return@get
        call.respond(LongResponse(firestore.getReadCount()))
    }
    post("/firestore/reset-read-count") {
        if (!call.requireAdmin(sessions)) return@post
        firestore.resetReadCount()
        call.respond(MessageResponse())
    }
    get("/firestore/collections") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(firestore.listCollections()) { items -> call.respond(StringListResponse(items)) }
    }
    post("/firestore/documents") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<CollectionRequest>()
        call.respondResult(firestore.listDocuments(request.collection)) { items ->
            call.respond(StringListResponse(items))
        }
    }
    post("/firestore/documents-by-path") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondResult(firestore.listDocumentsByPath(request.path)) { items ->
            call.respond(StringListResponse(items))
        }
    }
    post("/firestore/subcollections") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondResult(firestore.listSubcollections(request.path)) { items ->
            call.respond(StringListResponse(items))
        }
    }
    post("/firestore/document-by-path") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondResult(firestore.getDocumentByPath(request.path)) { data ->
            call.respond(DocumentResponse(data?.let(::mapToJsonObject)))
        }
    }
    post("/firestore/document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DocumentRequest>()
        call.respondResult(firestore.getDocument(request.collection, request.document)) { data ->
            call.respond(DocumentResponse(data?.let(::mapToJsonObject)))
        }
    }
    post("/firestore/set-document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<SetDocumentRequest>()
        call.respondEmptyResult(
            firestore.setDocumentMerge(
                request.collection,
                request.document,
                jsonObjectToMap(request.data),
            ),
        )
    }
    post("/firestore/delete-document-by-path") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondEmptyResult(firestore.deleteDocumentByPath(request.path))
    }
    post("/firestore/delete-document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DocumentRequest>()
        call.respondEmptyResult(firestore.deleteDocument(request.collection, request.document))
    }
    post("/firestore/delete-subtree") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondEmptyResult(firestore.deleteDocumentSubtree(request.path))
    }
    post("/firestore/delete-collection") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<CollectionRequest>()
        call.respondEmptyResult(firestore.deleteCollectionRecursive(request.collection))
    }
    post("/firestore/delete-field") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DeleteFieldRequest>()
        call.respondEmptyResult(firestore.deleteField(request.path, request.field))
    }
    get("/firestore/registry-emails") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(firestore.getRegistryEmails()) { items ->
            call.respond(StringListResponse(items))
        }
    }
    post("/firestore/registry-data") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondResult(firestore.getRegistryUserData(request.email)) { data ->
            call.respond(DocumentResponse(data?.let(::mapToJsonObject)))
        }
    }
    post("/firestore/set-registry-data") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<SetRegistryUserRequest>()
        call.respondEmptyResult(firestore.setRegistryUserData(request.email, jsonObjectToMap(request.data)))
    }
    post("/firestore/delete-registry-email") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondEmptyResult(firestore.deleteRegistryEmail(request.email))
    }
    get("/firestore/auth-users") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(firestore.listAllAuthUsers()) { items ->
            call.respond(StringListResponse(items))
        }
    }
    get("/firestore/auth-user-records") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(firestore.listAllAuthUserRecords()) { records ->
            call.respond(AuthUserRecordsResponse(records.map { AuthUserRecordDto(it.uid, it.email) }))
        }
    }
    post("/firestore/delete-auth-user") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<UidRequest>()
        call.respondEmptyResult(firestore.deleteAuthUser(request.uid))
    }
    post("/firestore/delete-auth-user-by-email") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondEmptyResult(firestore.deleteAuthUserByEmail(request.email))
    }
}
