package ru.alcoserver.services

import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.ECDSASigner
import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.ECKey
import com.nimbusds.jose.jwk.JWK
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import com.nimbusds.jose.util.Base64URL
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant

/**
 * Собирает SD-JWT так, как его выпускает Google: подписанный issuer-JWT с `_sd`,
 * disclosures и Key Binding JWT ключом из `cnf`.
 *
 * Тесты используют собственные ключи, поэтому сеть и настоящий Google не нужны.
 */
internal class SdJwtFixture {
    val now: Instant = Instant.parse("2026-12-07T10:00:00Z")

    val issuerKey: ECKey = ECKeyGenerator(Curve.P_256).keyID(ISSUER_KEY_ID).generate()
    val holderKey: ECKey = ECKeyGenerator(Curve.P_256).keyID(HOLDER_KEY_ID).generate()

    fun resolver(known: Boolean = true): IssuerKeyResolver = object : IssuerKeyResolver {
        override suspend fun resolve(issuer: String, keyId: String?, algorithm: JWSAlgorithm?): JWK? =
            if (known && (keyId == null || keyId == ISSUER_KEY_ID)) issuerKey else null
    }

    fun presentation(
        nonce: String = NONCE,
        audience: String = AUDIENCE,
        issuer: String = ISSUER,
        credentialType: String = CREDENTIAL_TYPE,
        issuedAt: Instant = now,
        expiresAt: Instant = now.plusSeconds(300),
        claims: List<Pair<String, JsonElement>> = defaultDisclosedClaims(),
        tamperDisclosures: Boolean = false,
        keyBindingKey: ECKey = holderKey,
        includeKeyBinding: Boolean = true,
        keyBindingIssuedAt: Instant = issuedAt,
    ): String {
        val disclosures = claims.map { (name, value) -> disclosure(name, value) }
        val digests = disclosures.map { sha256Base64Url(it) }
        val payload = buildMap<String, Any> {
            put("iss", issuer)
            put("iat", issuedAt.epochSecond)
            put("exp", expiresAt.epochSecond)
            put("vct", credentialType)
            put("cnf", mapOf("jwk" to holderKey.toPublicJWK().toJSONObject()))
            put("_sd", digests)
            put("_sd_alg", "sha-256")
        }
        val presentationWithoutKeyBinding = buildString {
            append(signWithIssuerKey(payload))
            disclosures.forEach { disclosure ->
                append('~')
                append(if (tamperDisclosures) tamper(disclosure) else disclosure)
            }
            append('~')
        }
        if (!includeKeyBinding) return presentationWithoutKeyBinding
        val keyBinding = signKeyBinding(
            key = keyBindingKey,
            claims = mapOf(
                "nonce" to nonce,
                "aud" to audience,
                "iat" to keyBindingIssuedAt.epochSecond,
                "sd_hash" to sha256Base64Url(presentationWithoutKeyBinding),
            ),
        )
        return presentationWithoutKeyBinding + keyBinding
    }

    private fun signWithIssuerKey(payload: Map<String, Any>): String {
        val jwt = SignedJWT(
            JWSHeader.Builder(JWSAlgorithm.ES256)
                .keyID(ISSUER_KEY_ID)
                .type(JOSEObjectType.JWT)
                .build(),
            JWTClaimsSet.parse(payload),
        )
        jwt.sign(ECDSASigner(issuerKey))
        return jwt.serialize()
    }

    private fun signKeyBinding(key: ECKey, claims: Map<String, Any>): String {
        val jwt = SignedJWT(
            JWSHeader.Builder(JWSAlgorithm.ES256)
                .keyID(key.keyID)
                .type(JOSEObjectType(KEY_BINDING_TYPE))
                .build(),
            JWTClaimsSet.parse(claims),
        )
        jwt.sign(ECDSASigner(key))
        return jwt.serialize()
    }

    private fun disclosure(name: String, value: JsonElement): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val array = JsonArray(
            listOf(
                JsonPrimitive(Base64URL.encode(salt).toString()),
                JsonPrimitive(name),
                value,
            )
        )
        return Base64URL.encode(array.toString().toByteArray(StandardCharsets.UTF_8)).toString()
    }

    /** Меняет disclosure так, чтобы хеш перестал совпадать с `_sd`. */
    private fun tamper(disclosure: String): String {
        val decoded = String(Base64URL(disclosure).decode(), StandardCharsets.UTF_8)
        val changed = decoded.replaceFirst(NEUTRAL_SUFFIX, TAMPERED_SUFFIX)
        return Base64URL.encode(changed.toByteArray(StandardCharsets.UTF_8)).toString()
    }

    private fun sha256Base64Url(value: String): String = Base64URL.encode(
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
    ).toString()

    internal companion object {
        const val ISSUER = "https://verifiablecredentials-pa.googleapis.com"
        const val CREDENTIAL_TYPE = "UserInfoCredential"
        const val AUDIENCE = "android:apk-key-hash:test"
        const val NONCE = "challenge-nonce"
        const val ISSUER_KEY_ID = "issuer-key"
        const val HOLDER_KEY_ID = "holder-key"
        const val KEY_BINDING_TYPE = "kb+jwt"
        const val NEUTRAL_SUFFIX = "gmail.com"
        const val TAMPERED_SUFFIX = "gmail.co"

        const val EMAIL = "jane.doe@gmail.com"

        fun defaultDisclosedClaims(): List<Pair<String, JsonElement>> = listOf(
            "email" to JsonPrimitive(EMAIL),
            "email_verified" to JsonPrimitive(true),
            "name" to JsonPrimitive("Jane Doe"),
            "hd" to JsonPrimitive(""),
        )
    }
}

/** Значение claims как `JsonElement` для проверок. */
internal fun Map<String, JsonElement>.verifiedFlag(): Boolean =
    getValue("email_verified").jsonPrimitive.boolean

/** Удобный разбор строки в JSON-объект для тестовых пейлоадов. */
internal fun jsonObject(text: String): JsonObject = Json.parseToJsonElement(text) as JsonObject
