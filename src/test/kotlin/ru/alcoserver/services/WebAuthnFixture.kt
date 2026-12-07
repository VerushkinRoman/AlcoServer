package ru.alcoserver.services

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Собирает ответы аутентификатора так, как их присылает Credential Manager: настоящий ключ
 * P-256, настоящая подпись и настоящие `authData`/`clientDataJSON`. Сервер проверяет их без
 * сети и без Firebase.
 */
internal class WebAuthnFixture {
    val rpId: String = "alcoserver.ru"
    val origin: String = "android:apk-key-hash:test"

    private val keyPair: KeyPair = newKeyPair()
    val credentialId: ByteArray = ByteArray(CREDENTIAL_ID_BYTES).also {
        SecureRandom().nextBytes(it)
    }
    val credentialIdEncoded: String = base64Url(credentialId)

    fun storedKey(keyPair: KeyPair = this.keyPair): StoredPublicKey =
        StoredPublicKey(algorithm = COSE_ALG_ES256, publicKeyEncoded = keyPair.public.encoded)

    fun registrationJson(
        challenge: String,
        credentialId: ByteArray = this.credentialId,
        signCount: Long = 1,
        rpId: String = this.rpId,
        origin: String = this.origin,
        keyPair: KeyPair = this.keyPair,
    ): String {
        val authData = registrationAuthData(
            credentialId = credentialId,
            signCount = signCount,
            rpId = rpId,
            keyPair = keyPair,
        )
        val attestationObject = cborTextMap(
            "fmt" to cborText("none"),
            "attStmt" to cborTextMap(),
            "authData" to cborBytes(authData),
        )
        val clientData = clientData(
            type = "webauthn.create",
            challenge = challenge,
            origin = origin,
        )
        val encodedId = base64Url(credentialId)
        return buildJsonObject {
            put("id", encodedId)
            put("rawId", encodedId)
            put("type", "public-key")
            putJsonObject("response") {
                put("clientDataJSON", base64Url(clientData))
                put("attestationObject", base64Url(attestationObject))
                putJsonArray("transports") { add("internal") }
            }
        }.toString()
    }

    fun assertionJson(
        challenge: String,
        credentialId: ByteArray = this.credentialId,
        signCount: Long = 2,
        rpId: String = this.rpId,
        origin: String = this.origin,
        signingKeyPair: KeyPair = this.keyPair,
    ): String {
        val authData = rpIdHash(rpId) +
            byteArrayOf(FLAG_USER_PRESENT.toByte()) +
            ByteBuffer.allocate(4).putInt(signCount.toInt()).array()
        val clientData = clientData(
            type = "webauthn.get",
            challenge = challenge,
            origin = origin,
        )
        val signedBytes = authData + sha256(clientData)
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(signingKeyPair.private)
            update(signedBytes)
            sign()
        }
        val encodedId = base64Url(credentialId)
        return buildJsonObject {
            put("id", encodedId)
            put("rawId", encodedId)
            put("type", "public-key")
            putJsonObject("response") {
                put("clientDataJSON", base64Url(clientData))
                put("authenticatorData", base64Url(authData))
                put("signature", base64Url(signature))
                put("userHandle", base64Url(ByteArray(32)))
            }
        }.toString()
    }

    private fun registrationAuthData(
        credentialId: ByteArray,
        signCount: Long,
        rpId: String,
        keyPair: KeyPair,
    ): ByteArray {
        val coseKey = coseKey(keyPair)
        return rpIdHash(rpId) +
            byteArrayOf((FLAG_USER_PRESENT or FLAG_ATTESTED_CREDENTIAL_DATA).toByte()) +
            ByteBuffer.allocate(4).putInt(signCount.toInt()).array() +
            ByteArray(AAGUID_BYTES) +
            byteArrayOf((credentialId.size shr 8).toByte(), credentialId.size.toByte()) +
            credentialId +
            coseKey
    }

    private fun coseKey(keyPair: KeyPair): ByteArray {
        val publicKey = keyPair.public as ECPublicKey
        val coordinateSize = (publicKey.params.curve.field.fieldSize + 7) / 8
        val x = publicKey.w.affineX.toFixedLength(coordinateSize)
        val y = publicKey.w.affineY.toFixedLength(coordinateSize)
        return cborByteMap(
            cborUnsigned(COSE_KTY) to cborUnsigned(COSE_KTY_EC2),
            cborUnsigned(COSE_ALG_KEY) to cborNegative(COSE_ALG_ES256),
            cborNegative(COSE_CRV_KEY) to cborUnsigned(COSE_CRV_P256),
            cborNegative(COSE_X) to cborBytes(x),
            cborNegative(COSE_Y) to cborBytes(y),
        )
    }

    private fun clientData(type: String, challenge: String, origin: String): ByteArray =
        """{"type":"$type","challenge":"$challenge","origin":"$origin","crossOrigin":false}"""
            .toByteArray(StandardCharsets.UTF_8)

    private fun rpIdHash(rpId: String): ByteArray = sha256(rpId.toByteArray(StandardCharsets.UTF_8))

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun BigInteger.toFixedLength(length: Int): ByteArray {
        val bytes = toByteArray()
        return when {
            bytes.size == length -> bytes
            bytes.size > length -> bytes.copyOfRange(bytes.size - length, bytes.size)
            else -> ByteArray(length - bytes.size) + bytes
        }
    }

    companion object {
        const val COSE_ALG_ES256 = -7
        const val ORIGIN_OTHER = "android:apk-key-hash:other"
        private const val CREDENTIAL_ID_BYTES = 16
        private const val AAGUID_BYTES = 16
        private const val FLAG_USER_PRESENT = 0x01
        private const val FLAG_ATTESTED_CREDENTIAL_DATA = 0x40
        private const val COSE_KTY = 1
        private const val COSE_ALG_KEY = 3
        private const val COSE_KTY_EC2 = 2
        private const val COSE_CRV_KEY = -1
        private const val COSE_CRV_P256 = 1
        private const val COSE_X = -2
        private const val COSE_Y = -3

        fun newKeyPair(): KeyPair =
            KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"))
            }.generateKeyPair()

        fun base64Url(bytes: ByteArray): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        // --- минимальный CBOR-энкодер для тестовых документов ---

        fun cborTextMap(vararg entries: Pair<String, ByteArray>): ByteArray =
            cborByteMap(*entries.map { (key, value) -> cborText(key) to value }.toTypedArray())

        fun cborByteMap(vararg entries: Pair<ByteArray, ByteArray>): ByteArray =
            cborHeader(MAJOR_MAP, entries.size) +
                entries.flatMap { (key, value) -> key.toList() + value.toList() }.toByteArray()

        fun cborText(value: String): ByteArray {
            val bytes = value.toByteArray(StandardCharsets.UTF_8)
            return cborHeader(MAJOR_TEXT, bytes.size) + bytes
        }

        fun cborBytes(value: ByteArray): ByteArray = cborHeader(MAJOR_BYTES, value.size) + value

        fun cborUnsigned(value: Int): ByteArray = cborHeader(MAJOR_UNSIGNED, value)

        fun cborNegative(value: Int): ByteArray = cborHeader(MAJOR_NEGATIVE, -1 - value)

        private fun cborHeader(major: Int, length: Int): ByteArray = when {
            length < 24 -> byteArrayOf(((major shl 5) or length).toByte())
            length < 256 -> byteArrayOf(((major shl 5) or 24).toByte(), length.toByte())
            else -> byteArrayOf(
                ((major shl 5) or 25).toByte(),
                (length shr 8).toByte(),
                length.toByte(),
            )
        }

        private const val MAJOR_UNSIGNED = 0
        private const val MAJOR_NEGATIVE = 1
        private const val MAJOR_BYTES = 2
        private const val MAJOR_TEXT = 3
        private const val MAJOR_MAP = 5
    }
}
