package ru.alcoserver.routes

import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.flow.first
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.optimizer.OptimizerEngine
import ru.alcoserver.optimizer.api.BackupEntriesResponse
import ru.alcoserver.optimizer.api.DeletionProgressDto
import ru.alcoserver.optimizer.api.EmailRequest
import ru.alcoserver.optimizer.api.ExportFailedRequest
import ru.alcoserver.optimizer.api.InactiveUsersResponse
import ru.alcoserver.optimizer.api.IncrementalRefreshRequest
import ru.alcoserver.optimizer.api.LostDataSearchRequest
import ru.alcoserver.optimizer.api.MaxReadsRequest
import ru.alcoserver.optimizer.api.OrphanedRegistryResponse
import ru.alcoserver.optimizer.api.RegistryRemoveAllRequest
import ru.alcoserver.optimizer.api.RestoreUserRequest
import ru.alcoserver.optimizer.api.StringListResponse
import ru.alcoserver.optimizer.api.StringResponse
import ru.alcoserver.optimizer.api.UidLookupRequest
import ru.alcoserver.optimizer.api.UidLookupResponse
import ru.alcoserver.optimizer.api.UidRequest
import ru.alcoserver.optimizer.api.DeleteUserRequest

/** Маршруты сканирования, удаления пользователей, бэкапов пользователей, реестра и Auth. */
fun Route.adminScanApiRoutes(engine: OptimizerEngine, sessions: AdminSessionStore) {
    val repo = engine.scanRepository

    post("/scan/start") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MaxReadsRequest>()
        call.respondEmptyResult(repo.startScan(request.maxReads))
    }
    post("/scan/start-incremental") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<IncrementalRefreshRequest>()
        call.respondEmptyResult(repo.startIncrementalRefresh(request.maxReads, request.staleLimit))
    }
    post("/scan/start-full") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<MaxReadsRequest>()
        call.respondEmptyResult(repo.startFullRefresh(request.maxReads))
    }
    post("/scan/stop") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.stopScan())
    }
    post("/scan/pause") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.pauseScan())
    }
    post("/scan/resume") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.resumeScan())
    }
    post("/scan/refresh-inactive") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.refreshInactiveUsers())
    }
    post("/scan/reset-counter") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.resetCounter())
    }
    post("/scan/reset-all") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.resetAll())
    }
    post("/scan/retry-failed") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.retryFailed())
    }
    post("/scan/reset-cache") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.resetCache())
    }
    get("/scan/progress") {
        if (!call.requireAdmin(sessions)) return@get
        val progress = repo.getScanProgress().first()
        call.respond(progress.toDto())
    }
    get("/scan/cache-progress") {
        if (!call.requireAdmin(sessions)) return@get
        val progress = repo.getCacheProgress().first()
        call.respond(progress.toDto())
    }
    get("/scan/inactive-users") {
        if (!call.requireAdmin(sessions)) return@get
        val result = repo.getInactiveUsers().first()
        call.respondResult(result) { users ->
            call.respond(InactiveUsersResponse(users.map { it.toDto() }))
        }
    }
    get("/scan/deletion-progress") {
        if (!call.requireAdmin(sessions)) return@get
        val (deleted, total) = repo.getDeletionProgress().first()
        call.respond(DeletionProgressDto(deleted = deleted, total = total))
    }
    get("/scan/deletion-log") {
        if (!call.requireAdmin(sessions)) return@get
        val log = repo.getDeletionLog().first()
        call.respond(StringListResponse(log))
    }

    post("/users/delete-all") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondResult(repo.deleteAllInactiveUsers()) { result ->
            call.respond(result.toDto())
        }
    }
    post("/users/delete") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<DeleteUserRequest>()
        call.respondEmptyResult(repo.deleteUser(request.userId, request.isAnonymous))
    }
    post("/users/export-failed") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<ExportFailedRequest>()
        val result = repo.exportFailedUsers(request.users.map { it.toModel() })
        call.respondResult(result) { path -> call.respond(StringResponse(path)) }
    }
    post("/deletion/pause") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.pauseDeletion())
    }
    post("/deletion/resume") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.resumeDeletion())
    }
    post("/deletion/stop") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondEmptyResult(repo.stopDeletion())
    }
    post("/uid-lookup") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<UidLookupRequest>()
        call.respondResult(repo.findUidByEmail(request.email)) { uid ->
            call.respond(UidLookupResponse(uid))
        }
    }

    get("/backups") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(repo.getBackupEntries()) { entries ->
            call.respond(BackupEntriesResponse(entries.map { it.toDto() }))
        }
    }
    post("/backups/restore") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<RestoreUserRequest>()
        call.respondEmptyResult(repo.restoreUser(request.entry.toModel()))
    }

    get("/registry/orphaned") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(repo.findOrphanedRegistryUsers()) { (total, users) ->
            call.respond(
                OrphanedRegistryResponse(
                    total = total,
                    users = users.map { it.toDto() },
                ),
            )
        }
    }
    post("/registry/remove") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondEmptyResult(repo.removeRegistryUser(request.email))
    }
    post("/registry/remove-all") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<RegistryRemoveAllRequest>()
        call.respondEmptyResult(repo.removeAllOrphanedRegistryUsers(request.users.map { it.toModel() }))
    }

    get("/auth-cleanup/orphaned") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(repo.findOrphanedAuthUsers()) { users ->
            call.respond(StringListResponse(users))
        }
    }
    post("/auth-cleanup/delete-by-email") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<EmailRequest>()
        call.respondEmptyResult(repo.deleteAuthUserByEmail(request.email))
    }
    post("/auth-cleanup/delete-by-id") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<UidRequest>()
        call.respondEmptyResult(repo.deleteAuthUserByIdentifier(request.uid))
    }

    post("/lost-data/search") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<LostDataSearchRequest>()
        call.respondResult(repo.searchLostData(request.criteria.toModel())) { result ->
            call.respond(result.toDto())
        }
    }
}
