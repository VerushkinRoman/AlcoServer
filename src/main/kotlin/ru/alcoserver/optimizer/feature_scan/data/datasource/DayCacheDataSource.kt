package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay

interface DayCacheDataSource {
    suspend fun upsertDay(day: CachedDay): EmptyResult<Error>
    suspend fun daysForUser(userId: String): Result<List<CachedDay>, Error>
    suspend fun userIdsWithDays(): Result<List<String>, Error>
    suspend fun deleteDaysForDocument(documentPath: String): EmptyResult<Error>
    suspend fun deleteDaysForUser(userId: String): EmptyResult<Error>
    suspend fun deleteAllDays(): EmptyResult<Error>
    suspend fun dayCount(): Result<Int, Error>
}
