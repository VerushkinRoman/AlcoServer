package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.models.DataDayData
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository

/**
 * Считает неактивных пользователей по локальному кэшу без обращения к Firestore.
 */
internal class InactiveUserReader(
    private val cache: ScanCacheRepository,
    private val detector: InactiveUserDetector,
) {
    suspend fun read(): Result<List<InactiveUser>, Error> {
        val users = when (val result = cache.logicalUsers()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        val inactive = mutableListOf<InactiveUser>()
        for (user in users) {
            val days = when (val result = cache.daysForUser(user.id)) {
                is Result.Error -> continue
                is Result.Success -> result.data
            }
            val dates = days.preferredDaysByKey().mapValues { (_, day) ->
                DataDayData(date = day.epochDay, drinkType = day.drinkType)
            }
            val detected = detector.detect(
                collectionId = user.email ?: user.id,
                dates = dates,
                isAnonymous = user.isAnonymous,
            ) ?: continue
            inactive += detected
        }
        return Result.Success(inactive)
    }
}
