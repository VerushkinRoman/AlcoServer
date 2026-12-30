package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.LogicalUser

interface LogicalUserCacheDataSource {
    suspend fun upsertLogicalUser(user: LogicalUser): EmptyResult<Error>
    suspend fun logicalUsers(): Result<List<LogicalUser>, Error>
    suspend fun logicalUserByUid(uid: String): Result<LogicalUser?, Error>
    suspend fun attachEmailToUid(uid: String, email: String): EmptyResult<Error>
    suspend fun deleteLogicalUser(id: String): EmptyResult<Error>
    suspend fun deleteAllLogicalUsers(): EmptyResult<Error>
}
