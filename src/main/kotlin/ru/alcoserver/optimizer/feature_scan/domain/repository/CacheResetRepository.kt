package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error

interface CacheResetRepository {
    suspend fun resetCache(): EmptyResult<Error>
    suspend fun markAllDocumentsPending(): EmptyResult<Error>
}
