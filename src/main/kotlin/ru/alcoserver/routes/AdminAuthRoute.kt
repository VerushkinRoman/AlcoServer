package ru.alcoserver.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import ru.alcoserver.admin.AdminIdentity
import ru.alcoserver.admin.AdminRegistry
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.admin.adminSessionToken
import ru.alcoserver.admin.clearAdminSessionCookie
import ru.alcoserver.admin.setAdminSessionCookie
import ru.alcoserver.optimizer.api.ApiErrorDto
import ru.alcoserver.optimizer.api.SessionRequest
import ru.alcoserver.optimizer.api.SessionResponse

/**
 * Вход и выход администратора:
 * - `POST /admin/api/auth/session` — проверить Firebase ID-токен, сверить email
 *   со списком администраторов и выдать httpOnly-cookie сессии;
 * - `POST /admin/api/auth/logout` — завершить сессию и удалить cookie.
 */
fun Route.adminAuthRoutes(
    sessions: AdminSessionStore,
    registry: AdminRegistry,
    verifyToken: (String?) -> AdminIdentity?,
) {
    post("/admin/api/auth/session") {
        val request = runCatching { call.receive<SessionRequest>() }.getOrNull()
        val idToken = request?.idToken
        if (idToken.isNullOrBlank()) {
            call.respond(HttpStatusCode.Unauthorized, ApiErrorDto("Unauthorized"))
            return@post
        }
        val identity = verifyToken(idToken)
        if (identity == null) {
            call.respond(HttpStatusCode.Unauthorized, ApiErrorDto("Unauthorized"))
            return@post
        }
        val email = identity.email
        if (!registry.isAdmin(email)) {
            call.respond(HttpStatusCode.Forbidden, ApiErrorDto("Forbidden"))
            return@post
        }
        val session = sessions.create(email.orEmpty())
        call.setAdminSessionCookie(session.token, AdminSessionStore.SESSION_TTL_MILLIS / 1000L)
        call.respond(
            SessionResponse(
                ok = true,
                email = session.email,
                redirect = "/admin/app/",
            ),
        )
    }

    post("/admin/api/auth/logout") {
        sessions.revoke(call.adminSessionToken())
        call.clearAdminSessionCookie()
        call.respond(HttpStatusCode.OK, SessionResponse(ok = true, redirect = "/admin"))
    }
}
