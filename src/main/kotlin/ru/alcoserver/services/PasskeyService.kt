package ru.alcoserver.services

import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import ru.alcoserver.models.PasskeyAuthenticationOptionsResponse
import ru.alcoserver.models.PasskeyAuthenticationResponse
import ru.alcoserver.models.PasskeyAuthenticationVerifyRequest
import ru.alcoserver.models.PasskeyCredentialItem
import ru.alcoserver.models.PasskeyFailureCode
import ru.alcoserver.models.PasskeyListResponse
import ru.alcoserver.models.PasskeyRegistrationOptionsResponse
import ru.alcoserver.models.PasskeyRegistrationResponse
import ru.alcoserver.models.PasskeyRegistrationVerifyRequest
import ru.alcoserver.models.PasskeyRevokeRequest
import ru.alcoserver.models.PasskeyRevokeResponse
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64

internal sealed interface PasskeyOutcome<out T> {
    data class Success<T>(val value: T) : PasskeyOutcome<T>
    data class Failure(
        val code: PasskeyFailureCode,
        val reason: String? = null,
    ) : PasskeyOutcome<Nothing>
}

/**
 * Passkey-вход: выдача опций WebAuthn и проверка ответов аутентификатора.
 *
 * Сервер — единственная точка доверия. `challenge` создаётся здесь, `credentialId` и открытый
 * ключ помнит только серверная база, а токен входа выдаётся лишь после проверки подписи.
 * Клиент не присылает ни адреса, ни uid: при регистрации владельца даёт Firebase ID-токен,
 * при входе — сам credential, с которым связан аккаунт.
 */
internal class PasskeyService(
    private val challengeStore: PasskeyChallengeStore,
    private val store: PasskeyStore,
    private val verifier: WebAuthnVerifier,
    private val accounts: PasskeyAccountStore,
    private val rpId: String,
    private val rpName: String,
    private val allowedOrigins: Set<String> = emptySet(),
    private val challengeTtlSeconds: Long = 300L,
    private val enabled: Boolean = true,
    private val clock: () -> Instant = { Instant.now() },
) {
    private val logger = LoggerFactory.getLogger(PasskeyService::class.java)

    fun registrationOptions(uid: String): PasskeyOutcome<PasskeyRegistrationOptionsResponse> {
        if (!enabled || rpId.isBlank()) return PasskeyOutcome.Failure(PasskeyFailureCode.Disabled)
        val existing = try {
            store.listByUid(uid)
        } catch (e: Exception) {
            logger.error("Failed to list passkeys", e)
            return PasskeyOutcome.Failure(PasskeyFailureCode.AccountLookupFailed)
        }
        val challenge = challengeStore.issue(PasskeyChallengeStore.Purpose.Registration, uid)
            ?: return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest, "challenge limit")
        val account = accounts.account(uid) ?: PasskeyAccount(uid = uid, email = null, displayName = null)
        return PasskeyOutcome.Success(
            PasskeyRegistrationOptionsResponse(
                challengeId = challenge,
                requestJson = creationOptions(account, challenge, existing),
                expiresInSeconds = challengeTtlSeconds,
                hasExistingPasskey = existing.isNotEmpty(),
            )
        )
    }

    fun verifyRegistration(
        uid: String,
        request: PasskeyRegistrationVerifyRequest,
    ): PasskeyOutcome<PasskeyRegistrationResponse> {
        if (!enabled || rpId.isBlank()) return PasskeyOutcome.Failure(PasskeyFailureCode.Disabled)
        val challengeId = request.challengeId.trim()
        if (challengeId.isEmpty() || request.credentialJson.isBlank()) {
            return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest)
        }
        if (request.credentialJson.length > MAX_CREDENTIAL_JSON_LENGTH) {
            return PasskeyOutcome.Failure(PasskeyFailureCode.CredentialTooLarge)
        }
        val entry = challengeStore.consume(challengeId)
            ?: return PasskeyOutcome.Failure(PasskeyFailureCode.ChallengeUnknown)
        if (entry.purpose != PasskeyChallengeStore.Purpose.Registration || entry.uid != uid) {
            return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest)
        }
        val registration = when (
            val result = verifier.verifyRegistration(
                responseJson = request.credentialJson,
                expectedChallenge = challengeId,
                rpId = rpId,
                allowedOrigins = allowedOrigins,
            )
        ) {
            is WebAuthnResult.Failure -> {
                logger.warn("Passkey registration rejected: {}", result.reason)
                return PasskeyOutcome.Failure(
                    PasskeyFailureCode.CredentialInvalid,
                    result.reason.name,
                )
            }

            is WebAuthnResult.Success -> result.value
        }
        val stored = StoredPasskey(
            credentialId = registration.credentialId,
            uid = uid,
            algorithm = registration.algorithm,
            publicKeyEncoded = registration.publicKeyEncoded,
            signCount = registration.signCount,
            transports = registration.transports,
            createdAt = clock(),
            deviceName = request.deviceName?.trim()?.takeIf { it.isNotEmpty() },
        )
        return try {
            store.save(stored)
            PasskeyOutcome.Success(PasskeyRegistrationResponse(passkeyId = stored.credentialId))
        } catch (e: Exception) {
            logger.error("Failed to persist a passkey", e)
            PasskeyOutcome.Failure(PasskeyFailureCode.AccountLookupFailed)
        }
    }

    fun authenticationOptions(): PasskeyOutcome<PasskeyAuthenticationOptionsResponse> {
        if (!enabled || rpId.isBlank()) return PasskeyOutcome.Failure(PasskeyFailureCode.Disabled)
        val challenge = challengeStore.issue(PasskeyChallengeStore.Purpose.Authentication)
            ?: return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest, "challenge limit")
        return PasskeyOutcome.Success(
            PasskeyAuthenticationOptionsResponse(
                challengeId = challenge,
                requestJson = requestOptions(challenge),
                expiresInSeconds = challengeTtlSeconds,
            )
        )
    }

    fun verifyAuthentication(
        request: PasskeyAuthenticationVerifyRequest,
    ): PasskeyOutcome<PasskeyAuthenticationResponse> {
        if (!enabled || rpId.isBlank()) return PasskeyOutcome.Failure(PasskeyFailureCode.Disabled)
        val challengeId = request.challengeId.trim()
        if (challengeId.isEmpty() || request.credentialJson.isBlank()) {
            return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest)
        }
        if (request.credentialJson.length > MAX_CREDENTIAL_JSON_LENGTH) {
            return PasskeyOutcome.Failure(PasskeyFailureCode.CredentialTooLarge)
        }
        val entry = challengeStore.consume(challengeId)
            ?: return PasskeyOutcome.Failure(PasskeyFailureCode.ChallengeUnknown)
        if (entry.purpose != PasskeyChallengeStore.Purpose.Authentication) {
            return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest)
        }

        return try {
            var unknownCredential = false
        val assertion = when (
            val result = verifier.verifyAssertion(
                responseJson = request.credentialJson,
                expectedChallenge = challengeId,
                rpId = rpId,
                allowedOrigins = allowedOrigins,
                publicKeyFor = { credentialId ->
                    val passkey = store.find(credentialId)
                    if (passkey == null) unknownCredential = true
                    passkey?.let { StoredPublicKey(it.algorithm, it.publicKeyEncoded) }
                },
            )
        ) {
            is WebAuthnResult.Failure -> {
                logger.warn("Passkey assertion rejected: {}", result.reason)
                return PasskeyOutcome.Failure(
                    when {
                        unknownCredential -> PasskeyFailureCode.CredentialUnknown
                        result.reason == WebAuthnRejection.SignatureInvalid ->
                            PasskeyFailureCode.SignatureInvalid

                        else -> PasskeyFailureCode.CredentialInvalid
                    },
                    result.reason.name,
                )
            }

            is WebAuthnResult.Success -> result.value
        }

        val passkey = store.find(assertion.credentialId)
            ?: return PasskeyOutcome.Failure(PasskeyFailureCode.CredentialUnknown)
        // Счётчик защищает от клонированного аутентификатора; нули означают, что аутентификатор
        // его не ведёт, и сравнивать нечего.
        if (
            passkey.signCount > 0 &&
            assertion.signCount > 0 &&
            assertion.signCount <= passkey.signCount
        ) {
            logger.warn("Passkey counter regressed for {}", passkey.credentialId)
            return PasskeyOutcome.Failure(PasskeyFailureCode.CounterRegressed)
        }
        store.recordAuthentication(
            credentialId = passkey.credentialId,
            signCount = maxOf(assertion.signCount, passkey.signCount),
            at = clock(),
        )
        val token = try {
            accounts.signInToken(passkey.uid)
        } catch (e: Exception) {
            logger.error("Failed to mint a sign-in token for a passkey", e)
            return PasskeyOutcome.Failure(PasskeyFailureCode.AccountLookupFailed)
        }
        PasskeyOutcome.Success(
            PasskeyAuthenticationResponse(
                customToken = token,
                passkeyId = passkey.credentialId,
            )
        )
        } catch (e: Exception) {
            logger.error("Failed to read a passkey", e)
            PasskeyOutcome.Failure(PasskeyFailureCode.AccountLookupFailed)
        }
    }

    /** Ключи аккаунта для управления ими в настройках: новые сверху. */
    fun list(uid: String): PasskeyOutcome<PasskeyListResponse> {
        if (!enabled || rpId.isBlank()) return PasskeyOutcome.Failure(PasskeyFailureCode.Disabled)
        return try {
            val passkeys = store.listByUid(uid)
                .sortedByDescending { it.createdAt }
                .map { passkey ->
                    PasskeyCredentialItem(
                        credentialId = passkey.credentialId,
                        deviceName = passkey.deviceName,
                        createdAtEpochMillis = passkey.createdAt.toEpochMilli(),
                        lastUsedAtEpochMillis = passkey.lastUsedAt?.toEpochMilli(),
                    )
                }
            PasskeyOutcome.Success(PasskeyListResponse(passkeys = passkeys))
        } catch (e: Exception) {
            logger.error("Failed to list passkeys", e)
            PasskeyOutcome.Failure(PasskeyFailureCode.AccountLookupFailed)
        }
    }

    /**
     * Отвязывает ключ, принадлежащий [uid].
     *
     * Серверная запись удаляется целиком: после этого ключом нельзя войти, и предложение
     * создать passkey снова станет актуальным. Удаление в самом аутентификаторе (Google
     * Password Manager) выполняется пользователем на устройстве — сервер на него не влияет.
     */
    fun revoke(uid: String, request: PasskeyRevokeRequest): PasskeyOutcome<PasskeyRevokeResponse> {
        if (!enabled || rpId.isBlank()) return PasskeyOutcome.Failure(PasskeyFailureCode.Disabled)
        val credentialId = request.credentialId.trim()
        if (credentialId.isEmpty()) return PasskeyOutcome.Failure(PasskeyFailureCode.InvalidRequest)
        return try {
            if (!store.delete(credentialId, uid)) {
                return PasskeyOutcome.Failure(PasskeyFailureCode.CredentialUnknown)
            }
            logger.info("Passkey revoked")
            PasskeyOutcome.Success(PasskeyRevokeResponse(revoked = true))
        } catch (e: Exception) {
            logger.error("Failed to revoke a passkey", e)
            PasskeyOutcome.Failure(PasskeyFailureCode.AccountLookupFailed)
        }
    }

    private fun creationOptions(
        account: PasskeyAccount,
        challenge: String,
        existing: List<StoredPasskey>,
    ): String = buildJsonObject {
        putJsonObject("rp") {
            put("id", rpId)
            put("name", rpName)
        }
        putJsonObject("user") {
            put("id", userHandle(account.uid))
            put("name", account.email ?: account.uid)
            put("displayName", account.displayName ?: account.email ?: account.uid)
        }
        put("challenge", challenge)
        putJsonArray("pubKeyCredParams") {
            addJsonObject {
                put("type", CREDENTIAL_TYPE_PUBLIC_KEY)
                put("alg", COSE_ALG_ES256)
            }
            addJsonObject {
                put("type", CREDENTIAL_TYPE_PUBLIC_KEY)
                put("alg", COSE_ALG_RS256)
            }
        }
        put("timeout", challengeTtlSeconds * MILLIS_PER_SECOND)
        put("attestation", ATTESTATION_NONE)
        putJsonObject("authenticatorSelection") {
            put("residentKey", RESIDENT_KEY_PREFERRED)
            put("requireResidentKey", false)
            put("userVerification", USER_VERIFICATION_PREFERRED)
        }
        if (existing.isNotEmpty()) {
            putJsonArray("excludeCredentials") {
                existing.forEach { passkey ->
                    addJsonObject {
                        put("type", CREDENTIAL_TYPE_PUBLIC_KEY)
                        put("id", passkey.credentialId)
                        if (passkey.transports.isNotEmpty()) {
                            putJsonArray("transports") {
                                passkey.transports.forEach { transport -> add(transport) }
                            }
                        }
                    }
                }
            }
        }
    }.toString()

    private fun requestOptions(challenge: String): String = buildJsonObject {
        put("challenge", challenge)
        put("rpId", rpId)
        put("timeout", challengeTtlSeconds * MILLIS_PER_SECOND)
        put("userVerification", USER_VERIFICATION_PREFERRED)
        // Пустой список означает discoverable credentials: система сама покажет подходящие
        // ключи, а аккаунт сервер определит по credentialId.
        putJsonArray("allowCredentials") {}
    }.toString()

    /** Непрозрачный стабильный идентификатор сущности WebAuthn `user`. */
    private fun userHandle(uid: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(
        MessageDigest.getInstance("SHA-256").digest(uid.toByteArray(Charsets.UTF_8))
    )

    private companion object {
        const val MAX_CREDENTIAL_JSON_LENGTH = 16 * 1024
        const val MILLIS_PER_SECOND = 1000L
        const val CREDENTIAL_TYPE_PUBLIC_KEY = "public-key"
        const val ATTESTATION_NONE = "none"
        const val RESIDENT_KEY_PREFERRED = "preferred"
        const val USER_VERIFICATION_PREFERRED = "preferred"
        const val COSE_ALG_ES256 = -7
        const val COSE_ALG_RS256 = -257
    }
}
