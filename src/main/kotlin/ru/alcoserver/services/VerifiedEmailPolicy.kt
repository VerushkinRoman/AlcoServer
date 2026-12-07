package ru.alcoserver.services

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import ru.alcoserver.models.VerifiedEmailFailureCode

/** Проверенный адрес, который можно использовать для входа. */
internal data class VerifiedEmailAddress(
    val email: String,
    val displayName: String?,
    val emailFresh: Boolean,
)

internal sealed interface VerifiedEmailPolicyOutcome {
    data class Accepted(val address: VerifiedEmailAddress) : VerifiedEmailPolicyOutcome
    data class Rejected(val code: VerifiedEmailFailureCode) : VerifiedEmailPolicyOutcome
}

/**
 * Политика доверия к claims уже проверенного документа.
 *
 * Подпись доказывает, что документ выдал Google, но не даёт ответа на вопросы «подтверждён ли
 * адрес» и «это Workspace-аккаунт?». Здесь эти ответы и даются: Workspace-аккаунтам credential
 * не выдаётся.
 *
 * Домен адреса на решение не влияет: подходит ЛЮБАЯ подтверждённая почта (`email_verified`),
 * а не только `@gmail.com`. `requireFreshEmail` оставлен как аварийный рубильник — при `true`
 * внешние адреса без freshness-claim отклоняются, но по умолчанию он выключен.
 */
internal class VerifiedEmailPolicy(
    private val requireFreshEmail: Boolean = false,
) {
    fun evaluate(claims: Map<String, JsonElement>): VerifiedEmailPolicyOutcome {
        val email = claims[EMAIL]?.stringValue()?.trim()?.lowercase().orEmpty()
        if (email.isEmpty() || !isEmailShape(email)) {
            return VerifiedEmailPolicyOutcome.Rejected(VerifiedEmailFailureCode.EmailMissing)
        }
        if (claims[EMAIL_VERIFIED]?.booleanValue() != true) {
            return VerifiedEmailPolicyOutcome.Rejected(VerifiedEmailFailureCode.EmailNotVerified)
        }
        // Непустой `hd` означает Google Workspace: такие credential Google не выдаёт, и
        // доверять адресу из них нельзя.
        val hostedDomain = claims[HOSTED_DOMAIN]?.stringValue()?.trim().orEmpty()
        if (hostedDomain.isNotEmpty()) {
            return VerifiedEmailPolicyOutcome.Rejected(VerifiedEmailFailureCode.WorkspaceAccount)
        }
        val fresh = isFreshDomain(email)
        if (!fresh && requireFreshEmail) {
            return VerifiedEmailPolicyOutcome.Rejected(VerifiedEmailFailureCode.EmailNotFresh)
        }
        return VerifiedEmailPolicyOutcome.Accepted(
            VerifiedEmailAddress(
                email = email,
                displayName = claims[NAME]?.stringValue()?.trim()?.takeIf(String::isNotEmpty),
                emailFresh = fresh,
            )
        )
    }

    /** Google подтверждает `@gmail.com` постоянно; для остальных свежести нет. */
    private fun isFreshDomain(email: String): Boolean =
        email.substringAfterLast('@', missingDelimiterValue = "") in FRESH_DOMAINS

    private fun isEmailShape(email: String): Boolean =
        email.length <= MAX_EMAIL_LENGTH &&
            email.count { it == '@' } == 1 &&
            email.none(Char::isWhitespace) &&
            !email.startsWith('@') &&
            !email.endsWith('@')

    private fun JsonElement.stringValue(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun JsonElement.booleanValue(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

    private companion object {
        const val EMAIL = "email"
        const val EMAIL_VERIFIED = "email_verified"
        const val HOSTED_DOMAIN = "hd"
        const val NAME = "name"
        const val MAX_EMAIL_LENGTH = 254
        val FRESH_DOMAINS: Set<String> = setOf("gmail.com")
    }
}
