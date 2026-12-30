package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser

interface RegistryCacheDataSource {
    suspend fun upsertRegistryUser(user: CachedRegistryUser): EmptyResult<Error>
    suspend fun setRegistryUid(email: String, uid: String): EmptyResult<Error>
    suspend fun registryUser(email: String): Result<CachedRegistryUser?, Error>
    suspend fun deleteRegistryUser(email: String): EmptyResult<Error>
    suspend fun deleteAllRegistryUsers(): EmptyResult<Error>
}
