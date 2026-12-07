package ru.alcoserver.services

import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class SdJwtVerifierTest {
    private val fixture = SdJwtFixture()

    private fun verifier(resolver: IssuerKeyResolver = fixture.resolver()) = SdJwtVerifier(
        keyResolver = resolver,
        trustedIssuers = setOf(SdJwtFixture.ISSUER),
        expectedCredentialType = SdJwtFixture.CREDENTIAL_TYPE,
        clock = { fixture.now },
        allowedClockSkew = 0.seconds,
        keyBindingMaxAge = 5.minutes,
    )

    private fun rejection(presentation: String, nonce: String = SdJwtFixture.NONCE): SdJwtRejection =
        runBlocking {
            val result = verifier().verify(
                presentation = presentation,
                expectedNonce = nonce,
                expectedAudiences = setOf(SdJwtFixture.AUDIENCE),
            )
            val rejected = assertIs<SdJwtVerification.Rejected>(result)
            rejected.reason
        }

    @Test
    fun `accepts authentic presentation and merges disclosures`() = runBlocking {
        val result = verifier().verify(
            presentation = fixture.presentation(),
            expectedNonce = SdJwtFixture.NONCE,
            expectedAudiences = setOf(SdJwtFixture.AUDIENCE),
        )

        val verified = assertIs<SdJwtVerification.Verified>(result)
        assertEquals(
            SdJwtFixture.EMAIL,
            verified.claims.getValue("email").jsonPrimitive.content,
        )
        assertTrue(verified.claims.verifiedFlag())
        assertEquals("Jane Doe", verified.claims.getValue("name").jsonPrimitive.content)
        // Служебные поля SD-JWT не попадают в claims для политики.
        assertTrue("_sd" !in verified.claims)
        assertTrue("_sd_alg" !in verified.claims)
    }

    @Test
    fun `rejects presentation addressed to another nonce`() {
        assertEquals(
            SdJwtRejection.NonceMismatch,
            rejection(fixture.presentation(), nonce = "another-nonce"),
        )
    }

    @Test
    fun `rejects presentation for another audience`() {
        val result = rejection(fixture.presentation(audience = "android:apk-key-hash:other"))
        assertEquals(SdJwtRejection.AudienceMismatch, result)
    }

    @Test
    fun `rejects tampered disclosure`() {
        assertEquals(
            SdJwtRejection.DisclosureMismatch,
            rejection(fixture.presentation(tamperDisclosures = true)),
        )
    }

    @Test
    fun `rejects expired credential`() {
        val expired = fixture.presentation(expiresAt = fixture.now.minusSeconds(10))
        assertEquals(SdJwtRejection.Expired, rejection(expired))
    }

    @Test
    fun `rejects credential from untrusted issuer`() {
        assertEquals(
            SdJwtRejection.IssuerMismatch,
            rejection(fixture.presentation(issuer = "https://evil.example")),
        )
    }

    @Test
    fun `rejects credential of another type`() {
        assertEquals(
            SdJwtRejection.CredentialTypeMismatch,
            rejection(fixture.presentation(credentialType = "VerifiedEmailCredential")),
        )
    }

    @Test
    fun `rejects unknown issuer key`() {
        val presentation = fixture.presentation()
        val result = runBlocking {
            verifier(resolver = fixture.resolver(known = false)).verify(
                presentation = presentation,
                expectedNonce = SdJwtFixture.NONCE,
                expectedAudiences = setOf(SdJwtFixture.AUDIENCE),
            )
        }
        val rejected = assertIs<SdJwtVerification.Rejected>(result)
        assertEquals(SdJwtRejection.UnknownIssuerKey, rejected.reason)
    }

    @Test
    fun `rejects key binding signed by another device`() {
        val otherKey = ECKeyGenerator(Curve.P_256).keyID("other-holder").generate()
        assertEquals(
            SdJwtRejection.KeyBindingSignatureInvalid,
            rejection(fixture.presentation(keyBindingKey = otherKey)),
        )
    }

    @Test
    fun `rejects presentation without key binding`() {
        assertEquals(
            SdJwtRejection.MissingKeyBinding,
            rejection(fixture.presentation(includeKeyBinding = false)),
        )
    }

    @Test
    fun `rejects stale key binding`() {
        val presentation = fixture.presentation(
            keyBindingIssuedAt = fixture.now.minusSeconds(10 * 60),
        )
        assertEquals(SdJwtRejection.Expired, rejection(presentation))
    }

    @Test
    fun `rejects oversized presentation`() {
        val padding = "~" + JsonPrimitive("a".repeat(20_000)).toString()
        assertEquals(SdJwtRejection.TooLarge, rejection(fixture.presentation() + padding))
    }
}
