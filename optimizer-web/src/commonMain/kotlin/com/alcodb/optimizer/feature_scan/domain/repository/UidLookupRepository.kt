package com.alcodb.optimizer.feature_scan.domain.repository

import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result

interface UidLookupRepository {
    suspend fun findUidByEmail(email: String): Result<String?, Error>
}
