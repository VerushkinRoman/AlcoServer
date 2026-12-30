package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.models.DataDayData
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.domain.models.FoundCollection
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchResult
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import kotlinx.coroutines.withContext

/**
 * Поиск потерянных данных по локальному кэшу. Firestore не читается, лимит
 * чтений не расходуется; неполный кэш помечает результат.
 */
internal class LostDataSearchService(
    private val cache: ScanCacheRepository,
    private val dispatchers: Dispatchers,
) {
    private val matcher = LostDataMatcher()

    suspend fun searchLostData(
        criteria: LostDataSearchCriteria,
    ): Result<LostDataSearchResult, Error> = withContext(dispatchers.io) {
        try {
            val users = when (val result = cache.logicalUsers()) {
                is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                is Result.Success -> result.data
            }
            val filter = criteria.collectionFilter.trim()
            val candidates = if (filter.isEmpty()) {
                users
            } else {
                users.filter { user ->
                    user.id.contains(filter, ignoreCase = true) ||
                        user.email?.contains(filter, ignoreCase = true) == true
                }
            }

            val found = mutableListOf<FoundCollection>()
            for (user in candidates) {
                val days = cache.daysForUser(user.id).getOrNull() ?: continue
                val dates = days.preferredDaysByKey().mapValues { (_, day) ->
                    DataDayData(date = day.epochDay, drinkType = day.drinkType)
                }
                matcher.match(user.email ?: user.id, dates, criteria)?.let(found::add)
            }

            val progress = cache.progress().getOrNull()
            val partial = progress != null &&
                (progress.documentsDone < progress.documentsTotal || progress.hasFailures)

            Result.Success(
                LostDataSearchResult(
                    collections = found,
                    checkedCollections = candidates.size,
                    totalCollections = candidates.size,
                    stoppedByLimit = false,
                    cachePartial = partial,
                    cacheCoveragePercent = progress?.cachePercent ?: 0,
                ),
            )
        } catch (e: Exception) {
            AppLog.log("[LostSearch] FATAL ERROR: ${e.message}")
            AppLog.log(e.stackTraceToString())
            Result.Error(ScanError.FailedToReadDatabase)
        }
    }
}
