package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error

/**
 * Композитный источник SQLite-кэша. Состоит из узких контрактов, чтобы роли
 * зависели только от нужной им части, а реализация оставалась одной.
 */
interface ScanCacheDataSource :
    PassCacheDataSource,
    ManifestCacheDataSource,
    DocumentCacheDataSource,
    DayCacheDataSource,
    RegistryCacheDataSource,
    LogicalUserCacheDataSource {
    suspend fun resetAll(): EmptyResult<Error>
}
