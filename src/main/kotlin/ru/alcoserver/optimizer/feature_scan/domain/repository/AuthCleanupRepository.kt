package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result

interface AuthCleanupRepository {
    suspend fun findOrphanedAuthUsers(): Result<List<String>, Error>
    suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error>
    suspend fun deleteAuthUserByIdentifier(id: String): EmptyResult<Error>
}
