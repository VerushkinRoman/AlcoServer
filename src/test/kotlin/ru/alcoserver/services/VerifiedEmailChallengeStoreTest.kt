package ru.alcoserver.services

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class VerifiedEmailChallengeStoreTest {
    private var now: Instant = Instant.parse("2026-12-07T10:00:00Z")

    private fun store() = VerifiedEmailChallengeStore(
        ttl = 5.minutes,
        clock = { now },
    )

    @Test
    fun `challenge can be consumed only once`() {
        val store = store()
        store.put("nonce-1")

        assertTrue(store.consume("nonce-1"))
        assertFalse(store.consume("nonce-1"))
        assertEquals(0, store.size())
    }

    @Test
    fun `expired challenge is rejected and removed`() {
        val store = store()
        store.put("nonce-1")
        now = now.plusSeconds(6 * 60)

        assertFalse(store.consume("nonce-1"))
        assertEquals(0, store.size())
    }

    @Test
    fun `unknown challenge is rejected`() {
        assertFalse(store().consume("unknown"))
    }
}
