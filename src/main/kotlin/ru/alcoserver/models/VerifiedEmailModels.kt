package ru.alcoserver.models

import kotlinx.serialization.Serializable

/**
 * Клиент просит у сервера OpenID4VP-запрос для Digital Credentials API.
 *
 * `platform` нужен только для логов: политика выдачи от платформы не зависит.
 */
@Serializable
data class VerifiedEmailChallengeRequest(
    val platform: String? = null,
)

/**
 * Готовый `requestJson` кладётся в `GetDigitalCredentialOption` без изменений;
 * `challengeId` клиент возвращает вместе с ответом Credential Manager.
 */
@Serializable
data class VerifiedEmailChallengeResponse(
    val challengeId: String,
    val requestJson: String,
    val expiresInSeconds: Long,
)

/**
 * Клиент отправляет сырой `DigitalCredential.credentialJson` и идентификатор challenge.
 *
 * Никакие claims, разобранные на клиенте, сервер не принимает: доверие строится только
 * на криптографической проверке этого ответа.
 */
@Serializable
data class VerifiedEmailVerifyRequest(
    val challengeId: String,
    val credentialJson: String,
)

/**
 * @property emailFresh есть ли у провайдера свежий признак владения адресом: для
 * `@gmail.com` Google подтверждает адрес постоянно, для остальных — только при создании аккаунта.
 * @property customToken Firebase custom token; выдаётся только после успешной проверки.
 */
@Serializable
data class VerifiedEmailVerifyResponse(
    val email: String,
    val displayName: String? = null,
    val emailFresh: Boolean,
    val customToken: String,
)

/** Машиночитаемая причина отказа: клиент показывает по ней текст и предлагает fallback. */
enum class VerifiedEmailFailureCode(val value: String) {
    InvalidRequest("invalid_request"),
    ChallengeUnknown("challenge_unknown"),
    ChallengeExpired("challenge_expired"),
    CredentialInvalid("credential_invalid"),
    CredentialTooLarge("credential_too_large"),
    EmailMissing("email_missing"),
    EmailNotVerified("email_not_verified"),
    WorkspaceAccount("workspace_account"),
    EmailNotFresh("email_not_fresh"),
    AccountLookupFailed("account_lookup_failed"),
    Disabled("disabled"),
    ;

    companion object {
        fun from(value: String): VerifiedEmailFailureCode? = entries.find { it.value == value }
    }
}

@Serializable
data class VerifiedEmailErrorResponse(
    val status: String = "invalid",
    val error: String,
    val code: String,
)
