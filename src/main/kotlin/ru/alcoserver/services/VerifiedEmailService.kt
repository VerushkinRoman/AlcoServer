package ru.alcoserver.services

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import ru.alcoserver.models.VerifiedEmailChallengeResponse
import ru.alcoserver.models.VerifiedEmailFailureCode
import ru.alcoserver.models.VerifiedEmailVerifyRequest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64

internal sealed interface VerifiedEmailOutcome {
    data class Verified(
        val address: VerifiedEmailAddress,
        val customToken: String,
    ) : VerifiedEmailOutcome

    data class Failure(
        val code: VerifiedEmailFailureCode,
        val reason: String? = null,
    ) : VerifiedEmailOutcome
}

/**
 * Выдача challenge и проверка ответа Credential Manager.
 *
 * Клиент получает готовый OpenID4VP-запрос (nonce формирует сервер) и возвращает сырой
 * `credentialJson`. Доверие строится только на [SdJwtVerifier] и [VerifiedEmailPolicy]:
 * значения, разобранные на клиенте, в решении не участвуют.
 */
internal class VerifiedEmailService(
    private val challengeStore: VerifiedEmailChallengeStore,
    private val verifier: SdJwtVerifier,
    private val policy: VerifiedEmailPolicy,
    private val accountStore: VerifiedEmailAccountStore,
    private val expectedAudiences: Set<String> = emptySet(),
    private val enabled: Boolean = true,
    private val clock: () -> Instant = { Instant.now() },
) {
    private val logger = LoggerFactory.getLogger(VerifiedEmailService::class.java)

    /** `null` — способ выключен конфигурацией. */
    fun createChallenge(): VerifiedEmailChallengeResponse? {
        if (!enabled) return null
        val nonce = generateNonce()
        val expiresAt = challengeStore.put(nonce)
        return VerifiedEmailChallengeResponse(
            challengeId = nonce,
            requestJson = buildOpenId4VpRequest(nonce),
            expiresInSeconds = Duration.between(clock(), expiresAt).seconds.coerceAtLeast(0),
        )
    }

    suspend fun verify(request: VerifiedEmailVerifyRequest): VerifiedEmailOutcome {
        if (!enabled) return VerifiedEmailOutcome.Failure(VerifiedEmailFailureCode.Disabled)
        val challengeId = request.challengeId.trim()
        if (challengeId.isEmpty() || request.credentialJson.isBlank()) {
            return VerifiedEmailOutcome.Failure(VerifiedEmailFailureCode.InvalidRequest)
        }
        if (request.credentialJson.length > MAX_CREDENTIAL_JSON_LENGTH) {
            return VerifiedEmailOutcome.Failure(VerifiedEmailFailureCode.CredentialTooLarge)
        }
        // Challenge одноразовый: ответ на него принимается ровно один раз, даже если проверка
        // ниже завершится отказом.
        if (!challengeStore.consume(challengeId)) {
            return VerifiedEmailOutcome.Failure(VerifiedEmailFailureCode.ChallengeUnknown)
        }
        val presentation = extractPresentation(request.credentialJson)
            ?: return VerifiedEmailOutcome.Failure(VerifiedEmailFailureCode.InvalidRequest)

        val verification = verifier.verify(
            presentation = presentation,
            expectedNonce = challengeId,
            expectedAudiences = expectedAudiences,
        )
        val claims = when (verification) {
            is SdJwtVerification.Rejected -> {
                logger.warn("Verified email rejected: {}", verification.reason)
                return VerifiedEmailOutcome.Failure(verification.reason.toFailureCode())
            }

            is SdJwtVerification.Verified -> verification.claims
        }
        val address = when (val decision = policy.evaluate(claims)) {
            is VerifiedEmailPolicyOutcome.Rejected -> {
                logger.warn("Verified email policy rejected: {}", decision.code.value)
                return VerifiedEmailOutcome.Failure(decision.code)
            }

            is VerifiedEmailPolicyOutcome.Accepted -> decision.address
        }
        val customToken = try {
            accountStore.signInToken(address.email)
        } catch (e: Exception) {
            logger.error("Failed to mint sign-in token for verified email", e)
            return VerifiedEmailOutcome.Failure(VerifiedEmailFailureCode.AccountLookupFailed)
        }
        return VerifiedEmailOutcome.Verified(address = address, customToken = customToken)
    }

    /**
     * Достаёт SD-JWT из ответа Credential Manager. Поддерживаются оба формата: новый
     * W3C (`data.vp_token`) и legacy (`vp_token`), пока старые версии GMS не вытеснены.
     */
    private fun extractPresentation(credentialJson: String): String? {
        val root = try {
            Json.parseToJsonElement(credentialJson) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return null
        val data = root["data"] as? JsonObject
        val vpToken = (data?.get(VP_TOKEN) ?: root[VP_TOKEN]) as? JsonObject ?: return null
        return vpToken.values
            .filterIsInstance<JsonArray>()
            .firstNotNullOfOrNull { array ->
                (array.firstOrNull() as? JsonPrimitive)?.contentOrNull
            }
    }

    private fun buildOpenId4VpRequest(nonce: String): String = buildJsonObject {
        putJsonArray(REQUESTS) {
            addJsonObject {
                put(PROTOCOL, PROTOCOL_UNSIGNED)
                putJsonObject("data") {
                    put("response_type", "vp_token")
                    put("response_mode", "dc_api")
                    put("nonce", nonce)
                    putJsonObject("dcql_query") {
                        putJsonArray("credentials") {
                            addJsonObject {
                                put("id", CREDENTIAL_QUERY_ID)
                                put("format", "dc+sd-jwt")
                                putJsonObject("meta") {
                                    putJsonArray("vct_values") { add(JsonPrimitive(CREDENTIAL_TYPE)) }
                                }
                                putJsonArray("claims") {
                                    REQUESTED_CLAIMS.forEach { claim ->
                                        addJsonObject { putJsonArray("path") { add(JsonPrimitive(claim)) } }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }.toString()

    private fun generateNonce(): String {
        val bytes = ByteArray(NONCE_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun SdJwtRejection.toFailureCode(): VerifiedEmailFailureCode = when (this) {
        SdJwtRejection.TooLarge -> VerifiedEmailFailureCode.CredentialTooLarge
        else -> VerifiedEmailFailureCode.CredentialInvalid
    }

    private companion object {
        const val MAX_CREDENTIAL_JSON_LENGTH = 16 * 1024
        const val NONCE_BYTES = 32
        const val REQUESTS = "requests"
        const val PROTOCOL = "protocol"
        const val PROTOCOL_UNSIGNED = "openid4vp-v1-unsigned"
        const val VP_TOKEN = "vp_token"
        const val CREDENTIAL_QUERY_ID = "user_info_query"
        const val CREDENTIAL_TYPE = "UserInfoCredential"

        /** Скрытые поля (`hd`, `email_verified`) нужны политике, остальные — для UI. */
        val REQUESTED_CLAIMS: List<String> = listOf(
            "email",
            "email_verified",
            "hd",
            "name",
            "given_name",
            "family_name",
            "picture",
        )
    }
}
