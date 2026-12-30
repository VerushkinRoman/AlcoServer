package ru.alcoserver.admin

import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

data class AdminSession(
    val token: String,
    val email: String,
    val expiresAt: Long,
)

/**
 * Серверные сессии администраторов в памяти. При перезапуске сервера сессии
 * теряются — администратор входит заново через Google.
 */
class AdminSessionStore(
    private val registry: AdminRegistry,
    private val ttlMillis: Long = SESSION_TTL_MILLIS,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private val sessions = ConcurrentHashMap<String, AdminSession>()
    private val random = SecureRandom()

    fun create(email: String): AdminSession {
        val token = ByteArray(32).also(random::nextBytes)
            .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val session = AdminSession(
            token = token,
            email = email.trim().lowercase(),
            expiresAt = now() + ttlMillis,
        )
        sessions[token] = session
        return session
    }

    /**
     * Возвращает действующую сессию, если токен существует, не истёк и email
     * всё ещё есть в актуальном списке администраторов. Иначе сессию удаляет.
     */
    fun resolve(token: String?): AdminSession? {
        if (token.isNullOrBlank()) return null
        val session = sessions[token] ?: return null
        if (session.expiresAt <= now() || !registry.isAdmin(session.email)) {
            sessions.remove(token)
            return null
        }
        return session
    }

    fun revoke(token: String?) {
        if (!token.isNullOrBlank()) sessions.remove(token)
    }

    fun cleanupExpired() {
        val current = now()
        sessions.entries.removeIf { it.value.expiresAt <= current }
    }

    companion object {
        const val SESSION_COOKIE = "admin_session"
        const val SESSION_TTL_MILLIS = 7L * 24L * 60L * 60L * 1000L
    }
}
