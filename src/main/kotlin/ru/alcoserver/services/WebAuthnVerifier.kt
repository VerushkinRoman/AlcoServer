package ru.alcoserver.services

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.RSAPublicKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal enum class WebAuthnRejection {
    Malformed,
    TypeMismatch,
    ChallengeMismatch,
    OriginMismatch,
    RpIdMismatch,
    UserNotPresent,
    CredentialMissing,
    UnsupportedAlgorithm,
    SignatureInvalid,
}

/** Разобранный ответ регистрации: открытый ключ уже в X.509 и готов к хранению. */
internal data class VerifiedRegistration(
    val credentialId: String,
    val algorithm: Int,
    val publicKeyEncoded: ByteArray,
    val signCount: Long,
    val transports: List<String>,
)

internal data class VerifiedAssertion(
    val credentialId: String,
    val signCount: Long,
)

/** Сохранённый ключ, которым проверяется подпись аутентификации. */
internal data class StoredPublicKey(
    val algorithm: Int,
    val publicKeyEncoded: ByteArray,
)

internal sealed interface WebAuthnResult<out T> {
    data class Success<T>(val value: T) : WebAuthnResult<T>
    data class Failure(val reason: WebAuthnRejection) : WebAuthnResult<Nothing>
}

/**
 * Проверка ответов WebAuthn (passkey) от Android Credential Manager.
 *
 * Клиент присылает **сырой** JSON ответа аутентификатора; всё, что в нём написано, до проверки
 * считается недоверенным. Подлинность доказывают: challenge, выданный сервером; `rpIdHash`,
 * привязанный к домену; подпись ключом, который сервер запомнил при регистрации. Ни один claim
 * из JSON не влияет на решение.
 *
 * Аттестация не проверяется намеренно: платформенные passkey Google выдают `fmt = "none"`, и
 * привязки к железу у них нет — доверие даёт сам факт владения приватным ключом.
 */
internal class WebAuthnVerifier {

    fun verifyRegistration(
        responseJson: String,
        expectedChallenge: String,
        rpId: String,
        allowedOrigins: Set<String>,
    ): WebAuthnResult<VerifiedRegistration> {
        val root = parseObject(responseJson)
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        if (root.string(FIELD_TYPE) != CREDENTIAL_TYPE_PUBLIC_KEY) {
            return WebAuthnResult.Failure(WebAuthnRejection.TypeMismatch)
        }
        val rawId = root.string(FIELD_RAW_ID)
            ?.takeIf { it.isNotBlank() }
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val response = root[FIELD_RESPONSE] as? JsonObject
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val clientDataBytes = response.string(FIELD_CLIENT_DATA_JSON).decodeBase64Url()
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val clientData = parseObject(String(clientDataBytes, StandardCharsets.UTF_8))
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        if (clientData.string(FIELD_CLIENT_TYPE) != CLIENT_TYPE_CREATE) {
            return WebAuthnResult.Failure(WebAuthnRejection.TypeMismatch)
        }
        clientData.string(FIELD_CHALLENGE).challengeMatches(expectedChallenge)?.let { matched ->
            if (!matched) return WebAuthnResult.Failure(WebAuthnRejection.ChallengeMismatch)
        } ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        if (!clientData.string(FIELD_ORIGIN).originAllowed(allowedOrigins)) {
            return WebAuthnResult.Failure(WebAuthnRejection.OriginMismatch)
        }

        val attestationBytes = response.string(FIELD_ATTESTATION_OBJECT).decodeBase64Url()
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val attestation = runCatching { CborDecoder(attestationBytes).decode() }.getOrNull()
            as? CborValue.MapValue
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val authData = (attestation.textEntry(AUTH_DATA) as? CborValue.Bytes)?.value
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)

        val parsed = parseAuthenticatorData(authData, rpId, requireCredential = true)
        if (parsed is AuthenticatorDataResult.Rejected) {
            return WebAuthnResult.Failure(parsed.reason)
        }
        val data = (parsed as AuthenticatorDataResult.Parsed).data
        val credentialIdBytes = data.credentialIdBytes
            ?: return WebAuthnResult.Failure(WebAuthnRejection.CredentialMissing)
        val coseKey = data.credentialPublicKey
            ?: return WebAuthnResult.Failure(WebAuthnRejection.CredentialMissing)
        if (rawId.decodeBase64Url()?.contentEquals(credentialIdBytes) != true) {
            return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        }
        val key = cosePublicKey(coseKey)
            ?: return WebAuthnResult.Failure(WebAuthnRejection.UnsupportedAlgorithm)
        return WebAuthnResult.Success(
            VerifiedRegistration(
                credentialId = rawId,
                algorithm = key.algorithm,
                publicKeyEncoded = key.publicKey.encoded,
                signCount = data.signCount,
                transports = response.transports(),
            )
        )
    }

    fun verifyAssertion(
        responseJson: String,
        expectedChallenge: String,
        rpId: String,
        allowedOrigins: Set<String>,
        publicKeyFor: (credentialId: String) -> StoredPublicKey?,
    ): WebAuthnResult<VerifiedAssertion> {
        val root = parseObject(responseJson)
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        if (root.string(FIELD_TYPE) != CREDENTIAL_TYPE_PUBLIC_KEY) {
            return WebAuthnResult.Failure(WebAuthnRejection.TypeMismatch)
        }
        val credentialId = root.string(FIELD_RAW_ID)?.takeIf { it.isNotBlank() }
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val response = root[FIELD_RESPONSE] as? JsonObject
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val clientDataBytes = response.string(FIELD_CLIENT_DATA_JSON).decodeBase64Url()
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val clientData = parseObject(String(clientDataBytes, StandardCharsets.UTF_8))
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        if (clientData.string(FIELD_CLIENT_TYPE) != CLIENT_TYPE_GET) {
            return WebAuthnResult.Failure(WebAuthnRejection.TypeMismatch)
        }
        val matched = clientData.string(FIELD_CHALLENGE).challengeMatches(expectedChallenge)
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        if (!matched) return WebAuthnResult.Failure(WebAuthnRejection.ChallengeMismatch)
        if (!clientData.string(FIELD_ORIGIN).originAllowed(allowedOrigins)) {
            return WebAuthnResult.Failure(WebAuthnRejection.OriginMismatch)
        }

        val authData = response.string(FIELD_AUTHENTICATOR_DATA).decodeBase64Url()
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val signatureBytes = response.string(FIELD_SIGNATURE).decodeBase64Url()
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val parsed = parseAuthenticatorData(authData, rpId, requireCredential = false)
        if (parsed is AuthenticatorDataResult.Rejected) {
            return WebAuthnResult.Failure(parsed.reason)
        }
        val data = (parsed as AuthenticatorDataResult.Parsed).data

        val storedKey = publicKeyFor(credentialId)
            ?: return WebAuthnResult.Failure(WebAuthnRejection.Malformed)
        val publicKey = storedKey.toPublicKey()
            ?: return WebAuthnResult.Failure(WebAuthnRejection.UnsupportedAlgorithm)
        val signatureAlgorithm = javaSignatureAlgorithm(storedKey.algorithm)
            ?: return WebAuthnResult.Failure(WebAuthnRejection.UnsupportedAlgorithm)
        val signedBytes = authData + sha256(clientDataBytes)
        val valid = runCatching {
            Signature.getInstance(signatureAlgorithm).run {
                initVerify(publicKey)
                update(signedBytes)
                verify(signatureBytes)
            }
        }.getOrDefault(false)
        if (!valid) return WebAuthnResult.Failure(WebAuthnRejection.SignatureInvalid)
        return WebAuthnResult.Success(
            VerifiedAssertion(credentialId = credentialId, signCount = data.signCount)
        )
    }

    private fun parseAuthenticatorData(
        authData: ByteArray,
        rpId: String,
        requireCredential: Boolean,
    ): AuthenticatorDataResult {
        if (authData.size < MIN_AUTH_DATA_LENGTH) {
            return AuthenticatorDataResult.Rejected(WebAuthnRejection.Malformed)
        }
        val rpIdHash = authData.copyOfRange(0, RP_ID_HASH_LENGTH)
        if (!MessageDigest.isEqual(rpIdHash, sha256(rpId.toByteArray(StandardCharsets.UTF_8)))) {
            return AuthenticatorDataResult.Rejected(WebAuthnRejection.RpIdMismatch)
        }
        val flags = authData[RP_ID_HASH_LENGTH].toInt() and 0xFF
        if (flags and FLAG_USER_PRESENT == 0) {
            return AuthenticatorDataResult.Rejected(WebAuthnRejection.UserNotPresent)
        }
        val signCount = readUnsignedBigEndian(authData, SIGN_COUNT_OFFSET, 4)
        if (!requireCredential) {
            return AuthenticatorDataResult.Parsed(AuthenticatorData(signCount = signCount))
        }
        if (flags and FLAG_ATTESTED_CREDENTIAL_DATA == 0) {
            return AuthenticatorDataResult.Rejected(WebAuthnRejection.CredentialMissing)
        }
        var cursor = SIGN_COUNT_OFFSET + 4 + AAGUID_LENGTH
        if (cursor + 2 > authData.size) {
            return AuthenticatorDataResult.Rejected(WebAuthnRejection.Malformed)
        }
        val credentialIdLength = readUnsignedBigEndian(authData, cursor, 2).toInt()
        cursor += 2
        if (credentialIdLength <= 0 || cursor + credentialIdLength > authData.size) {
            return AuthenticatorDataResult.Rejected(WebAuthnRejection.Malformed)
        }
        val credentialId = authData.copyOfRange(cursor, cursor + credentialIdLength)
        cursor += credentialIdLength
        val coseKey = runCatching {
            CborDecoder(authData.copyOfRange(cursor, authData.size)).decode()
        }.getOrNull() as? CborValue.MapValue
            ?: return AuthenticatorDataResult.Rejected(WebAuthnRejection.Malformed)
        return AuthenticatorDataResult.Parsed(
            AuthenticatorData(
                signCount = signCount,
                credentialIdBytes = credentialId,
                credentialPublicKey = coseKey,
            )
        )
    }

    /** Собирает открытый ключ и Java-алгоритм подписи из COSE_Key. */
    private fun cosePublicKey(coseKey: CborValue.MapValue): CosePublicKey? {
        val keyType = coseKey.intEntry(COSE_KTY)?.asLong() ?: return null
        val algorithm = coseKey.intEntry(COSE_ALG)?.asLong()?.toInt() ?: return null
        return when (algorithm) {
            COSE_ALG_ES256 -> ecPublicKey(coseKey, keyType, COSE_CRV_P256)?.let {
                CosePublicKey(algorithm, it)
            }

            COSE_ALG_ES384 -> ecPublicKey(coseKey, keyType, COSE_CRV_P384)?.let {
                CosePublicKey(algorithm, it)
            }

            COSE_ALG_ES512 -> ecPublicKey(coseKey, keyType, COSE_CRV_P521)?.let {
                CosePublicKey(algorithm, it)
            }

            COSE_ALG_RS256, COSE_ALG_RS384, COSE_ALG_RS512 ->
                rsaPublicKey(coseKey, keyType)?.let { CosePublicKey(algorithm, it) }

            else -> null
        }
    }

    private fun ecPublicKey(coseKey: CborValue.MapValue, keyType: Long, curve: Int): PublicKey? {
        if (keyType != COSE_KTY_EC2) return null
        if (coseKey.intEntry(COSE_CRV)?.asLong() != curve.toLong()) return null
        val x = (coseKey.intEntry(COSE_X) as? CborValue.Bytes)?.value ?: return null
        val y = (coseKey.intEntry(COSE_Y) as? CborValue.Bytes)?.value ?: return null
        val curveName = when (curve) {
            COSE_CRV_P256 -> "secp256r1"
            COSE_CRV_P384 -> "secp384r1"
            COSE_CRV_P521 -> "secp521r1"
            else -> return null
        }
        return runCatching {
            val parameters = AlgorithmParameters.getInstance("EC").apply {
                init(ECGenParameterSpec(curveName))
            }.getParameterSpec(ECParameterSpec::class.java)
            val point = ECPoint(BigInteger(1, x), BigInteger(1, y))
            KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, parameters))
        }.getOrNull()
    }

    private fun rsaPublicKey(coseKey: CborValue.MapValue, keyType: Long): PublicKey? {
        if (keyType != COSE_KTY_RSA) return null
        val modulus = (coseKey.intEntry(COSE_RSA_N) as? CborValue.Bytes)?.value ?: return null
        val exponent = (coseKey.intEntry(COSE_RSA_E) as? CborValue.Bytes)?.value ?: return null
        return runCatching {
            KeyFactory.getInstance("RSA").generatePublic(
                RSAPublicKeySpec(BigInteger(1, modulus), BigInteger(1, exponent))
            )
        }.getOrNull()
    }

    private fun StoredPublicKey.toPublicKey(): PublicKey? = runCatching {
        val keyFactory = if (algorithm.isRsa()) "RSA" else "EC"
        KeyFactory.getInstance(keyFactory)
            .generatePublic(X509EncodedKeySpec(publicKeyEncoded))
    }.getOrNull()

    private fun javaSignatureAlgorithm(algorithm: Int): String? = when (algorithm) {
        COSE_ALG_ES256 -> "SHA256withECDSA"
        COSE_ALG_ES384 -> "SHA384withECDSA"
        COSE_ALG_ES512 -> "SHA512withECDSA"
        COSE_ALG_RS256 -> "SHA256withRSA"
        COSE_ALG_RS384 -> "SHA384withRSA"
        COSE_ALG_RS512 -> "SHA512withRSA"
        else -> null
    }

    private fun Int.isRsa(): Boolean = this == COSE_ALG_RS256 || this == COSE_ALG_RS384 ||
        this == COSE_ALG_RS512

    /**
     * Сверяет challenge из `clientDataJSON` с выданным сервером.
     *
     * Сравниваются байты, а не строки: разные платформы сериализуют base64url с паддингом и без,
     * и побайтовая сверка принимает оба варианта, не ослабляя проверку.
     */
    private fun String?.challengeMatches(expected: String): Boolean? {
        val actual = this?.decodeBase64Url() ?: return null
        val expectedBytes = expected.decodeBase64Url() ?: return null
        return MessageDigest.isEqual(actual, expectedBytes)
    }

    /** Пустой allow-list отключает проверку origin (см. конфиг `passkey.allowed-origins`). */
    private fun String?.originAllowed(allowedOrigins: Set<String>): Boolean {
        if (allowedOrigins.isEmpty()) return true
        val origin = this?.trim() ?: return false
        return origin in allowedOrigins
    }

    private fun parseObject(text: String?): JsonObject? = try {
        text?.let { Json.parseToJsonElement(it) as? JsonObject }
    } catch (_: Exception) {
        null
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.transports(): List<String> =
        (this[FIELD_TRANSPORTS] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .orEmpty()

    private fun CborValue.asLong(): Long? = when (this) {
        is CborValue.Unsigned -> value
        is CborValue.Negative -> value
        else -> null
    }

    private fun String?.decodeBase64Url(): ByteArray? = try {
        this?.let { Base64.getUrlDecoder().decode(it.trim().trimEnd('=')) }
    } catch (_: Exception) {
        null
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun readUnsignedBigEndian(data: ByteArray, offset: Int, length: Int): Long {
        var result = 0L
        for (index in offset until offset + length) {
            result = (result shl 8) or (data[index].toLong() and 0xFF)
        }
        return result
    }

    private sealed interface AuthenticatorDataResult {
        class Parsed(val data: AuthenticatorData) : AuthenticatorDataResult
        class Rejected(val reason: WebAuthnRejection) : AuthenticatorDataResult
    }

    private class AuthenticatorData(
        val signCount: Long,
        val credentialIdBytes: ByteArray? = null,
        val credentialPublicKey: CborValue.MapValue? = null,
    )

    private class CosePublicKey(val algorithm: Int, val publicKey: PublicKey)

    private companion object {
        const val FIELD_TYPE = "type"
        const val FIELD_RAW_ID = "rawId"
        const val FIELD_RESPONSE = "response"
        const val FIELD_CLIENT_DATA_JSON = "clientDataJSON"
        const val FIELD_CLIENT_TYPE = "type"
        const val FIELD_ORIGIN = "origin"
        const val FIELD_CHALLENGE = "challenge"
        const val FIELD_ATTESTATION_OBJECT = "attestationObject"
        const val FIELD_AUTHENTICATOR_DATA = "authenticatorData"
        const val FIELD_SIGNATURE = "signature"
        const val FIELD_TRANSPORTS = "transports"

        const val AUTH_DATA = "authData"
        const val CREDENTIAL_TYPE_PUBLIC_KEY = "public-key"
        const val CLIENT_TYPE_CREATE = "webauthn.create"
        const val CLIENT_TYPE_GET = "webauthn.get"

        const val RP_ID_HASH_LENGTH = 32
        const val SIGN_COUNT_OFFSET = 33
        const val MIN_AUTH_DATA_LENGTH = 37
        const val AAGUID_LENGTH = 16
        const val FLAG_USER_PRESENT = 0x01
        const val FLAG_ATTESTED_CREDENTIAL_DATA = 0x40

        const val COSE_KTY = 1
        const val COSE_ALG = 3
        const val COSE_CRV = -1
        const val COSE_X = -2
        const val COSE_Y = -3
        const val COSE_RSA_N = -1
        const val COSE_RSA_E = -2
        const val COSE_KTY_EC2 = 2L
        const val COSE_KTY_RSA = 3L
        const val COSE_CRV_P256 = 1
        const val COSE_CRV_P384 = 2
        const val COSE_CRV_P521 = 3
        const val COSE_ALG_ES256 = -7
        const val COSE_ALG_ES384 = -35
        const val COSE_ALG_ES512 = -36
        const val COSE_ALG_RS256 = -257
        const val COSE_ALG_RS384 = -258
        const val COSE_ALG_RS512 = -259
    }
}
