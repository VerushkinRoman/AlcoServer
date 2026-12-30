package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result

interface UidLookupRepository {
    suspend fun findUidByEmail(email: String): Result<String?, Error>
}
