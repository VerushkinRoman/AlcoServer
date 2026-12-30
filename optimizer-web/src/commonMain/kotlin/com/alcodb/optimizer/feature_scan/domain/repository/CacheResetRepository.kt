package com.alcodb.optimizer.feature_scan.domain.repository

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error

interface CacheResetRepository {
    suspend fun resetCache(): EmptyResult<Error>
    suspend fun markAllDocumentsPending(): EmptyResult<Error>
}
