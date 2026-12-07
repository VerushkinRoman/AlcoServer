package ru.alcoserver.services

import ru.alcoserver.models.PasskeyAuthenticationOptionsResponse
import ru.alcoserver.models.PasskeyAuthenticationResponse
import ru.alcoserver.models.PasskeyAuthenticationVerifyRequest
import ru.alcoserver.models.PasskeyFailureCode
import ru.alcoserver.models.PasskeyListResponse
import ru.alcoserver.models.PasskeyRegistrationOptionsResponse
import ru.alcoserver.models.PasskeyRegistrationResponse
import ru.alcoserver.models.PasskeyRegistrationVerifyRequest
import ru.alcoserver.models.PasskeyRevokeRequest
import ru.alcoserver.models.PasskeyRevokeResponse
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PasskeyServiceTest {
    private val fixture = WebAuthnFixture()
    private val store = InMemoryPasskeyStore()
    private val accounts = FakePasskeyAccountStore()
    private val service = PasskeyService(
        challengeStore = PasskeyChallengeStore(),
        store = store,
        verifier = WebAuthnVerifier(),
        accounts = accounts,
        rpId = fixture.rpId,
        rpName = "Alco Calendar",
        allowedOrigins = setOf(fixture.origin),
    )

    @Test
    fun `registration options carry challenge and rp`() {
        val options = registrationOptions()
        assertTrue(options.requestJson.contains(fixture.rpId))
        assertTrue(options.requestJson.contains(options.challengeId))
        assertEquals(false, options.hasExistingPasskey)
    }

    @Test
    fun `registration stores the key and cannot be replayed`() {
        val challengeId = registrationChallenge()
        val request = PasskeyRegistrationVerifyRequest(
            challengeId = challengeId,
            credentialJson = fixture.registrationJson(challengeId),
        )
        val first = assertIs<PasskeyOutcome.Success<PasskeyRegistrationResponse>>(
            service.verifyRegistration(UID, request)
        )
        assertEquals(fixture.credentialIdEncoded, first.value.passkeyId)
        assertEquals(1, store.items.size)

        val replay = assertIs<PasskeyOutcome.Failure>(service.verifyRegistration(UID, request))
        assertEquals(PasskeyFailureCode.ChallengeUnknown, replay.code)
    }

    @Test
    fun `registration challenge belongs to the account`() {
        val challengeId = registrationChallenge()
        val result = service.verifyRegistration(
            uid = "another-uid",
            request = PasskeyRegistrationVerifyRequest(challengeId, fixture.registrationJson(challengeId)),
        )
        assertEquals(PasskeyFailureCode.InvalidRequest, assertIs<PasskeyOutcome.Failure>(result).code)
        assertTrue(store.items.isEmpty())
    }

    @Test
    fun `second registration options report an existing key`() {
        registerPasskey()
        assertTrue(registrationOptions().hasExistingPasskey)
    }

    @Test
    fun `authentication mints a token and advances the counter`() {
        registerPasskey()
        val challengeId = authenticationChallenge()
        val result = service.verifyAuthentication(
            PasskeyAuthenticationVerifyRequest(
                challengeId = challengeId,
                credentialJson = fixture.assertionJson(challengeId, signCount = 2),
            )
        )
        val value = assertIs<PasskeyOutcome.Success<PasskeyAuthenticationResponse>>(result).value
        assertEquals(accounts.token, value.customToken)
        assertEquals(2, store.items.getValue(fixture.credentialIdEncoded).signCount)
    }

    @Test
    fun `authentication rejects a credential regression`() {
        registerPasskey()
        authenticate(signCount = 5)
        val challengeId = authenticationChallenge()
        val result = service.verifyAuthentication(
            PasskeyAuthenticationVerifyRequest(
                challengeId = challengeId,
                credentialJson = fixture.assertionJson(challengeId, signCount = 3),
            )
        )
        assertEquals(PasskeyFailureCode.CounterRegressed, assertIs<PasskeyOutcome.Failure>(result).code)
    }

    @Test
    fun `authentication rejects an unknown credential`() {
        val challengeId = authenticationChallenge()
        val result = service.verifyAuthentication(
            PasskeyAuthenticationVerifyRequest(
                challengeId = challengeId,
                credentialJson = fixture.assertionJson(
                    challenge = challengeId,
                    credentialId = ByteArray(16) { 7 },
                ),
            )
        )
        assertEquals(PasskeyFailureCode.CredentialUnknown, assertIs<PasskeyOutcome.Failure>(result).code)
    }

    @Test
    fun `disables the flow by configuration`() {
        val disabled = PasskeyService(
            challengeStore = PasskeyChallengeStore(),
            store = store,
            verifier = WebAuthnVerifier(),
            accounts = accounts,
            rpId = fixture.rpId,
            rpName = "Alco Calendar",
            enabled = false,
        )
        assertEquals(
            PasskeyFailureCode.Disabled,
            assertIs<PasskeyOutcome.Failure>(disabled.authenticationOptions()).code,
        )
    }

    @Test
    fun `list returns only the caller's keys`() {
        store.save(
            StoredPasskey(
                credentialId = "own",
                uid = UID,
                algorithm = -7,
                publicKeyEncoded = ByteArray(4),
                signCount = 0,
                transports = emptyList(),
                createdAt = Instant.ofEpochMilli(1_000),
            )
        )
        store.save(
            StoredPasskey(
                credentialId = "someone-else",
                uid = "uid-2",
                algorithm = -7,
                publicKeyEncoded = ByteArray(4),
                signCount = 0,
                transports = emptyList(),
                createdAt = Instant.ofEpochMilli(2_000),
            )
        )

        val response = assertIs<PasskeyOutcome.Success<PasskeyListResponse>>(
            service.list(UID)
        ).value
        assertEquals(listOf("own"), response.passkeys.map { it.credentialId })
        assertEquals(1_000, response.passkeys.single().createdAtEpochMillis)
    }

    @Test
    fun `revoke deletes a key of the account and blocks sign-in with it`() {
        registerPasskey()
        val revoked = assertIs<PasskeyOutcome.Success<PasskeyRevokeResponse>>(
            service.revoke(UID, PasskeyRevokeRequest(fixture.credentialIdEncoded))
        ).value
        assertTrue(revoked.revoked)
        assertTrue(store.items.isEmpty())

        val challengeId = authenticationChallenge()
        val result = service.verifyAuthentication(
            PasskeyAuthenticationVerifyRequest(
                challengeId = challengeId,
                credentialJson = fixture.assertionJson(challengeId),
            )
        )
        assertEquals(PasskeyFailureCode.CredentialUnknown, assertIs<PasskeyOutcome.Failure>(result).code)
    }

    @Test
    fun `revoke does not touch a key of another account`() {
        registerPasskey()
        val result = service.revoke("uid-2", PasskeyRevokeRequest(fixture.credentialIdEncoded))
        assertEquals(PasskeyFailureCode.CredentialUnknown, assertIs<PasskeyOutcome.Failure>(result).code)
        assertEquals(1, store.items.size)
    }

    @Test
    fun `revoke rejects a blank credential id`() {
        val result = service.revoke(UID, PasskeyRevokeRequest("  "))
        assertEquals(PasskeyFailureCode.InvalidRequest, assertIs<PasskeyOutcome.Failure>(result).code)
    }

    private fun registrationOptions(): PasskeyRegistrationOptionsResponse =
        assertIs<PasskeyOutcome.Success<PasskeyRegistrationOptionsResponse>>(
            service.registrationOptions(UID)
        ).value

    private fun registrationChallenge(): String = registrationOptions().challengeId

    private fun authenticationChallenge(): String =
        assertIs<PasskeyOutcome.Success<PasskeyAuthenticationOptionsResponse>>(
            service.authenticationOptions()
        ).value.challengeId

    private fun registerPasskey() {
        val challengeId = registrationChallenge()
        service.verifyRegistration(
            UID,
            PasskeyRegistrationVerifyRequest(challengeId, fixture.registrationJson(challengeId)),
        )
    }

    private fun authenticate(signCount: Long) {
        val challengeId = authenticationChallenge()
        service.verifyAuthentication(
            PasskeyAuthenticationVerifyRequest(
                challengeId = challengeId,
                credentialJson = fixture.assertionJson(challengeId, signCount = signCount),
            )
        )
    }

    private class InMemoryPasskeyStore : PasskeyStore {
        val items = mutableMapOf<String, StoredPasskey>()

        override fun save(passkey: StoredPasskey) {
            items[passkey.credentialId] = passkey
        }

        override fun find(credentialId: String): StoredPasskey? = items[credentialId]

        override fun listByUid(uid: String): List<StoredPasskey> =
            items.values.filter { it.uid == uid }

        override fun recordAuthentication(credentialId: String, signCount: Long, at: Instant) {
            items[credentialId] = items.getValue(credentialId).copy(
                signCount = signCount,
                lastUsedAt = at,
            )
        }

        override fun delete(credentialId: String, uid: String): Boolean {
            val passkey = items[credentialId] ?: return false
            if (passkey.uid != uid) return false
            items.remove(credentialId)
            return true
        }
    }

    private class FakePasskeyAccountStore : PasskeyAccountStore {
        val token = "custom-token"

        override fun account(uid: String): PasskeyAccount =
            PasskeyAccount(uid = uid, email = "jane@example.com", displayName = "Jane Doe")

        override fun signInToken(uid: String): String = token
    }

    private companion object {
        const val UID = "uid-1"
    }
}
