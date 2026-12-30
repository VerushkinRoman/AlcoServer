package ru.alcoserver.optimizer.feature_scan.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.DataError
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.db.Logical_user
import ru.alcoserver.optimizer.db.OptimizerDatabase
import ru.alcoserver.optimizer.db.Scan_object
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheCounts
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassRecord
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheStopReason
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.models.LogicalUser
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject
import kotlin.time.Clock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class ScanCacheDataSourceImpl(
    private val database: OptimizerDatabase,
    private val dispatchers: Dispatchers,
) : ScanCacheDataSource {

    private val dbMutex = Mutex()

    override suspend fun openPass(
        readsDay: Long,
        readsToday: Int,
        maxReads: Int,
    ): EmptyResult<Error> = write {
        database.scanPassQueries.openPass(
            startedAt = now(),
            readsDay = readsDay,
            readsToday = readsToday.toLong(),
            maxReads = maxReads.toLong(),
        )
    }

    override suspend fun currentPass(): Result<CachePassRecord?, Error> = read {
        database.scanPassQueries.currentPass().executeAsOneOrNull()?.let { pass ->
            CachePassRecord(
                status = pass.status,
                manifestAt = pass.manifest_at,
                finishedAt = pass.finished_at,
                readsUsed = pass.reads_used.toInt(),
                readsDay = pass.reads_day,
                readsToday = pass.reads_today.toInt(),
                stopReason = pass.stop_reason,
                maxReads = pass.max_reads.toInt(),
            )
        }
    }

    override suspend fun markManifestReady(at: Long): EmptyResult<Error> = write {
        database.scanPassQueries.markManifestReady(manifestAt = at)
    }

    override suspend fun markRunning(): EmptyResult<Error> = write {
        database.scanPassQueries.markRunning()
    }

    override suspend fun pausePass(): EmptyResult<Error> = write {
        database.scanPassQueries.pausePass()
    }

    override suspend fun resumePass(): EmptyResult<Error> = write {
        database.scanPassQueries.resumePass()
    }

    override suspend fun updateReads(readsUsed: Int, readsToday: Int): EmptyResult<Error> = write {
        database.scanPassQueries.updateReads(
            readsUsed = readsUsed.toLong(),
            readsToday = readsToday.toLong(),
        )
    }

    override suspend fun finishPass(
        state: CachePassState,
        stopReason: CacheStopReason?,
        finishedAt: Long,
    ): EmptyResult<Error> = write {
        database.scanPassQueries.finishPass(
            status = state.recordValue,
            finishedAt = finishedAt,
            stopReason = stopReason?.name,
        )
    }

    override suspend fun insertManifestObject(manifestObject: ManifestObject): EmptyResult<Error> =
        write {
            database.scanObjectQueries.insertObject(
                path = manifestObject.path,
                parent_path = manifestObject.parentPath,
                name = manifestObject.name,
                kind = manifestObject.kind,
                priority = manifestObject.priority.toLong(),
                updated_at = now(),
            )
        }

    override suspend fun nextPending(limit: Int): Result<List<ManifestObject>, Error> = read {
        database.scanObjectQueries.nextPending(limit.toLong())
            .executeAsList()
            .map(::toManifestObject)
    }

    override suspend fun nextFailed(limit: Int): Result<List<ManifestObject>, Error> = read {
        database.scanObjectQueries.nextFailed(limit.toLong())
            .executeAsList()
            .map(::toManifestObject)
    }

    override suspend fun nextPendingCollection(): Result<ManifestObject?, Error> = read {
        database.scanObjectQueries.nextPendingCollection()
            .executeAsOneOrNull()
            ?.let(::toManifestObject)
    }

    override suspend fun markCollectionDone(path: String, at: Long): EmptyResult<Error> = write {
        database.scanObjectQueries.markCollectionDone(updatedAt = at, path = path)
    }

    override suspend fun allObjectPaths(): Result<List<String>, Error> = read {
        database.scanObjectQueries.allObjectPaths().executeAsList()
    }

    override suspend fun deleteObjects(paths: List<String>): EmptyResult<Error> = write {
        for (path in paths) {
            database.scanObjectQueries.deleteObject(path)
        }
    }

    override suspend fun markDone(path: String, at: Long): EmptyResult<Error> = write {
        database.scanObjectQueries.markDone(updatedAt = at, path = path)
    }

    override suspend fun markFailed(
        path: String,
        attempts: Int,
        error: String,
        at: Long,
    ): EmptyResult<Error> = write {
        database.scanObjectQueries.markFailed(
            attempts = attempts.toLong(),
            error = error,
            updatedAt = at,
            path = path,
        )
    }

    override suspend fun resetFailedToPending(): EmptyResult<Error> = write {
        database.scanObjectQueries.resetFailedToPending()
    }

    override suspend fun resetCollectionsToPending(): EmptyResult<Error> = write {
        database.scanObjectQueries.resetCollectionsToPending(updatedAt = now())
    }

    override suspend fun markStaleCalendarsPending(olderThan: Long, limit: Int): EmptyResult<Error> = write {
        database.scanObjectQueries.markStaleCalendarsPending(threshold = olderThan, limit = limit.toLong())
    }

    override suspend fun markAllCalendarsPending(): EmptyResult<Error> = write {
        database.scanObjectQueries.markAllCalendarsPending()
    }

    override suspend fun markAllDocumentsPending(): EmptyResult<Error> = write {
        database.scanObjectQueries.markAllDocumentsPending()
    }

    override suspend fun counts(): Result<CacheCounts, Error> = read {
        val documents = database.scanObjectQueries.countDocuments().executeAsOne().toInt()
        val documentStatuses = database.scanObjectQueries.countByStatus()
            .executeAsList()
            .associate { it.status to it.count.toInt() }
        val calendars = database.scanObjectQueries.countCalendars().executeAsOne().toInt()
        val calendarStatuses = database.scanObjectQueries.countCalendarsByStatus()
            .executeAsList()
            .associate { it.status to it.count.toInt() }
        val objects = database.scanObjectQueries.countObjects().executeAsOne().toInt()
        val collections = database.scanObjectQueries.countCollections().executeAsOne().toInt()
        val collectionStatuses = database.scanObjectQueries.countCollectionsByStatus()
            .executeAsList()
            .associate { it.status to it.count.toInt() }
        CacheCounts(
            documentsTotal = documents,
            documentsDone = documentStatuses[STATUS_DONE] ?: 0,
            documentsFailed = documentStatuses[STATUS_FAILED] ?: 0,
            calendarsTotal = calendars,
            calendarsDone = calendarStatuses[STATUS_DONE] ?: 0,
            objectsTotal = objects,
            collectionsTotal = collections,
            collectionsDone = collectionStatuses[STATUS_DONE] ?: 0,
        )
    }

    override suspend fun upsertDocument(
        document: CachedDocument,
        sizeBytes: Int,
    ): EmptyResult<Error> = write {
        database.cachedDocumentQueries.upsertDocument(
            path = document.path,
            payload = document.payload,
            size_bytes = sizeBytes.toLong(),
            payload_skipped = if (document.payloadSkipped) 1L else 0L,
            cached_at = now(),
        )
    }

    override suspend fun document(path: String): Result<CachedDocument?, Error> = read {
        database.cachedDocumentQueries.documentByPath(path).executeAsOneOrNull()?.let { row ->
            CachedDocument(
                path = row.path,
                payload = row.payload,
                payloadSkipped = row.payload_skipped != 0L,
            )
        }
    }

    override suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error> = read {
        database.cachedDocumentQueries.documentsUnder(path = prefix)
            .executeAsList()
            .map { row ->
                CachedDocument(
                    path = row.path,
                    payload = row.payload,
                    payloadSkipped = row.payload_skipped != 0L,
                )
            }
    }

    override suspend fun deleteDocument(path: String): EmptyResult<Error> = write {
        database.cachedDocumentQueries.deleteDocumentByPath(path)
        database.cachedDayQueries.deleteDaysForDocument(documentPath = path)
    }

    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> = write {
        database.scanObjectQueries.deleteSubtree(path = path)
        database.cachedDocumentQueries.deleteDocumentsUnder(path = path)
        database.cachedDayQueries.deleteDaysUnder(documentPath = path)
        // Связанные логические пользователи и записи реестра удаляются вместе с поддеревом.
        val uid = path.substringAfter('/', "").takeIf { segment ->
            path.startsWith("users/") || path.startsWith("anonymous_user/")
        }?.takeIf { it.isNotBlank() && !it.contains('/') }
        if (uid != null) {
            database.logicalUserQueries.logicalUserByUid(uid).executeAsOneOrNull()?.id?.let { logicalUserId ->
                database.logicalUserQueries.deleteLogicalUser(logicalUserId)
            }
        }
        val email = when {
            path.startsWith("email_index/") -> path.substringAfter("email_index/")
            path.contains('@') && !path.contains('/') -> path
            else -> null
        }
        if (email != null) {
            database.logicalUserQueries.logicalUserByEmail(email).executeAsOneOrNull()?.let { logicalUser ->
                database.logicalUserQueries.deleteLogicalUser(logicalUser.id)
            }
            database.cachedRegistryUserQueries.deleteRegistryUser(email)
        }
    }

    override suspend fun deleteAllDocuments(): EmptyResult<Error> = write {
        database.cachedDocumentQueries.deleteAllDocuments()
    }

    override suspend fun upsertDay(day: CachedDay): EmptyResult<Error> = write {
        database.cachedDayQueries.insertDay(
            document_path = day.documentPath,
            logical_user_id = day.logicalUserId,
            day_key = day.dayKey,
            epoch_day = day.epochDay,
            drink_type = day.drinkType,
            drinking_place = day.drinkingPlace,
            source_priority = day.sourcePriority.toLong(),
        )
    }

    override suspend fun daysForUser(userId: String): Result<List<CachedDay>, Error> = read {
        database.cachedDayQueries.daysForUser(logicalUserId = userId)
            .executeAsList()
            .map { row ->
                CachedDay(
                    documentPath = row.document_path,
                    logicalUserId = row.logical_user_id,
                    dayKey = row.day_key,
                    epochDay = row.epoch_day,
                    drinkType = row.drink_type,
                    drinkingPlace = row.drinking_place,
                    sourcePriority = row.source_priority.toInt(),
                )
            }
    }

    override suspend fun userIdsWithDays(): Result<List<String>, Error> = read {
        database.cachedDayQueries.userIdsWithDays().executeAsList()
    }

    override suspend fun deleteDaysForDocument(documentPath: String): EmptyResult<Error> = write {
        database.cachedDayQueries.deleteDaysForDocument(documentPath = documentPath)
    }

    override suspend fun deleteDaysForUser(userId: String): EmptyResult<Error> = write {
        database.cachedDayQueries.deleteDaysForUser(logicalUserId = userId)
    }

    override suspend fun deleteAllDays(): EmptyResult<Error> = write {
        database.cachedDayQueries.deleteAllDays()
    }

    override suspend fun dayCount(): Result<Int, Error> = read {
        database.cachedDayQueries.countDays().executeAsOne().toInt()
    }

    override suspend fun upsertRegistryUser(user: CachedRegistryUser): EmptyResult<Error> = write {
        database.cachedRegistryUserQueries.upsertRegistryUser(
            email = user.email,
            uid = user.uid,
            nickname = user.nickname,
            locale = user.locale,
            token = user.token,
            donations = user.donations,
        )
    }

    override suspend fun registryUser(email: String): Result<CachedRegistryUser?, Error> = read {
        database.cachedRegistryUserQueries.registryUserByEmail(email)
            .executeAsOneOrNull()
            ?.let { row ->
                CachedRegistryUser(
                    email = row.email,
                    uid = row.uid,
                    nickname = row.nickname.orEmpty(),
                    locale = row.locale.orEmpty(),
                    token = row.token.orEmpty(),
                    donations = row.donations ?: 0.0,
                )
            }
    }

    override suspend fun setRegistryUid(email: String, uid: String): EmptyResult<Error> = write {
        database.cachedRegistryUserQueries.setRegistryUid(uid = uid, email = email)
    }

    override suspend fun deleteRegistryUser(email: String): EmptyResult<Error> = write {
        database.cachedRegistryUserQueries.deleteRegistryUser(email)
    }

    override suspend fun deleteAllRegistryUsers(): EmptyResult<Error> = write {
        database.cachedRegistryUserQueries.deleteAllRegistryUsers()
    }

    override suspend fun upsertLogicalUser(user: LogicalUser): EmptyResult<Error> = write {
        database.logicalUserQueries.upsertLogicalUser(
            id = user.id,
            uid = user.uid,
            email = user.email,
            is_anonymous = if (user.isAnonymous) 1L else 0L,
            has_legacy = if (user.hasLegacy) 1L else 0L,
            has_new = if (user.hasNew) 1L else 0L,
        )
    }

    override suspend fun logicalUsers(): Result<List<LogicalUser>, Error> = read {
        database.logicalUserQueries.allLogicalUsers()
            .executeAsList()
            .map(::toLogicalUser)
    }

    override suspend fun logicalUserByUid(uid: String): Result<LogicalUser?, Error> = read {
        database.logicalUserQueries.logicalUserByUid(uid).executeAsOneOrNull()?.let(::toLogicalUser)
    }

    override suspend fun attachEmailToUid(uid: String, email: String): EmptyResult<Error> = write {
        database.logicalUserQueries.attachEmailToUid(uid = uid, email = email)
    }

    override suspend fun deleteLogicalUser(id: String): EmptyResult<Error> = write {
        database.logicalUserQueries.deleteLogicalUser(id)
    }

    override suspend fun deleteAllLogicalUsers(): EmptyResult<Error> = write {
        database.logicalUserQueries.deleteAllLogicalUsers()
    }

    override suspend fun resetAll(): EmptyResult<Error> = write {
        database.transaction {
            database.scanPassQueries.deletePass()
            database.scanObjectQueries.deleteAllObjects()
            database.cachedDocumentQueries.deleteAllDocuments()
            database.cachedDayQueries.deleteAllDays()
            database.cachedRegistryUserQueries.deleteAllRegistryUsers()
            database.logicalUserQueries.deleteAllLogicalUsers()
        }
    }

    private fun toManifestObject(row: Scan_object): ManifestObject =
        ManifestObject(
            path = row.path,
            parentPath = row.parent_path,
            name = row.name,
            kind = row.kind,
            priority = row.priority.toInt(),
        )

    private fun toLogicalUser(row: Logical_user): LogicalUser =
        LogicalUser(
            id = row.id,
            uid = row.uid,
            email = row.email,
            isAnonymous = row.is_anonymous != 0L,
            hasLegacy = row.has_legacy != 0L,
            hasNew = row.has_new != 0L,
        )

    private suspend fun <T> read(block: () -> T): Result<T, Error> = withContext(dispatchers.io) {
        dbMutex.withLock {
            try {
                Result.Success(block())
            } catch (e: Exception) {
                AppLog.log("[Cache] read failed: ${e.message}")
                Result.Error(DataError.ReadError)
            }
        }
    }

    private suspend fun write(block: () -> Unit): EmptyResult<Error> = withContext(dispatchers.io) {
        dbMutex.withLock {
            try {
                block()
                EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Cache] write failed: ${e.message}")
                Result.Error(DataError.WriteError)
            }
        }
    }


    private fun now(): Long = Clock.System.now().toEpochMilliseconds()

    private companion object {
        const val STATUS_DONE = "done"
        const val STATUS_FAILED = "failed"
    }
}

internal val CachePassState.recordValue: String
    get() = when (this) {
        CachePassState.Idle -> "idle"
        CachePassState.Manifest -> "manifest"
        CachePassState.Running -> "running"
        CachePassState.Paused -> "paused"
        CachePassState.Complete -> "complete"
        CachePassState.CompleteWithErrors -> "complete_with_errors"
        CachePassState.Stopped -> "stopped"
    }
