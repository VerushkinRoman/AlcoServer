package ru.alcoserver.services

import com.google.cloud.firestore.Firestore
import com.google.firebase.cloud.FirestoreClient
import org.slf4j.LoggerFactory
import java.time.Instant
import java.util.Base64

/** Сохранённый passkey: публичная часть ключа и счётчик подписей. */
internal data class StoredPasskey(
    val credentialId: String,
    val uid: String,
    val algorithm: Int,
    val publicKeyEncoded: ByteArray,
    val signCount: Long,
    val transports: List<String>,
    val createdAt: Instant,
    val lastUsedAt: Instant? = null,
    val deviceName: String? = null,
)

internal interface PasskeyStore {
    fun save(passkey: StoredPasskey)

    fun find(credentialId: String): StoredPasskey?

    fun listByUid(uid: String): List<StoredPasskey>

    fun recordAuthentication(credentialId: String, signCount: Long, at: Instant)

    /**
     * Удаляет ключ, только если он принадлежит [uid].
     *
     * `false` — ключа нет или он чужой: отвязка не должна раскрывать существование чужих
     * credential и не может трогать чужие аккаунты.
     */
    fun delete(credentialId: String, uid: String): Boolean
}

/**
 * Passkeys в Firestore: коллекция `passkeys`, id документа — `credentialId` в base64url.
 *
 * Публичный ключ хранится в X.509 DER: это позволяет проверить подпись штатным
 * `KeyFactory` и не пересобирать COSE-ключ при каждом входе. Приватный ключ никогда не
 * покидает аутентификатор, поэтому в базе его нет.
 */
internal class FirestorePasskeyStore(
    private val firestoreProvider: () -> Firestore = { FirestoreClient.getFirestore() },
) : PasskeyStore {
    private val logger = LoggerFactory.getLogger(FirestorePasskeyStore::class.java)
    private val firestore: Firestore by lazy(firestoreProvider)

    override fun save(passkey: StoredPasskey) {
        val data = mutableMapOf<String, Any?>(
            FIELD_UID to passkey.uid,
            FIELD_ALGORITHM to passkey.algorithm,
            FIELD_PUBLIC_KEY to encode(passkey.publicKeyEncoded),
            FIELD_SIGN_COUNT to passkey.signCount,
            FIELD_TRANSPORTS to passkey.transports,
            FIELD_CREATED_AT to passkey.createdAt.toEpochMilli(),
        )
        passkey.deviceName?.let { data[FIELD_DEVICE_NAME] = it }
        firestore.collection(COLLECTION).document(passkey.credentialId).set(data).get()
    }

    override fun find(credentialId: String): StoredPasskey? = try {
        val snapshot = firestore.collection(COLLECTION).document(credentialId).get().get()
        snapshot.toPasskey(credentialId)
    } catch (e: Exception) {
        logger.warn("Failed to read a passkey", e)
        null
    }

    override fun listByUid(uid: String): List<StoredPasskey> = try {
        firestore.collection(COLLECTION)
            .whereEqualTo(FIELD_UID, uid)
            .limit(LIST_LIMIT)
            .get()
            .get()
            .documents
            .mapNotNull { snapshot -> snapshot.toPasskey(snapshot.id) }
    } catch (e: Exception) {
        logger.warn("Failed to list passkeys", e)
        emptyList()
    }

    override fun delete(credentialId: String, uid: String): Boolean {
        val document = firestore.collection(COLLECTION).document(credentialId)
        val snapshot = document.get().get()
        if (!snapshot.exists() || snapshot.getString(FIELD_UID) != uid) return false
        document.delete().get()
        return true
    }

    override fun recordAuthentication(credentialId: String, signCount: Long, at: Instant) {
        try {
            firestore.collection(COLLECTION).document(credentialId).update(
                mapOf(
                    FIELD_SIGN_COUNT to signCount,
                    FIELD_LAST_USED_AT to at.toEpochMilli(),
                )
            ).get()
        } catch (e: Exception) {
            // Счётчик — защита от клонирования, а не условие входа: сбой записи не отменяет
            // уже проверенную подпись и не должен ломать вход.
            logger.warn("Failed to update a passkey counter", e)
        }
    }

    private fun com.google.cloud.firestore.DocumentSnapshot.toPasskey(
        credentialId: String,
    ): StoredPasskey? = try {
        val uid = getString(FIELD_UID) ?: return null
        val publicKey = getString(FIELD_PUBLIC_KEY)?.let(::decode) ?: return null
        @Suppress("UNCHECKED_CAST")
        val transports = (get(FIELD_TRANSPORTS) as? List<String>).orEmpty()
        StoredPasskey(
            credentialId = credentialId,
            uid = uid,
            algorithm = (getLong(FIELD_ALGORITHM) ?: 0L).toInt(),
            publicKeyEncoded = publicKey,
            signCount = getLong(FIELD_SIGN_COUNT) ?: 0L,
            transports = transports,
            createdAt = Instant.ofEpochMilli(getLong(FIELD_CREATED_AT) ?: 0L),
            lastUsedAt = getLong(FIELD_LAST_USED_AT)?.let(Instant::ofEpochMilli),
            deviceName = getString(FIELD_DEVICE_NAME),
        )
    } catch (e: Exception) {
        logger.warn("Malformed passkey document: {}", credentialId, e)
        null
    }

    private fun encode(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun decode(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

    private companion object {
        const val COLLECTION = "passkeys"
        const val FIELD_UID = "uid"
        const val FIELD_ALGORITHM = "algorithm"
        const val FIELD_PUBLIC_KEY = "publicKey"
        const val FIELD_SIGN_COUNT = "signCount"
        const val FIELD_TRANSPORTS = "transports"
        const val FIELD_CREATED_AT = "createdAt"
        const val FIELD_LAST_USED_AT = "lastUsedAt"
        const val FIELD_DEVICE_NAME = "deviceName"
        const val LIST_LIMIT = 20
    }
}
