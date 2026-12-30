package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSource

/**
 * Сбрасывает только локальные таблицы кэша. Удалённая база не затрагивается.
 */
internal class CacheReset(
    private val cache: ScanCacheDataSource,
) {
    suspend fun reset(): EmptyResult<Error> = cache.resetAll()
}
