package ru.alcoserver.models

import kotlinx.serialization.Serializable

/**
 * Клиент просит опции создания passkey.
 *
 * Тело пустое: владельца аккаунта определяет Firebase ID-токен в заголовке `Authorization`,
 * а не значения, присланные клиентом.
 */
@Serializable
data class PasskeyRegistrationOptionsRequest(
    val platform: String? = null,
)

/**
 * Готовый `PublicKeyCredentialCreationOptions` кладётся в
 * `CreatePublicKeyCredentialRequest` без изменений.
 *
 * @property hasExistingPasskey у аккаунта уже есть хотя бы один ключ: клиент тогда не предлагает
 * создание повторно.
 */
@Serializable
data class PasskeyRegistrationOptionsResponse(
    val challengeId: String,
    val requestJson: String,
    val expiresInSeconds: Long,
    val hasExistingPasskey: Boolean = false,
)

/** Сырой `registrationResponseJson` от Credential Manager и идентификатор challenge. */
@Serializable
data class PasskeyRegistrationVerifyRequest(
    val challengeId: String,
    val credentialJson: String,
    val deviceName: String? = null,
)

@Serializable
data class PasskeyRegistrationResponse(
    val passkeyId: String,
)

/**
 * Один passkey аккаунта в списке управления ключами.
 *
 * Публичная часть ключа наружу не выходит: для отображения списка хватает идентификатора и дат.
 */
@Serializable
data class PasskeyCredentialItem(
    val credentialId: String,
    val deviceName: String? = null,
    val createdAtEpochMillis: Long = 0L,
    val lastUsedAtEpochMillis: Long? = null,
)

/** Ключи аккаунта из Firebase ID-токена; новые сверху. */
@Serializable
data class PasskeyListResponse(
    val passkeys: List<PasskeyCredentialItem> = emptyList(),
)

/** Отвязка ключа: удаляется только ключ, принадлежащий аккаунту из ID-токена. */
@Serializable
data class PasskeyRevokeRequest(
    val credentialId: String,
)

@Serializable
data class PasskeyRevokeResponse(
    val revoked: Boolean = true,
)

@Serializable
data class PasskeyAuthenticationOptionsRequest(
    val platform: String? = null,
)

/**
 * `PublicKeyCredentialRequestOptions` для входа. `allowCredentials` пуст: ключ выбирается из
 * discoverable credentials, а аккаунт сервер определяет по `credentialId` из ответа.
 */
@Serializable
data class PasskeyAuthenticationOptionsResponse(
    val challengeId: String,
    val requestJson: String,
    val expiresInSeconds: Long,
)

/** Сырой `publicKeyCredentialJson` аутентификации и идентификатор challenge. */
@Serializable
data class PasskeyAuthenticationVerifyRequest(
    val challengeId: String,
    val credentialJson: String,
)

/** @property customToken Firebase custom token; выдаётся только после проверки подписи. */
@Serializable
data class PasskeyAuthenticationResponse(
    val customToken: String,
    val passkeyId: String,
)

/** Машиночитаемая причина отказа; клиент по ней показывает текст. */
enum class PasskeyFailureCode(val value: String) {
    InvalidRequest("invalid_request"),
    Unauthorized("unauthorized"),
    ChallengeUnknown("challenge_unknown"),
    ChallengeExpired("challenge_expired"),
    CredentialInvalid("credential_invalid"),
    CredentialUnknown("credential_unknown"),
    CredentialTooLarge("credential_too_large"),
    SignatureInvalid("signature_invalid"),
    CounterRegressed("counter_regressed"),
    AccountLookupFailed("account_lookup_failed"),
    Disabled("disabled"),
    ;

    companion object {
        fun from(value: String): PasskeyFailureCode? = entries.find { it.value == value }
    }
}

@Serializable
data class PasskeyErrorResponse(
    val status: String = "invalid",
    val error: String,
    val code: String,
)
