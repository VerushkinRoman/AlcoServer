package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.OrphanedRegistryUser

interface RegistryCleanupRepository {
    suspend fun findOrphanedRegistryUsers(): Result<Pair<Int, List<OrphanedRegistryUser>>, Error>
    suspend fun removeRegistryUser(email: String): EmptyResult<Error>
    suspend fun removeAllOrphanedRegistryUsers(users: List<OrphanedRegistryUser>): EmptyResult<Error>
}
