package ru.alcoserver.optimizer.feature_scan.testing

import ru.alcoserver.optimizer.common.data.datasource.AuthUserRecord
import ru.alcoserver.optimizer.common.data.datasource.FirestoreDataSource
import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.data.datasource.FirestoreFieldDataSource
import ru.alcoserver.optimizer.common.data.datasource.LocalStorageDataSource
import ru.alcoserver.optimizer.common.data.models.CalendarData
import ru.alcoserver.optimizer.common.domain.utils.DataError
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.data.repository.isPhantomPath
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheCounts
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassRecord
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheProgress
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheStopReason
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.models.LogicalUser
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject
import ru.alcoserver.optimizer.feature_scan.domain.models.UserCalendarSummary
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers as CoroutineDispatchers

internal class TestDispatchers(
    dispatcher: CoroutineDispatcher = CoroutineDispatchers.Unconfined,
) : Dispatchers {
    override val main: CoroutineDispatcher = dispatcher
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val unconfined: CoroutineDispatcher = dispatcher
}

internal class TestScanCache : ScanCacheRepository {
    val manifest = mutableListOf<ManifestObject>()
    val pending = ArrayDeque<ManifestObject>()
    val failed = mutableListOf<ManifestObject>()
    val done = mutableSetOf<String>()
    val documents = mutableMapOf<String, CachedDocument>()
    val days = mutableListOf<CachedDay>()
    val logical = mutableListOf<LogicalUser>()
    val registry = mutableMapOf<String, CachedRegistryUser>()
    val deleteUserDataCalls = mutableListOf<Triple<String, String?, String?>>()
    var progressValue = CacheProgress()
    var resetCount = 0
    var allObjectPathsError: Error? = null
    var failDeleteSubtree: (String) -> Boolean = { false }
    val deleteSubtreeAttempts = mutableListOf<String>()
    val finishPassCalls = mutableListOf<CachePassState>()
    var pausePassCalls = 0
    var openPassError: Error? = null

    override suspend fun document(path: String): Result<CachedDocument?, Error> =
        Result.Success(documents[path])

    override suspend fun documentsUnder(prefix: String): Result<List<CachedDocument>, Error> =
        Result.Success(
            documents.values.filter { it.path == prefix || it.path.startsWith("$prefix/") },
        )

    override suspend fun saveDocument(path: String, payload: String, sizeBytes: Int): EmptyResult<Error> {
        documents[path] = CachedDocument(path, payload, false)
        return EmptySuccessResult
    }

    override suspend fun saveDocumentMetadata(path: String, sizeBytes: Int): EmptyResult<Error> {
        documents[path] = CachedDocument(path, null, true)
        return EmptySuccessResult
    }

    override suspend fun deleteDocumentByPath(path: String): EmptyResult<Error> {
        documents.remove(path)
        return EmptySuccessResult
    }

    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> {
        deleteSubtreeAttempts += path
        if (failDeleteSubtree(path)) return Result.Error(DataError.DeleteError)
        documents.keys.removeAll { it == path || it.startsWith("$path/") }
        days.removeAll { it.documentPath == path || it.documentPath.startsWith("$path/") }
        manifest.removeAll { it.path == path || it.path.startsWith("$path/") }
        pending.removeAll { it.path == path || it.path.startsWith("$path/") }
        failed.removeAll { it.path == path || it.path.startsWith("$path/") }
        done.removeAll { it == path || it.startsWith("$path/") }
        return EmptySuccessResult
    }

    override suspend fun projectDocument(path: String, payload: String): EmptyResult<Error> =
        EmptySuccessResult

    override suspend fun daysForUser(userId: String): Result<List<CachedDay>, Error> =
        Result.Success(days.filter { it.logicalUserId == userId })

    override suspend fun userIdsWithDays(): Result<List<String>, Error> =
        Result.Success(days.map { it.logicalUserId }.distinct())

    override suspend fun summaries(): Result<List<UserCalendarSummary>, Error> =
        Result.Success(emptyList())

    override suspend fun dayRecordCount(): Result<Int, Error> = Result.Success(days.size)

    override suspend fun logicalUsers(): Result<List<LogicalUser>, Error> =
        Result.Success(logical.toList())

    override suspend fun registryUser(email: String): Result<CachedRegistryUser?, Error> =
        Result.Success(registry[email])

    override suspend fun saveRegistryUser(user: CachedRegistryUser): EmptyResult<Error> {
        registry[user.email] = user
        return EmptySuccessResult
    }

    override suspend fun deleteRegistryUser(email: String): EmptyResult<Error> {
        registry.remove(email)
        return EmptySuccessResult
    }

    override suspend fun deleteUserData(userId: String, email: String?, uid: String?): EmptyResult<Error> {
        deleteUserDataCalls += Triple(userId, email, uid)
        days.removeAll { it.logicalUserId == userId }
        logical.removeAll { it.id == userId }
        documents.keys.removeAll { it == "users/$uid" || it == "anonymous_user/$uid" || it == email }
        return EmptySuccessResult
    }

    override suspend fun progress(): Result<CacheProgress, Error> =
        Result.Success(progressValue.copy(documentsDone = done.size, documentsFailed = failed.size))

    override suspend fun openPass(
        readsDay: Long,
        readsToday: Int,
        maxReads: Int,
    ): EmptyResult<Error> = openPassError?.let { Result.Error(it) } ?: EmptySuccessResult

    override suspend fun currentPass(): Result<CachePassRecord?, Error> = Result.Success(null)
    override suspend fun pausePass(): EmptyResult<Error> {
        pausePassCalls++
        return EmptySuccessResult
    }
    override suspend fun resumePass(): EmptyResult<Error> = EmptySuccessResult
    override suspend fun markManifestReady(at: Long): EmptyResult<Error> = EmptySuccessResult
    override suspend fun updateReads(readsUsed: Int, readsToday: Int): EmptyResult<Error> = EmptySuccessResult

    override suspend fun finishPass(
        state: CachePassState,
        stopReason: CacheStopReason?,
        finishedAt: Long,
    ): EmptyResult<Error> {
        finishPassCalls += state
        return EmptySuccessResult
    }

    override suspend fun addManifestObject(manifestObject: ManifestObject): EmptyResult<Error> {
        if (manifest.none { it.path == manifestObject.path }) {
            manifest += manifestObject
        }
        return EmptySuccessResult
    }

    override suspend fun nextPending(limit: Int): Result<List<ManifestObject>, Error> {
        val result = buildList {
            repeat(limit) { pending.removeFirstOrNull()?.let(::add) }
        }
        return Result.Success(result)
    }

    override suspend fun nextFailed(limit: Int): Result<List<ManifestObject>, Error> =
        Result.Success(failed.take(limit))

    override suspend fun nextPendingCollection(): Result<ManifestObject?, Error> =
        Result.Success(manifest.firstOrNull { it.kind == "collection" && it.path !in done })

    override suspend fun markCollectionDone(path: String, at: Long): EmptyResult<Error> {
        done += path
        return EmptySuccessResult
    }

    override suspend fun purgePhantomObjects(): Result<Int, Error> {
        val phantoms = manifest.filter { isPhantomPath(it.path) }
        manifest.removeAll(phantoms)
        return Result.Success(phantoms.size)
    }

    override suspend fun markDone(path: String, at: Long): EmptyResult<Error> {
        done += path
        pending.removeAll { it.path == path }
        return EmptySuccessResult
    }

    override suspend fun markFailed(path: String, attempts: Int, error: String, at: Long): EmptyResult<Error> {
        deleteDocumentFor(path)
        return EmptySuccessResult
    }

    private fun deleteDocumentFor(path: String) {
        pending.removeAll { it.path == path }
        if (failed.none { it.path == path }) {
            failed += ManifestObject(path, null, path.substringAfterLast('/'), "document", 3)
        }
    }

    override suspend fun resetFailedToPending(): EmptyResult<Error> {
        pending.addAll(failed)
        failed.clear()
        return EmptySuccessResult
    }

    override suspend fun allObjectPaths(): Result<List<String>, Error> =
        allObjectPathsError?.let { Result.Error(it) } ?: Result.Success(manifest.map { it.path })

    override suspend fun deleteObjects(paths: List<String>): EmptyResult<Error> {
        val removed = paths.toSet()
        manifest.removeAll { it.path in removed }
        pending.removeAll { it.path in removed }
        failed.removeAll { it.path in removed }
        done.removeAll(removed)
        return EmptySuccessResult
    }

    override suspend fun resetCollectionsToPending(): EmptyResult<Error> = EmptySuccessResult

    override suspend fun markStaleCalendarsPending(olderThan: Long, limit: Int): EmptyResult<Error> =
        EmptySuccessResult

    override suspend fun markAllCalendarsPending(): EmptyResult<Error> = EmptySuccessResult

    override suspend fun markAllDocumentsPending(): EmptyResult<Error> = EmptySuccessResult

    override suspend fun counts(): Result<CacheCounts, Error> = Result.Success(
        CacheCounts(
            documentsTotal = manifest.count { it.kind == "document" },
            documentsDone = done.size,
            documentsFailed = failed.size,
            calendarsTotal = 0,
            calendarsDone = 0,
            objectsTotal = manifest.size,
        ),
    )

    override suspend fun resetCache(): EmptyResult<Error> {
        resetCount++
        manifest.clear()
        pending.clear()
        failed.clear()
        done.clear()
        documents.clear()
        days.clear()
        logical.clear()
        registry.clear()
        return EmptySuccessResult
    }
}

internal data class MergeCall(val collection: String, val document: String, val data: Map<String, Any?>)

internal class TestFirestore : FirestoreDocumentDataSource, FirestoreFieldDataSource {
    var failSubtreeFor: String? = null
    var listCollectionsError: Error? = null
    var listCollectionsStarted: CompletableDeferred<Unit>? = null
    var listCollectionsBlock: CompletableDeferred<Unit>? = null
    var collections: List<String> = emptyList()
    var documentsByPath: Map<String, List<String>> = emptyMap()
    var listDocumentsError: Error? = null
    var subcollectionsByPath: Map<String, List<String>> = emptyMap()
    var payloads: Map<String, Map<String, Any>> = emptyMap()
    var readError: Error? = null
    var failReads = 0
    var reads = 0
    var payloadReads = 0
    val mergeCalls = mutableListOf<MergeCall>()
    val deletedSubtrees = mutableListOf<String>()
    val deletedFields = mutableListOf<Pair<String, String>>()

    override suspend fun listCollections(): Result<List<String>, Error> {
        listCollectionsStarted?.complete(Unit)
        listCollectionsBlock?.await()
        return listCollectionsError?.let { Result.Error(it) } ?: Result.Success(collections)
    }
    override suspend fun listDocumentsByPath(collectionPath: String): Result<List<String>, Error> =
        listDocumentsError?.let { Result.Error(it) } ?: Result.Success(documentsByPath[collectionPath].orEmpty())
    override suspend fun listSubcollections(documentPath: String): Result<List<String>, Error> =
        Result.Success(subcollectionsByPath[documentPath].orEmpty())
    override suspend fun getDocumentByPath(path: String): Result<Map<String, Any>?, Error> {
        payloadReads++
        if (failReads > 0) {
            failReads--
            return Result.Error(readError ?: DataError.ReadError)
        }
        return Result.Success(payloads[path])
    }
    override suspend fun deleteDocumentByPath(path: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> {
        deletedSubtrees += path
        return if (failSubtreeFor != null && path.endsWith("/${failSubtreeFor}")) {
            Result.Error(DataError.DeleteError)
        } else {
            EmptySuccessResult
        }
    }
    override suspend fun listDocuments(collection: String): Result<List<String>, Error> =
        listDocumentsByPath(collection)
    override suspend fun getDocument(collection: String, document: String): Result<Map<String, Any>?, Error> =
        getDocumentByPath("$collection/$document")
    override suspend fun deleteDocument(collection: String, document: String): EmptyResult<Error> =
        deleteDocumentByPath("$collection/$document")
    override suspend fun deleteCollectionRecursive(collection: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun setDocumentMerge(
        collection: String,
        document: String,
        data: Map<String, Any?>,
    ): EmptyResult<Error> {
        mergeCalls += MergeCall(collection, document, data)
        return EmptySuccessResult
    }
    override suspend fun deleteField(path: String, field: String): EmptyResult<Error> {
        deletedFields += path to field
        return EmptySuccessResult
    }
    override fun initialize(firebaseConfigPath: String): EmptyResult<Error> = EmptySuccessResult
    override fun isInitialized(): Boolean = true
    override fun getReadCount(): Long = payloadReads.toLong()
    override fun resetReadCount() = Unit
}

internal class TestFirestoreDataSource(
    val delegate: TestFirestore = TestFirestore(),
) : FirestoreDataSource,
    FirestoreDocumentDataSource by delegate,
    FirestoreFieldDataSource by delegate {
    override suspend fun deleteAuthUser(uid: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun listAllAuthUsers(): Result<List<String>, Error> = Result.Success(emptyList())
    override suspend fun listAllAuthUserRecords(): Result<List<AuthUserRecord>, Error> = Result.Success(emptyList())
    override suspend fun getRegistryEmails(): Result<List<String>, Error> = Result.Success(emptyList())
    override suspend fun getRegistryUserData(email: String): Result<Map<String, Any>?, Error> = Result.Success(null)
    override suspend fun setRegistryUserData(email: String, data: Map<String, Any?>): EmptyResult<Error> =
        EmptySuccessResult
    override suspend fun deleteRegistryEmail(email: String): EmptyResult<Error> = EmptySuccessResult
}

internal class TestLocalStorageDataSource : LocalStorageDataSource {
    var lastScanDate = 0L
    var readsUsedToday = 0
    var cleared = false

    override fun getLastScanDate(): Result<Long, Error> = Result.Success(lastScanDate)
    override fun setLastScanDate(date: Long): EmptyResult<Error> {
        lastScanDate = date
        return EmptySuccessResult
    }
    override fun getReadsUsedToday(): Result<Int, Error> = Result.Success(readsUsedToday)
    override fun setReadsUsedToday(count: Int): EmptyResult<Error> {
        readsUsedToday = count
        return EmptySuccessResult
    }
    override fun clearProgress(): EmptyResult<Error> {
        cleared = true
        return EmptySuccessResult
    }
}

internal class TestScanDataSource : ScanDataSource {
    val restoredDates = mutableListOf<Pair<String, Map<String, Any?>>>()
    val restoredRegistry = mutableListOf<Pair<String, Map<String, Any?>>>()
    val deletedCollections = mutableListOf<String>()
    var failRestoreRegistry = false
    var collections: List<String> = emptyList()
    var registryIds: List<String> = emptyList()
    var authEmails: List<String> = emptyList()
    var collectionDocuments: Map<String, List<String>> = emptyMap()
    var registryUserData: Map<String, Map<String, Any>?> = emptyMap()

    override suspend fun getAllCollections(): Result<List<String>, Error> = Result.Success(collections)
    override suspend fun listCollectionDocumentIds(collection: String): Result<List<String>, Error> =
        Result.Success(collectionDocuments[collection].orEmpty())
    override suspend fun getUserDates(userId: String): Result<CalendarData, Error> = Result.Success(emptyMap())
    override suspend fun deleteUserCollection(userId: String): EmptyResult<Error> {
        deletedCollections += userId
        return EmptySuccessResult
    }
    override suspend fun removeUserFromGlobalRegistry(userEmail: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun deleteAuthUser(userId: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> = EmptySuccessResult
    override suspend fun restoreUserDates(userId: String, dates: Map<String, Any?>): EmptyResult<Error> {
        restoredDates += userId to dates
        return EmptySuccessResult
    }
    override suspend fun restoreUserRegistryData(email: String, data: Map<String, Any?>): EmptyResult<Error> {
        restoredRegistry += email to data
        if (failRestoreRegistry) return Result.Error(DataError.WriteError)
        return EmptySuccessResult
    }
    override suspend fun getRegistryUserIds(): Result<List<String>, Error> = Result.Success(registryIds)
    override suspend fun getRegistryUserData(email: String): Result<Map<String, Any>?, Error> =
        Result.Success(registryUserData[email])
    override suspend fun listAllAuthUsers(): Result<List<String>, Error> = Result.Success(authEmails)
    override suspend fun listAllAuthUserRecords(): Result<List<AuthUserRecord>, Error> =
        Result.Success(authEmails.map { AuthUserRecord(uid = it, email = it) })
    override fun getReadCount(): Long = 0
}
