package ru.alcoserver.services

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WebAuthnVerifierTest {
    private val fixture = WebAuthnFixture()
    private val verifier = WebAuthnVerifier()
    private val challenge = "dGVzdC1jaGFsbGVuZ2U"
    private val origins = setOf(fixture.origin)

    @Test
    fun `accepts valid registration`() {
        val result = verifier.verifyRegistration(
            responseJson = fixture.registrationJson(challenge),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
        )
        val registration = (result as WebAuthnResult.Success).value
        assertEquals(fixture.credentialIdEncoded, registration.credentialId)
        assertEquals(-7, registration.algorithm)
        assertEquals(1, registration.signCount)
        assertEquals(listOf("internal"), registration.transports)
        assertTrue(registration.publicKeyEncoded.isNotEmpty())
    }

    @Test
    fun `rejects registration for another challenge`() {
        val result = verifier.verifyRegistration(
            responseJson = fixture.registrationJson("b3RoZXItY2hhbGxlbmdl"),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
        )
        assertEquals(WebAuthnRejection.ChallengeMismatch, (result as WebAuthnResult.Failure).reason)
    }

    @Test
    fun `rejects registration from another origin`() {
        val result = verifier.verifyRegistration(
            responseJson = fixture.registrationJson(challenge, origin = WebAuthnFixture.ORIGIN_OTHER),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
        )
        assertEquals(WebAuthnRejection.OriginMismatch, (result as WebAuthnResult.Failure).reason)
    }

    @Test
    fun `rejects registration bound to another rp id`() {
        val result = verifier.verifyRegistration(
            responseJson = fixture.registrationJson(challenge, rpId = "evil.example.com"),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
        )
        assertEquals(WebAuthnRejection.RpIdMismatch, (result as WebAuthnResult.Failure).reason)
    }

    @Test
    fun `accepts assertion signed by the registered key`() {
        val result = verifier.verifyAssertion(
            responseJson = fixture.assertionJson(challenge, signCount = 2),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
            publicKeyFor = { fixture.storedKey() },
        )
        val assertion = (result as WebAuthnResult.Success).value
        assertEquals(fixture.credentialIdEncoded, assertion.credentialId)
        assertEquals(2, assertion.signCount)
    }

    @Test
    fun `rejects assertion signed by another key`() {
        val result = verifier.verifyAssertion(
            responseJson = fixture.assertionJson(challenge, signingKeyPair = WebAuthnFixture.newKeyPair()),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
            publicKeyFor = { fixture.storedKey() },
        )
        assertEquals(WebAuthnRejection.SignatureInvalid, (result as WebAuthnResult.Failure).reason)
    }

    @Test
    fun `rejects assertion without a stored key`() {
        val result = verifier.verifyAssertion(
            responseJson = fixture.assertionJson(challenge),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
            publicKeyFor = { null },
        )
        assertEquals(WebAuthnRejection.Malformed, (result as WebAuthnResult.Failure).reason)
    }

    @Test
    fun `rejects assertion for another challenge`() {
        val result = verifier.verifyAssertion(
            responseJson = fixture.assertionJson("b3RoZXItY2hhbGxlbmdl"),
            expectedChallenge = challenge,
            rpId = fixture.rpId,
            allowedOrigins = origins,
            publicKeyFor = { fixture.storedKey() },
        )
        assertEquals(WebAuthnRejection.ChallengeMismatch, (result as WebAuthnResult.Failure).reason)
    }
}
