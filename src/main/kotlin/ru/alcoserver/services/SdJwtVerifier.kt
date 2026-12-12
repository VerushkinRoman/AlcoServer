package ru.alcoserver.services

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSObject
import com.nimbusds.jose.JWSVerifier
import com.nimbusds.jose.crypto.Ed25519Verifier
import com.nimbusds.jose.crypto.ECDSAVerifier
import com.nimbusds.jose.crypto.RSASSAVerifier
import com.nimbusds.jose.jwk.ECKey
import com.nimbusds.jose.jwk.JWK
import com.nimbusds.jose.jwk.OctetKeyPair
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.util.Base64URL
import com.nimbusds.jwt.SignedJWT
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Результат проверки SD-JWT: либо доверенные claims, либо причина отказа. */
internal sealed interface SdJwtVerification {
    data class Verified(
        val claims: Map<String, JsonElement>,
        val keyBindingNonce: String,
    ) : SdJwtVerification

    data class Rejected(val reason: SdJwtRejection) : SdJwtVerification
}

internal enum class SdJwtRejection {
    Empty,
    TooLarge,
    Malformed,
    UnsupportedAlgorithm,
    UnsupportedDisclosureAlgorithm,
    IssuerMismatch,
    UnknownIssuerKey,
    IssuerSignatureInvalid,
    CredentialTypeMismatch,
    Expired,
    NotYetValid,
    DisclosureMismatch,
    MissingKeyBinding,
    KeyBindingSignatureInvalid,
    KeyBindingHashMismatch,
    NonceMismatch,
    AudienceMismatch,
}

/**
 * Проверка SD-JWT (RFC 9901) в объёме, нужном для `UserInfoCredential`.
 *
 * Порядок проверок: issuer-подпись по доверенному ключу → сроки и тип credential → целостность
 * disclosures → Key Binding JWT (подпись ключом из `cnf`, `sd_hash`, `nonce`, `aud`). Проверка
 * криптографии и проверка политики адреса разделены: этот класс только отвечает на вопрос
 * «документ подлинный и предъявлен тем, кому выдан», а что считать допустимым адресом решает
 * [VerifiedEmailPolicy].
 */
internal class SdJwtVerifier(
    private val keyResolver: IssuerKeyResolver,
    private val trustedIssuers: Set<String>,
    private val expectedCredentialType: String,
    private val clock: () -> Instant = { Instant.now() },
    private val allowedClockSkew: Duration = 60.seconds,
    private val keyBindingMaxAge: Duration = 5.minutes,
    private val maxPresentationLength: Int = MAX_PRESENTATION_LENGTH,
) {
    suspend fun verify(
        presentation: String,
        expectedNonce: String,
        expectedAudiences: Set<String>,
    ): SdJwtVerification {
        val trimmed = presentation.trim()
        if (trimmed.isEmpty()) return SdJwtVerification.Rejected(SdJwtRejection.Empty)
        if (trimmed.length > maxPresentationLength) {
            return SdJwtVerification.Rejected(SdJwtRejection.TooLarge)
        }

        val segments = trimmed.split('~')
        if (segments.size < 2) return SdJwtVerification.Rejected(SdJwtRejection.MissingKeyBinding)
        val lastSegment = segments.last()
        val hasKeyBinding = lastSegment.isNotBlank() && lastSegment.count { it == '.' } == 2
        val issuerJwtString = segments.first()
        val disclosures = if (hasKeyBinding) {
            segments.subList(1, segments.size - 1)
        } else {
            segments.subList(1, segments.size)
        }

        val issuerJwt = try {
            SignedJWT.parse(issuerJwtString)
        } catch (_: Exception) {
            return SdJwtVerification.Rejected(SdJwtRejection.Malformed)
        }
        val issuerAlgorithm = issuerJwt.header.algorithm
        if (issuerAlgorithm !in ALLOWED_ALGORITHMS) {
            return SdJwtVerification.Rejected(SdJwtRejection.UnsupportedAlgorithm)
        }
        val issuer = issuerJwt.jwtClaimsSet.issuer?.takeIf(String::isNotBlank)
            ?: return SdJwtVerification.Rejected(SdJwtRejection.Malformed)
        if (issuer !in trustedIssuers) {
            return SdJwtVerification.Rejected(SdJwtRejection.IssuerMismatch)
        }
        val candidateKeys = if (issuerJwt.header.keyID != null) {
            listOfNotNull(keyResolver.resolve(issuer, issuerJwt.header.keyID, issuerAlgorithm))
        } else {
            keyResolver.resolveAll(issuer, issuerAlgorithm)
        }
        if (candidateKeys.isEmpty()) {
            return SdJwtVerification.Rejected(SdJwtRejection.UnknownIssuerKey)
        }
        val issuerSignatureValid = candidateKeys.any { candidate ->
            val verifier = verifierFor(candidate, issuerAlgorithm) ?: return@any false
            try {
                issuerJwt.verify(verifier)
            } catch (_: Exception) {
                false
            }
        }
        if (!issuerSignatureValid) {
            return SdJwtVerification.Rejected(SdJwtRejection.IssuerSignatureInvalid)
        }

        val claims = try {
            Json.parseToJsonElement(issuerJwt.jwtClaimsSet.toString()).jsonObject
        } catch (_: Exception) {
            return SdJwtVerification.Rejected(SdJwtRejection.Malformed)
        }
        val nowSeconds = clock().epochSecond
        val skewSeconds = allowedClockSkew.inWholeSeconds

        val expiresAt = claims.longClaim(EXP)
            ?: return SdJwtVerification.Rejected(SdJwtRejection.Malformed)
        if (nowSeconds > expiresAt + skewSeconds) {
            return SdJwtVerification.Rejected(SdJwtRejection.Expired)
        }
        val issuedAt = claims.longClaim(IAT)
            ?: return SdJwtVerification.Rejected(SdJwtRejection.Malformed)
        if (issuedAt > nowSeconds + skewSeconds) {
            return SdJwtVerification.Rejected(SdJwtRejection.NotYetValid)
        }
        val notBefore = claims.longClaim(NBF)
        if (notBefore != null && nowSeconds + skewSeconds < notBefore) {
            return SdJwtVerification.Rejected(SdJwtRejection.NotYetValid)
        }
        if (claims.stringClaim(VCT) != expectedCredentialType) {
            return SdJwtVerification.Rejected(SdJwtRejection.CredentialTypeMismatch)
        }
        val disclosureAlgorithm = claims.stringClaim(SD_ALG)
        if (disclosureAlgorithm != null && disclosureAlgorithm != SHA_256_ALG) {
            return SdJwtVerification.Rejected(SdJwtRejection.UnsupportedDisclosureAlgorithm)
        }

        val disclosed = verifyDisclosures(claims, disclosures)
            ?: return SdJwtVerification.Rejected(SdJwtRejection.DisclosureMismatch)
        if (!hasKeyBinding) return SdJwtVerification.Rejected(SdJwtRejection.MissingKeyBinding)

        val keyBindingRejection = verifyKeyBinding(
            keyBindingJwt = lastSegment,
            presentationWithoutKeyBinding = trimmed.substring(0, trimmed.length - lastSegment.length),
            claims = claims,
            expectedNonce = expectedNonce,
            expectedAudiences = expectedAudiences,
            nowSeconds = nowSeconds,
            skewSeconds = skewSeconds,
        )
        if (keyBindingRejection != null) return SdJwtVerification.Rejected(keyBindingRejection)

        val allClaims = claims.keys
            .filterNot { it in RESERVED_CLAIMS }
            .associateWith { claims.getValue(it) } + disclosed
        return SdJwtVerification.Verified(
            claims = allClaims,
            keyBindingNonce = expectedNonce,
        )
    }

    /**
     * Возвращает раскрытые claims или `null`, если disclosure не соответствует ни одному хешу
     * `_sd`, повторяется или не является тройкой `[salt, name, value]`.
     */
    private fun verifyDisclosures(
        claims: JsonObject,
        disclosures: List<String>,
    ): Map<String, JsonElement>? {
        val digests = (claims[SD_DIGESTS] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            ?.toSet()
            .orEmpty()
        val disclosed = mutableMapOf<String, JsonElement>()
        val used = mutableSetOf<String>()
        for (disclosure in disclosures) {
            if (disclosure.isBlank()) continue
            val digest = sha256Base64Url(disclosure)
            if (digest !in digests || !used.add(digest)) return null
            val decoded = try {
                String(Base64URL(disclosure).decode(), StandardCharsets.UTF_8)
            } catch (_: Exception) {
                return null
            }
            val parts = try {
                Json.parseToJsonElement(decoded).jsonArray
            } catch (_: Exception) {
                return null
            }
            if (parts.size != 3) return null
            val name = (parts[1] as? JsonPrimitive)?.contentOrNull ?: return null
            if (name.isBlank()) return null
            disclosed[name] = parts[2]
        }
        return disclosed
    }

    private fun verifyKeyBinding(
        keyBindingJwt: String,
        presentationWithoutKeyBinding: String,
        claims: JsonObject,
        expectedNonce: String,
        expectedAudiences: Set<String>,
        nowSeconds: Long,
        skewSeconds: Long,
    ): SdJwtRejection? {
        val jws = try {
            JWSObject.parse(keyBindingJwt)
        } catch (_: Exception) {
            return SdJwtRejection.Malformed
        }
        val algorithm = jws.header.algorithm
        if (algorithm !in ALLOWED_ALGORITHMS) return SdJwtRejection.UnsupportedAlgorithm
        val keyType = jws.header.type?.type
        if (keyType != null && keyType != KEY_BINDING_TYPE) return SdJwtRejection.Malformed

        val holderKey = claims[CNF]?.jsonObject?.get(JWK_FIELD)?.let { element ->
            try {
                JWK.parse(element.jsonObject.toPlainMap())
            } catch (_: Exception) {
                null
            }
        } ?: return SdJwtRejection.MissingKeyBinding

        val verifier = verifierFor(holderKey, algorithm)
            ?: return SdJwtRejection.UnsupportedAlgorithm
        val signatureValid = try {
            jws.verify(verifier)
        } catch (_: Exception) {
            false
        }
        if (!signatureValid) return SdJwtRejection.KeyBindingSignatureInvalid

        val payload = try {
            Json.parseToJsonElement(jws.payload.toString()).jsonObject
        } catch (_: Exception) {
            return SdJwtRejection.Malformed
        }

        val expectedHash = sha256Base64Url(presentationWithoutKeyBinding)
        if (payload.stringClaim(SD_HASH) != expectedHash) {
            return SdJwtRejection.KeyBindingHashMismatch
        }
        if (payload.stringClaim(NONCE) != expectedNonce) {
            return SdJwtRejection.NonceMismatch
        }
        val audiences = when (val aud = payload["aud"]) {
            is JsonPrimitive -> listOfNotNull(aud.contentOrNull)
            is JsonArray -> aud.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            else -> emptyList()
        }
        if (expectedAudiences.isNotEmpty() && audiences.none { it in expectedAudiences }) {
            return SdJwtRejection.AudienceMismatch
        }
        val issuedAt = payload.stringClaim(IAT)?.toLongOrNull()
            ?: payload.longClaim(IAT)
            ?: return SdJwtRejection.Malformed
        if (issuedAt > nowSeconds + skewSeconds) return SdJwtRejection.NotYetValid
        if (abs(nowSeconds - issuedAt) > keyBindingMaxAge.inWholeSeconds + skewSeconds) {
            return SdJwtRejection.Expired
        }
        return null
    }

    private fun verifierFor(key: JWK, algorithm: JWSAlgorithm): JWSVerifier? = try {
        when {
            key is ECKey && algorithm.name.startsWith("ES") -> ECDSAVerifier(key.toECKey())
            key is RSAKey && algorithm.name.startsWith("RS") -> RSASSAVerifier(key.toRSAKey())
            key is OctetKeyPair && algorithm == JWSAlgorithm.EdDSA -> Ed25519Verifier(key.toOctetKeyPair())
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    private fun sha256Base64Url(value: String): String =
        Base64URL.encode(
            MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(StandardCharsets.UTF_8))
        ).toString()

    private fun JsonObject.stringClaim(name: String): String? =
        (this[name] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.longClaim(name: String): Long? =
        (this[name] as? JsonPrimitive)?.longOrNull

    private fun JsonElement.toPlainValue(): Any? = when (this) {
        is JsonObject -> toPlainMap()
        is JsonArray -> map { it.toPlainValue() }
        is JsonPrimitive -> when {
            isString -> content
            booleanOrNull != null -> booleanOrNull
            longOrNull != null -> longOrNull
            doubleOrNull != null -> doubleOrNull
            else -> contentOrNull
        }
    }

    private fun JsonObject.toPlainMap(): Map<String, Any?> =
        entries.associate { (key, value) -> key to value.toPlainValue() }

    private companion object {
        const val MAX_PRESENTATION_LENGTH = 16 * 1024
        const val KEY_BINDING_TYPE = "kb+jwt"
        const val SHA_256_ALG = "sha-256"
        const val EXP = "exp"
        const val IAT = "iat"
        const val NBF = "nbf"
        const val VCT = "vct"
        const val CNF = "cnf"
        const val NONCE = "nonce"
        const val SD_HASH = "sd_hash"
        const val JWK_FIELD = "jwk"
        const val SD_DIGESTS = "_sd"
        const val SD_ALG = "_sd_alg"

        val ALLOWED_ALGORITHMS: Set<JWSAlgorithm> = setOf(
            JWSAlgorithm.ES256,
            JWSAlgorithm.ES384,
            JWSAlgorithm.ES512,
            JWSAlgorithm.RS256,
            JWSAlgorithm.RS384,
            JWSAlgorithm.RS512,
            JWSAlgorithm.EdDSA,
        )

        val RESERVED_CLAIMS: Set<String> = setOf(SD_DIGESTS, SD_ALG)
    }
}
