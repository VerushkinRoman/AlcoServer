package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.DeleteAllResult
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import kotlinx.coroutines.flow.Flow

interface UserDeletionRepository {
    suspend fun deleteAllInactiveUsers(): Result<DeleteAllResult, Error>
    suspend fun deleteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error>
    suspend fun exportFailedUsers(users: List<InactiveUser>): Result<String, Error>
    fun getDeletionLog(): Flow<List<String>>
    suspend fun pauseDeletion(): EmptyResult<Error>
    suspend fun resumeDeletion(): EmptyResult<Error>
    suspend fun stopDeletion(): EmptyResult<Error>
}
