package ru.alcoserver.services

import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Одноразовые challenge для WebAuthn (passkey).
 *
 * Challenge — это и есть случайные байты, которые уходят аутентификатору в опциях; сервер
 * помнит только их base64url-строку вместе с назначением и сроком. Запись удаляется при
 * первой попытке использования, поэтому повторный ответ на тот же challenge отклоняется даже
 * при неудачной проверке.
 */
internal class PasskeyChallengeStore(
    private val ttl: Duration = Duration.ofMinutes(5),
    private val maxPending: Int = MAX_PENDING,
    private val clock: () -> Instant = { Instant.now() },
    private val random: SecureRandom = SecureRandom(),
) {
    enum class Purpose {
        Registration,
        Authentication,
    }

    data class Entry(
        val purpose: Purpose,
        val uid: String?,
        val expiresAt: Instant,
    )

    private val pending = ConcurrentHashMap<String, Entry>()

    /** `null` — лимит ожидающих challenge исчерпан. */
    fun issue(purpose: Purpose, uid: String? = null): String? {
        purgeExpired()
        if (pending.size >= maxPending) return null
        val bytes = ByteArray(CHALLENGE_BYTES)
        random.nextBytes(bytes)
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        pending[challenge] = Entry(
            purpose = purpose,
            uid = uid,
            expiresAt = clock().plusMillis(ttl.toMillis()),
        )
        return challenge
    }

    /** `null` — challenge неизвестен или истёк. */
    fun consume(challenge: String): Entry? {
        val entry = pending.remove(challenge) ?: return null
        return entry.takeIf { clock().isBefore(it.expiresAt) }
    }

    private fun purgeExpired() {
        val now = clock()
        pending.entries.removeIf { !now.isBefore(it.value.expiresAt) }
    }

    private companion object {
        const val CHALLENGE_BYTES = 32
        const val MAX_PENDING = 1024
    }
}
