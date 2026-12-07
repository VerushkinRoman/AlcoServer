package ru.alcoserver.services

import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Одноразовые challenge для проверки verified email.
 *
 * Хранилище живёт в памяти процесса: сервер разворачивается одним инстансом, а challenge
 * живёт минуты. Потребление атомарно — повторная отправка того же ответа не проходит даже
 * при одновременных запросах.
 */
internal class VerifiedEmailChallengeStore(
    private val ttl: Duration = 5.minutes,
    private val maxPending: Int = MAX_PENDING_CHALLENGES,
    private val clock: () -> Instant = { Instant.now() },
) {
    private val pending = ConcurrentHashMap<String, Instant>()

    fun put(nonce: String): Instant {
        val expiresAt = clock().plusMillis(ttl.inWholeMilliseconds)
        purgeIfNeeded(now = clock())
        pending[nonce] = expiresAt
        return expiresAt
    }

    /**
     * Забирает challenge: `true` — он существовал и ещё не истёк, `false` — его нет или срок
     * истёк. В обоих случаях запись удаляется, поэтому повторный вызов всегда возвращает `false`.
     */
    fun consume(nonce: String): Boolean {
        val expiresAt = pending.remove(nonce) ?: return false
        return clock().isBefore(expiresAt)
    }

    fun size(): Int = pending.size

    private fun purgeIfNeeded(now: Instant) {
        if (pending.size < maxPending) return
        pending.entries.removeIf { (_, expiresAt) -> !now.isBefore(expiresAt) }
        // Даже после чистки лимит может быть достигнут: тогда убираем самые старые challenge,
        // чтобы поток запросов не мог вытеснить сервер из памяти.
        if (pending.size >= maxPending) {
            pending.entries
                .sortedBy { it.value }
                .take(pending.size - maxPending + 1)
                .forEach { pending.remove(it.key, it.value) }
        }
    }

    private companion object {
        const val MAX_PENDING_CHALLENGES = 1_000
    }
}
