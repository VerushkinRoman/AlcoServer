package ru.alcoserver.optimizer.common.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result

data class AuthUserRecord(
    val uid: String,
    val email: String?,
)

interface FirebaseAuthDataSource {
    suspend fun deleteAuthUser(uid: String): EmptyResult<Error>
    suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error>
    suspend fun listAllAuthUsers(): Result<List<String>, Error>
    suspend fun listAllAuthUserRecords(): Result<List<AuthUserRecord>, Error>
}
