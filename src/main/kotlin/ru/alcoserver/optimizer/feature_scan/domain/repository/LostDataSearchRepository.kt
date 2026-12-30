package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchResult

interface LostDataSearchRepository {
    suspend fun searchLostData(
        criteria: LostDataSearchCriteria,
    ): Result<LostDataSearchResult, Error>
}
