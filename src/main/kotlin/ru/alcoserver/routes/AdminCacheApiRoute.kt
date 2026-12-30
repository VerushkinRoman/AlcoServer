package ru.alcoserver.routes

import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.optimizer.OptimizerEngine
import ru.alcoserver.optimizer.api.CacheCountsResponse
import ru.alcoserver.optimizer.api.CachePassRecordResponse
import ru.alcoserver.optimizer.api.CachedDaysResponse
import ru.alcoserver.optimizer.api.CachedDocumentResponse
import ru.alcoserver.optimizer.api.CachedDocumentsResponse
import ru.alcoserver.optimizer.api.CachedRegistryUserDto
import ru.alcoserver.optimizer.api.CachedRegistryUserResponse
import ru.alcoserver.optimizer.api.DaysForUserRequest
import ru.alcoserver.optimizer.api.DeleteObjectsRequest
import ru.alcoserver.optimizer.api.DeleteUserDataRequest
import ru.alcoserver.optimizer.api.EmailRequest
import ru.alcoserver.optimizer.api.FinishPassRequest
import ru.alcoserver.optimizer.api.IntResponse
import ru.alcoserver.optimizer.api.LimitRequest
import ru.alcoserver.optimizer.api.LogicalUsersResponse
import ru.alcoserver.optimizer.api.ManifestObjectDto
import ru.alcoserver.optimizer.api.ManifestObjectResponse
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

/** Маршруты локального кэша: зеркало документов, проекция, проходы и манифест. */
fun Route.adminCacheApiRoutes(engine: OptimizerEngine, sessions: AdminSessionStore) {
    val cache = engine.scanCache

    post("/cache/document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondResult(cache.document(request.path)) { doc ->
            call.respond(CachedDocumentResponse(doc?.toDto()))
        }
    }
    post("/cache/documents-under") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondResult(cache.documentsUnder(request.path)) { docs ->
            call.respond(CachedDocumentsResponse(docs.map { it.toDto() }))
        }
    }
    post("/cache/save-document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<SaveDocumentRequest>()
        call.respondEmptyResult(cache.saveDocument(request.path, request.payload, request.sizeBytes))
    }
    post("/cache/save-document-metadata") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<SaveDocumentMetadataRequest>()
        call.respondEmptyResult(cache.saveDocumentMetadata(request.path, request.sizeBytes))
    }
    post("/cache/delete-document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondEmptyResult(cache.deleteDocumentByPath(request.path))
    }
    post("/cache/delete-subtree") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<PathRequest>()
        call.respondEmptyResult(cache.deleteDocumentSubtree(request.path))
    }

    post("/cache/project-document") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<ProjectDocumentRequest>()
        call.respondEmptyResult(cache.projectDocument(request.path, request.payload))
    }
    post("/cache/days-for-user") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DaysForUserRequest>()
        call.respondResult(cache.daysForUser(request.userId)) { days ->
            call.respond(CachedDaysResponse(days.map { it.toDto() }))
        }
    }
    get("/cache/user-ids-with-days") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.userIdsWithDays()) { ids ->
            call.respond(StringListResponse(ids))
        }
    }
    get("/cache/summaries") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.summaries()) { summaries ->
            call.respond(SummariesResponse(summaries.map { it.toDto() }))
        }
    }
    get("/cache/day-record-count") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.dayRecordCount()) { count ->
            call.respond(IntResponse(count))
        }
    }
    get("/cache/logical-users") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.logicalUsers()) { users ->
            call.respond(LogicalUsersResponse(users.map { it.toDto() }))
        }
    }
    post("/cache/registry-user") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondResult(cache.registryUser(request.email)) { user ->
            call.respond(CachedRegistryUserResponse(user?.toDto()))
        }
    }
    post("/cache/save-registry-user") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<CachedRegistryUserDto>()
        call.respondEmptyResult(cache.saveRegistryUser(request.toModel()))
    }
    post("/cache/delete-registry-user") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondEmptyResult(cache.deleteRegistryUser(request.email))
    }
    post("/cache/delete-user-data") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DeleteUserDataRequest>()
        call.respondEmptyResult(cache.deleteUserData(request.userId, request.email, request.uid))
    }

    get("/cache/pass/current") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.currentPass()) { pass ->
            call.respond(CachePassRecordResponse(pass?.toDto()))
        }
    }
    post("/cache/pass/open") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<OpenPassRequest>()
        call.respondEmptyResult(cache.openPass(request.readsDay, request.readsToday, request.maxReads))
    }
    post("/cache/pass/mark-manifest-ready") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MarkDoneRequest>()
        call.respondEmptyResult(cache.markManifestReady(request.at))
    }
    post("/cache/pass/pause") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.pausePass())
    }
    post("/cache/pass/resume") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.resumePass())
    }
    post("/cache/pass/update-reads") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<UpdateReadsRequest>()
        call.respondEmptyResult(cache.updateReads(request.readsUsed, request.readsToday))
    }
    post("/cache/pass/finish") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<FinishPassRequest>()
        call.respondEmptyResult(
            cache.finishPass(request.state.toModel(), request.stopReason?.toModel(), request.finishedAt),
        )
    }

    post("/cache/manifest/add") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<ManifestObjectDto>()
        call.respondEmptyResult(cache.addManifestObject(request.toModel()))
    }
    post("/cache/manifest/next-pending") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<LimitRequest>()
        call.respondResult(cache.nextPending(request.limit)) { objects ->
            call.respond(ManifestObjectsResponse(objects.map { it.toDto() }))
        }
    }
    get("/cache/manifest/next-pending-collection") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.nextPendingCollection()) { item ->
            call.respond(ManifestObjectResponse(item?.toDto()))
        }
    }
    post("/cache/manifest/next-failed") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<LimitRequest>()
        call.respondResult(cache.nextFailed(request.limit)) { objects ->
            call.respond(ManifestObjectsResponse(objects.map { it.toDto() }))
        }
    }
    post("/cache/manifest/mark-done") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MarkDoneRequest>()
        call.respondEmptyResult(cache.markDone(request.path, request.at))
    }
    post("/cache/manifest/mark-collection-done") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MarkDoneRequest>()
        call.respondEmptyResult(cache.markCollectionDone(request.path, request.at))
    }
    post("/cache/manifest/mark-failed") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MarkFailedRequest>()
        call.respondEmptyResult(cache.markFailed(request.path, request.attempts, request.error, request.at))
    }
    post("/cache/manifest/reset-failed") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.resetFailedToPending())
    }
    post("/cache/manifest/reset-collections") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.resetCollectionsToPending())
    }
    post("/cache/manifest/mark-stale") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MarkStaleRequest>()
        call.respondEmptyResult(cache.markStaleCalendarsPending(request.olderThan, request.limit))
    }
    post("/cache/manifest/mark-all-calendars") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.markAllCalendarsPending())
    }
    get("/cache/manifest/all-paths") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.allObjectPaths()) { paths ->
            call.respond(StringListResponse(paths))
        }
    }
    post("/cache/manifest/delete-objects") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DeleteObjectsRequest>()
        call.respondEmptyResult(cache.deleteObjects(request.paths))
    }
    post("/cache/manifest/purge-phantom") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondResult(cache.purgePhantomObjects()) { count ->
            call.respond(IntResponse(count))
        }
    }
    get("/cache/manifest/counts") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(cache.counts()) { counts ->
            call.respond(CacheCountsResponse(counts.toDto()))
        }
    }

    post("/cache/reset") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.resetCache())
    }
    post("/cache/mark-all-documents-pending") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(cache.markAllDocumentsPending())
    }
}
