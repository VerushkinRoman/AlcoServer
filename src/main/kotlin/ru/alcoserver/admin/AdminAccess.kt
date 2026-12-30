package ru.alcoserver.admin

import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header

/** Извлекает токен cookie администратора из заголовка Cookie. */
fun ApplicationCall.adminSessionToken(): String? {
    val header = request.headers[HttpHeaders.Cookie] ?: return null
    val prefix = "${AdminSessionStore.SESSION_COOKIE}="
    return header.split(';')
        .map { it.trim() }
        .firstOrNull { it.startsWith(prefix) }
        ?.removePrefix(prefix)
        ?.takeIf { it.isNotBlank() }
}

/** Возвращает действующую сессию администратора или `null`. */
fun ApplicationCall.adminSession(sessions: AdminSessionStore): AdminSession? =
    sessions.resolve(adminSessionToken())

/** Ставит httpOnly-cookie сессии; `Secure` — только если запрос пришёл по HTTPS. */
fun ApplicationCall.setAdminSessionCookie(token: String, maxAgeSeconds: Long) {
    val secure = isHttpsRequest()
    val cookie = buildString {
        append("${AdminSessionStore.SESSION_COOKIE}=$token")
        append("; Path=/admin")
        append("; HttpOnly")
        append("; SameSite=Lax")
        append("; Max-Age=$maxAgeSeconds")
        if (secure) append("; Secure")
    }
    response.header(HttpHeaders.SetCookie, cookie)
}

fun ApplicationCall.clearAdminSessionCookie() {
    val cookie = "${AdminSessionStore.SESSION_COOKIE}=; Path=/admin; HttpOnly; SameSite=Lax; Max-Age=0"
    response.header(HttpHeaders.SetCookie, cookie)
}

private fun ApplicationCall.isHttpsRequest(): Boolean {
    val forwardedProto = request.headers["X-Forwarded-Proto"]
    if (!forwardedProto.isNullOrBlank()) {
        return forwardedProto.equals("https", ignoreCase = true)
    }
    return request.local.scheme.equals("https", ignoreCase = true)
}
