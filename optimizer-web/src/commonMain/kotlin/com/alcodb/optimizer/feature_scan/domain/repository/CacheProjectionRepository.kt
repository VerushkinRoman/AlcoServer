package com.alcodb.optimizer.feature_scan.domain.repository

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.models.CachedDay
import com.alcodb.optimizer.feature_scan.domain.models.CachedRegistryUser
import com.alcodb.optimizer.feature_scan.domain.models.LogicalUser
import com.alcodb.optimizer.feature_scan.domain.models.UserCalendarSummary

interface CacheProjectionRepository {
    suspend fun projectDocument(path: String, payload: String): EmptyResult<Error>
    suspend fun daysForUser(userId: String): Result<List<CachedDay>, Error>
    suspend fun userIdsWithDays(): Result<List<String>, Error>
    suspend fun summaries(): Result<List<UserCalendarSummary>, Error>
    suspend fun dayRecordCount(): Result<Int, Error>
    suspend fun logicalUsers(): Result<List<LogicalUser>, Error>
    suspend fun registryUser(email: String): Result<CachedRegistryUser?, Error>
    suspend fun saveRegistryUser(user: CachedRegistryUser): EmptyResult<Error>
    suspend fun deleteRegistryUser(email: String): EmptyResult<Error>
    suspend fun deleteUserData(userId: String, email: String?, uid: String?): EmptyResult<Error>
}
