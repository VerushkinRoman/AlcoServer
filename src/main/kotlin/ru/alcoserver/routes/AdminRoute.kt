package ru.alcoserver.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import ru.alcoserver.admin.AdminIdentity
import ru.alcoserver.admin.AdminRegistry
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.admin.adminSession
import ru.alcoserver.optimizer.OptimizerEngine
import ru.alcoserver.optimizer.api.ApiErrorDto
import ru.alcoserver.optimizer.api.MessageResponse
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result

/** Единая точка подключения админки: вход, REST API оптимизатора и wasm-интерфейс. */
fun Route.adminRoute(
    engine: OptimizerEngine,
    sessions: AdminSessionStore,
    registry: AdminRegistry,
    verifyToken: (String?) -> AdminIdentity?,
) {
    adminAuthRoutes(
        sessions = sessions,
        registry = registry,
        verifyToken = verifyToken,
    )
    route("/admin/api") {
        adminScanApiRoutes(engine, sessions)
        adminCacheApiRoutes(engine, sessions)
        adminDatabaseApiRoutes(engine, sessions)
        adminFirestoreApiRoutes(engine, sessions)
    }
}

/** Проверяет cookie-сессию администратора; без неё отвечает 401. */
suspend fun ApplicationCall.requireAdmin(sessions: AdminSessionStore): Boolean {
    if (adminSession(sessions) != null) return true
    respond(HttpStatusCode.Unauthorized, ApiErrorDto("Unauthorized"))
    return false
}

fun errorName(error: Error): String = when (error) {
    is Enum<*> -> error.name
    else -> error::class.simpleName ?: "UnknownError"
}

suspend fun ApplicationCall.respondError(error: Error) {
    respond(HttpStatusCode.InternalServerError, ApiErrorDto(errorName(error)))
}

suspend fun ApplicationCall.respondEmptyResult(result: EmptyResult<Error>) {
    when (result) {
        is Result.Success -> respond(MessageResponse())
        is Result.Error -> respondError(result.error)
    }
}

suspend fun <T> ApplicationCall.respondResult(
    result: Result<T, Error>,
    onSuccess: suspend (T) -> Unit,
) {
    when (result) {
        is Result.Success -> onSuccess(result.data)
        is Result.Error -> respondError(result.error)
    }
}

