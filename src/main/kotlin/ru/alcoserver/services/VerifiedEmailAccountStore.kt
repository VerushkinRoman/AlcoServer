package ru.alcoserver.services

import com.google.firebase.auth.AuthErrorCode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.UserRecord

/** Выдача токена входа для проверенного адреса. */
internal interface VerifiedEmailAccountStore {
    /** UID существующего пользователя с этим адресом или созданного для него. */
    fun signInToken(email: String): String
}

/**
 * Firebase-реализация: адрес уже проверен криптографически, поэтому пользователь получает
 * `emailVerified = true` без письма. Адрес уникален в проекте, поэтому вход восстанавливает
 * существующий аккаунт, а не создаёт второй.
 */
internal class FirebaseVerifiedEmailAccountStore : VerifiedEmailAccountStore {
    override fun signInToken(email: String): String {
        val auth = FirebaseAuth.getInstance()
        val existing = try {
            auth.getUserByEmail(email)
        } catch (e: FirebaseAuthException) {
            if (e.authErrorCode != AuthErrorCode.USER_NOT_FOUND) throw e
            null
        }
        val user = existing ?: auth.createUser(
            UserRecord.CreateRequest()
                .setEmail(email)
                .setEmailVerified(true)
        )
        if (!user.isEmailVerified) {
            auth.updateUser(UserRecord.UpdateRequest(user.uid).setEmailVerified(true))
        }
        return auth.createCustomToken(user.uid)
    }
}
