package ru.alcoserver.optimizer.feature_scan.domain.models

/**
 * Состояние прохода наполнения локального кэша.
 */
enum class CachePassState {
    Idle,
    Manifest,
    Running,
    Paused,
    Complete,
    CompleteWithErrors,
    Stopped,
}

/**
 * Причина остановки прохода. [SuspectedLimit] выставляется по серии ошибок чтения,
 * когда точная ошибка квоты не пришла.
 */
enum class CacheStopReason {
    DailyLimit,
    SuspectedLimit,
    PermissionDenied,
    ServiceUnavailable,
    UserStopped,
}

data class CacheProgress(
    val documentsTotal: Int = 0,
    val documentsDone: Int = 0,
    val documentsFailed: Int = 0,
    val calendarsTotal: Int = 0,
    val calendarsDone: Int = 0,
    val usersCount: Int = 0,
    val dayRecordsCount: Int = 0,
    val objectsFound: Int = 0,
    val collectionsTotal: Int = 0,
    val collectionsDone: Int = 0,
    val readsUsed: Int = 0,
    val maxReads: Int = 0,
    val lastFullPassAt: Long = 0L,
    val state: CachePassState = CachePassState.Idle,
    val stopReason: CacheStopReason? = null,
    val isManifestPhase: Boolean = false,
) {
    val cachePercent: Int get() = percentOf(documentsDone, documentsTotal)
    val calendarsPercent: Int get() = percentOf(calendarsDone, calendarsTotal)
    val hasFailures: Boolean get() = documentsFailed > 0
    val isPaused: Boolean get() = state == CachePassState.Paused
}

private fun percentOf(done: Int, total: Int): Int =
    if (total <= 0) 0 else (done.toLong() * 100 / total).toInt()

data class CachePassRecord(
    val status: String,
    val manifestAt: Long?,
    val finishedAt: Long?,
    val readsUsed: Int,
    val readsDay: Long,
    val readsToday: Int,
    val stopReason: String?,
    val maxReads: Int,
)

data class CacheCounts(
    val documentsTotal: Int = 0,
    val documentsDone: Int = 0,
    val documentsFailed: Int = 0,
    val calendarsTotal: Int = 0,
    val calendarsDone: Int = 0,
    val objectsTotal: Int = 0,
    val collectionsTotal: Int = 0,
    val collectionsDone: Int = 0,
)

/**
 * Элемент манифеста. [kind] — `document` или `collection`, [priority] задаёт порядок загрузки.
 */
data class ManifestObject(
    val path: String,
    val parentPath: String?,
    val name: String,
    val kind: String,
    val priority: Int,
)

data class CachedDocument(
    val path: String,
    val payload: String?,
    val payloadSkipped: Boolean,
)

data class CachedDay(
    val documentPath: String,
    val logicalUserId: String,
    val dayKey: String,
    val epochDay: Long,
    val drinkType: String?,
    val drinkingPlace: String?,
    val sourcePriority: Int,
)

data class LogicalUser(
    val id: String,
    val uid: String?,
    val email: String?,
    val isAnonymous: Boolean,
    val hasLegacy: Boolean,
    val hasNew: Boolean,
)

data class CachedRegistryUser(
    val email: String,
    val uid: String?,
    val nickname: String,
    val locale: String,
    val token: String,
    val donations: Double,
)

data class UserCalendarSummary(
    val userId: String,
    val totalDays: Int,
    val drinkDays: Int,
    val lastDrinkDay: Long?,
)
