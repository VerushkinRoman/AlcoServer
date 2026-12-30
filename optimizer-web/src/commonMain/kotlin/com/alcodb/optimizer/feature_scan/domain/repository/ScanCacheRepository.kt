package com.alcodb.optimizer.feature_scan.domain.repository

/**
 * Композитный контракт локального кэша. Потребители зависят от узкой части,
 * а фасад репозитория реализует все четыре роли.
 */
interface ScanCacheRepository :
    CacheMirrorRepository,
    CacheProjectionRepository,
    CacheProgressRepository,
    CacheResetRepository
