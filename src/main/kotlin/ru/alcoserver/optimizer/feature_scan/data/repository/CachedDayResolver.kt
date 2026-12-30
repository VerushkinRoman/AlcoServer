package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay

/**
 * Оставляет по одной записи на ключ дня, выбирая схему с большим приоритетом.
 */
internal fun List<CachedDay>.preferredDaysByKey(): Map<String, CachedDay> =
    groupBy { it.dayKey }.mapValues { (_, rows) ->
        rows.reduce { best, next -> if (next.sourcePriority > best.sourcePriority) next else best }
    }
