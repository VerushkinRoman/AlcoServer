package ru.alcoserver.services

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import ru.alcoserver.models.VerifiedEmailFailureCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VerifiedEmailPolicyTest {
    private val policy = VerifiedEmailPolicy(requireFreshEmail = true)

    @Test
    fun `accepts verified gmail address as fresh`() {
        val outcome = policy.evaluate(claims())
        val accepted = outcome as VerifiedEmailPolicyOutcome.Accepted
        assertEquals("jane.doe@gmail.com", accepted.address.email)
        assertEquals("Jane Doe", accepted.address.displayName)
        assertTrue(accepted.address.emailFresh)
    }

    @Test
    fun `rejects address without verified flag`() {
        assertEquals(
            VerifiedEmailFailureCode.EmailNotVerified,
            rejection(claims(verified = false)),
        )
    }

    @Test
    fun `rejects workspace account`() {
        assertEquals(
            VerifiedEmailFailureCode.WorkspaceAccount,
            rejection(claims(hostedDomain = "example.com")),
        )
    }

    @Test
    fun `rejects external address without freshness`() {
        assertEquals(
            VerifiedEmailFailureCode.EmailNotFresh,
            rejection(claims(email = "jane.doe@example.com")),
        )
    }

    @Test
    fun `default policy accepts any verified address`() {
        val accepted = VerifiedEmailPolicy().evaluate(claims(email = "jane.doe@example.com"))
            as VerifiedEmailPolicyOutcome.Accepted
        assertEquals("jane.doe@example.com", accepted.address.email)
        assertEquals(false, accepted.address.emailFresh)
    }

    @Test
    fun `accepts external address when freshness is not required`() {
        val lenient = VerifiedEmailPolicy(requireFreshEmail = false)
        val accepted = lenient.evaluate(claims(email = "jane.doe@example.com"))
            as VerifiedEmailPolicyOutcome.Accepted
        assertEquals(false, accepted.address.emailFresh)
    }

    @Test
    fun `rejects missing or malformed address`() {
        assertEquals(
            VerifiedEmailFailureCode.EmailMissing,
            rejection(claims(email = "")),
        )
        assertEquals(
            VerifiedEmailFailureCode.EmailMissing,
            rejection(claims(email = "jane.doe-at-gmail.com")),
        )
    }

    private fun rejection(claims: Map<String, JsonElement>): VerifiedEmailFailureCode =
        (policy.evaluate(claims) as VerifiedEmailPolicyOutcome.Rejected).code

    private fun claims(
        email: String = "jane.doe@gmail.com",
        verified: Boolean = true,
        hostedDomain: String = "",
        name: String = "Jane Doe",
    ): Map<String, JsonElement> = mapOf(
        "email" to JsonPrimitive(email),
        "email_verified" to JsonPrimitive(verified),
        "hd" to JsonPrimitive(hostedDomain),
        "name" to JsonPrimitive(name),
    )
}
