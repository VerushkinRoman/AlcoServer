package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheCounts
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassRecord
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheProgress
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheStopReason
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.models.LogicalUser
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject
import ru.alcoserver.optimizer.feature_scan.domain.models.UserCalendarSummary
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository

/**
 * Фасад кэша: держит роли и делегирует им вызовы. Собственной логики, кроме
 * сборки сводок и удаления пользователя, не содержит.
 */
internal class ScanCacheRepositoryImpl(
    private val dataSource: ScanCacheDataSource,
) : ScanCacheRepository {
    private val mirror = CacheMirror(dataSource)
    private val projection = CacheProjection(dataSource)
    private val progressReader = CacheProgressReader(dataSource)
    private val reset = CacheReset(dataSource)

    override suspend fun saveDocument(path: String, payload: String, sizeBytes: Int): EmptyResult<Error> =
        mirror.saveDocument(path = path, payload = payload)

    override suspend fun saveDocumentMetadata(path: String, sizeBytes: Int): EmptyResult<Error> =
        mirror.saveMetadata(path = path, sizeBytes = sizeBytes)

    override suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error> =
        mirror.documentsUnder(prefix)

    override suspend fun deleteDocumentByPath(path: String): EmptyResult<Error> =
        mirror.deleteDocument(path)

    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> =
        mirror.deleteSubtree(path)

    override suspend fun projectDocument(path: String, payload: String): EmptyResult<Error> =
        projection.project(path = path, payload = payload)

    override suspend fun daysForUser(userId: String): Result<List<CachedDay>, Error> =
        dataSource.daysForUser(userId)

    override suspend fun userIdsWithDays(): Result<List<String>, Error> =
        dataSource.userIdsWithDays()

    override suspend fun summaries(): Result<List<UserCalendarSummary>, Error> {
        val userIds = when (val result = dataSource.userIdsWithDays()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        val summaries = mutableListOf<UserCalendarSummary>()
        for (userId in userIds) {
            val days = when (val result = dataSource.daysForUser(userId)) {
                is Result.Error -> return result
                is Result.Success -> result.data
            }
            val drinkDays = days.filter { !it.drinkType.isNullOrBlank() }
            summaries += UserCalendarSummary(
                userId = userId,
                totalDays = days.size,
                drinkDays = drinkDays.size,
                lastDrinkDay = drinkDays.maxOfOrNull { it.epochDay },
            )
        }
        return Result.Success(summaries)
    }

    override suspend fun dayRecordCount(): Result<Int, Error> = dataSource.dayCount()

    override suspend fun logicalUsers(): Result<List<LogicalUser>, Error> = dataSource.logicalUsers()

    override suspend fun registryUser(email: String): Result<CachedRegistryUser?, Error> =
        dataSource.registryUser(email)

    override suspend fun document(path: String): Result<CachedDocument?, Error> =
        dataSource.document(path)

    override suspend fun saveRegistryUser(user: CachedRegistryUser): EmptyResult<Error> =
        projection.saveRegistryUser(user)

    override suspend fun deleteRegistryUser(email: String): EmptyResult<Error> =
        dataSource.deleteRegistryUser(email)

    override suspend fun deleteUserData(
        userId: String,
        email: String?,
        uid: String?,
    ): EmptyResult<Error> {
        var failure: Error? = null

        fun collect(result: EmptyResult<Error>) {
            if (result is Result.Error && failure == null) failure = result.error
        }

        collect(dataSource.deleteDaysForUser(userId))
        collect(dataSource.deleteLogicalUser(userId))
        if (uid != null) {
            collect(dataSource.deleteDocumentSubtree("users/$uid"))
            collect(dataSource.deleteDocumentSubtree("anonymous_user/$uid"))
        }
        if (email != null) {
            collect(dataSource.deleteDocumentSubtree(email))
            collect(dataSource.deleteRegistryUser(email))
        }
        return failure?.let { Result.Error(it) } ?: EmptySuccessResult
    }

    override suspend fun progress(): Result<CacheProgress, Error> = progressReader.read()

    override suspend fun openPass(
        readsDay: Long,
        readsToday: Int,
        maxReads: Int,
    ): EmptyResult<Error> = dataSource.openPass(
        readsDay = readsDay,
        readsToday = readsToday,
        maxReads = maxReads,
    )

    override suspend fun currentPass(): Result<CachePassRecord?, Error> = dataSource.currentPass()

    override suspend fun markManifestReady(at: Long): EmptyResult<Error> =
        dataSource.markManifestReady(at)

    override suspend fun pausePass(): EmptyResult<Error> = dataSource.pausePass()

    override suspend fun resumePass(): EmptyResult<Error> = dataSource.resumePass()

    override suspend fun updateReads(readsUsed: Int, readsToday: Int): EmptyResult<Error> =
        dataSource.updateReads(readsUsed = readsUsed, readsToday = readsToday)

    override suspend fun finishPass(
        state: CachePassState,
        stopReason: CacheStopReason?,
        finishedAt: Long,
    ): EmptyResult<Error> = dataSource.finishPass(state = state, stopReason = stopReason, finishedAt = finishedAt)

    override suspend fun addManifestObject(manifestObject: ManifestObject): EmptyResult<Error> =
        dataSource.insertManifestObject(manifestObject)

    override suspend fun nextPending(limit: Int): Result<List<ManifestObject>, Error> =
        dataSource.nextPending(limit)

    override suspend fun nextFailed(limit: Int): Result<List<ManifestObject>, Error> =
        dataSource.nextFailed(limit)

    override suspend fun nextPendingCollection(): Result<ManifestObject?, Error> =
        dataSource.nextPendingCollection()

    override suspend fun markCollectionDone(path: String, at: Long): EmptyResult<Error> =
        dataSource.markCollectionDone(path = path, at = at)

    override suspend fun allObjectPaths(): Result<List<String>, Error> = dataSource.allObjectPaths()

    override suspend fun deleteObjects(paths: List<String>): EmptyResult<Error> =
        dataSource.deleteObjects(paths)

    override suspend fun purgePhantomObjects(): Result<Int, Error> {
        val paths = when (val result = dataSource.allObjectPaths()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        val phantoms = paths.filter(::isPhantomPath)
        if (phantoms.isEmpty()) return Result.Success(0)
        val deleted = dataSource.deleteObjects(phantoms)
        return if (deleted is Result.Error) Result.Error(deleted.error) else Result.Success(phantoms.size)
    }

    override suspend fun markDone(path: String, at: Long): EmptyResult<Error> =
        dataSource.markDone(path = path, at = at)

    override suspend fun markFailed(
        path: String,
        attempts: Int,
        error: String,
        at: Long,
    ): EmptyResult<Error> = dataSource.markFailed(path = path, attempts = attempts, error = error, at = at)

    override suspend fun resetFailedToPending(): EmptyResult<Error> = dataSource.resetFailedToPending()

    override suspend fun resetCollectionsToPending(): EmptyResult<Error> = dataSource.resetCollectionsToPending()

    override suspend fun markStaleCalendarsPending(olderThan: Long, limit: Int): EmptyResult<Error> =
        dataSource.markStaleCalendarsPending(olderThan = olderThan, limit = limit)

    override suspend fun markAllCalendarsPending(): EmptyResult<Error> =
        dataSource.markAllCalendarsPending()

    override suspend fun markAllDocumentsPending(): EmptyResult<Error> =
        dataSource.markAllDocumentsPending()

    override suspend fun counts(): Result<CacheCounts, Error> = dataSource.counts()

    override suspend fun resetCache(): EmptyResult<Error> = reset.reset()
}
