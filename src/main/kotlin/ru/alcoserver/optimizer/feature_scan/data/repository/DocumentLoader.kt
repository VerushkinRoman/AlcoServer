package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.domain.utils.DataError
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal enum class LoadStop {
    Completed,
    CompletedWithErrors,
    LimitReached,
    SuspectedLimit,
    PermissionDenied,
    Unavailable,
    UserStopped,
    Paused,
}

internal data class LoadResult(
    val readsUsed: Int,
    val failed: Int,
    val stop: LoadStop,
)

/**
 * Загружает документы манифеста в локальный кэш.
 *
 * Порядок: три попытки на документ, затем статус `failed`. Пропущенные не входят
 * в процент, а когда очередь опустела — проходятся повторно. Пять пропусков подряд
 * или ошибка квоты, доступности, прав либо аутентификации останавливают загрузку.
 */
internal class DocumentLoader(
    private val firestore: FirestoreDocumentDataSource,
    private val cache: ScanCacheRepository,
    private val dispatchers: Dispatchers,
) {
    suspend fun load(
        readsUsed: Int,
        maxReads: Int,
        control: PassControl,
        onProgress: suspend (Int) -> Unit = {},
    ): LoadResult = load(
        reads = ScanReadCounter(initialReads = readsUsed, maxReads = maxReads),
        control = control,
        onProgress = onProgress,
    )

    suspend fun load(
        reads: ScanReadCounter,
        control: PassControl,
        onProgress: suspend (Int) -> Unit = {},
    ): LoadResult = withContext(dispatchers.io) {
        var consecutiveFailures = 0
        var retriedFailed = false

        while (true) {
            when (control.state) {
                PassControlState.StopRequested ->
                    return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.UserStopped)
                PassControlState.PauseRequested ->
                    return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.Paused)
                PassControlState.Running -> Unit
            }
            val pending = when (val result = cache.nextPending(limit = 1)) {
                is Result.Error -> return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.CompletedWithErrors)
                is Result.Success -> result.data
            }
            if (pending.isEmpty()) {
                if (!retriedFailed && hasFailedDocuments()) {
                    cache.resetFailedToPending()
                    retriedFailed = true
                    continue
                }
                val failed = failedCount()
                val stop = if (failed > 0) LoadStop.CompletedWithErrors else LoadStop.Completed
                return@withContext LoadResult(reads.readsUsed, failed, stop)
            }

            val item = pending.first()
            var payload: Map<String, Any>? = null
            var failure: Error? = null

            for (attempt in 1..MAX_ATTEMPTS) {
                if (!reads.tryConsume()) {
                    return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.LimitReached)
                }
                when (val read = firestore.getDocumentByPath(item.path)) {
                    is Result.Success -> {
                        payload = read.data
                        failure = null
                        break
                    }

                    is Result.Error -> {
                        failure = read.error
                        when (read.error) {
                            DataError.QuotaExceeded ->
                                return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.SuspectedLimit)

                            DataError.PermissionDenied ->
                                return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.PermissionDenied)

                            DataError.Unavailable ->
                                return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.Unavailable)

                            else -> Unit
                        }
                        if (attempt < MAX_ATTEMPTS) {
                            delay(RETRY_DELAYS_MS[attempt - 1])
                        }
                    }
                }
            }

            val now = Clock.System.now().toEpochMilliseconds()
            if (failure == null) {
                saveDocument(item, payload)
                cache.markDone(path = item.path, at = now)
                consecutiveFailures = 0
            } else {
                cache.markFailed(
                    path = item.path,
                    attempts = MAX_ATTEMPTS,
                    error = failure.toString(),
                    at = now,
                )
                consecutiveFailures++
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    return@withContext LoadResult(reads.readsUsed, failedCount(), LoadStop.SuspectedLimit)
                }
            }
            onProgress(reads.readsUsed)
        }
        @Suppress("UNREACHABLE_CODE")
        LoadResult(reads.readsUsed, 0, LoadStop.Completed)
    }

    private suspend fun saveDocument(item: ManifestObject, payload: Map<String, Any>?) {
        val json = payload.toJsonText()
        if (isMetadataOnly(item.path)) {
            cache.saveDocumentMetadata(path = item.path, sizeBytes = json.length)
            return
        }
        cache.saveDocument(path = item.path, payload = json, sizeBytes = json.length)
        cache.projectDocument(path = item.path, payload = json)
    }

    private suspend fun failedCount(): Int =
        when (val result = cache.counts()) {
            is Result.Error -> 0
            is Result.Success -> result.data.documentsFailed
        }

    private suspend fun hasFailedDocuments(): Boolean =
        when (val result = cache.nextFailed(limit = 1)) {
            is Result.Error -> false
            is Result.Success -> result.data.isNotEmpty()
        }

    private fun isMetadataOnly(path: String): Boolean =
        path.startsWith("Avatars/") ||
            path.startsWith("AvatarLarge/") ||
            path.contains("/legacySync/") ||
            path.contains("/legacySyncParts/") ||
            path == "legacySync/data"

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val MAX_CONSECUTIVE_FAILURES = 5
        val RETRY_DELAYS_MS = longArrayOf(200L, 500L, 1_200L)
    }
}
