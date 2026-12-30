package ru.alcoserver.optimizer.feature_scan.domain.repository

/**
 * Композитный контракт прогресса кэша: жизненный цикл прохода и операции
 * манифеста. Потребители зависят от нужной им узкой части.
 */
interface CacheProgressRepository :
    CachePassRepository,
    CacheManifestRepository
