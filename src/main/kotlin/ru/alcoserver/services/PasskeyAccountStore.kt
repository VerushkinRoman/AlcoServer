package ru.alcoserver.services

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException

/** Данные аккаунта, нужные для сущности WebAuthn `user`. */
internal data class PasskeyAccount(
    val uid: String,
    val email: String?,
    val displayName: String?,
)

/** Владелец passkey и выдача токена входа по нему. */
internal interface PasskeyAccountStore {
    fun account(uid: String): PasskeyAccount?

    fun signInToken(uid: String): String
}

/**
 * Firebase-реализация: uid приходит из проверенного ID-токена, поэтому поиск идёт по нему, а не
 * по адресу, присланному клиентом. Токен входа — обычный custom token: passkey доказывает
 * владение аккаунтом, а Firebase лишь выпускает сессию.
 */
internal class FirebasePasskeyAccountStore : PasskeyAccountStore {
    override fun account(uid: String): PasskeyAccount? = try {
        val user = FirebaseAuth.getInstance().getUser(uid)
        PasskeyAccount(
            uid = user.uid,
            email = user.email,
            displayName = user.displayName,
        )
    } catch (_: FirebaseAuthException) {
        null
    }

    override fun signInToken(uid: String): String =
        FirebaseAuth.getInstance().createCustomToken(uid)
}
