package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import kotlin.time.Clock
import kotlinx.coroutines.withContext

internal enum class WalkOutcome {
    Complete,
    Stopped,
    Paused,
    LimitReached,
}

internal data class ManifestWalkProgress(
    val currentPath: String,
    val collectionsProcessed: Int,
    val collectionsTotal: Int,
    val objectsFound: Int,
    val calendarsFound: Int,
)

/**
 * Строит манифест нужной части базы: легаси-коллекции и их календари,
 * календари `users`/`anonymous_user`, а также `email_index`.
 * Обход идёт очередью объектов-коллекций в локальной базе, поэтому его можно
 * остановить, поставить на паузу и продолжить с того же места. Payload
 * документов не читается, но каждое перечисление структуры учитывается
 * в общем счётчике чтений и ограничено дневным лимитом.
 */
internal class ManifestBuilder(
    private val firestore: FirestoreDocumentDataSource,
    private val cache: ScanCacheRepository,
    private val dispatchers: Dispatchers,
) {
    suspend fun walk(
        control: PassControl,
        onProgress: suspend (ManifestWalkProgress) -> Unit = {},
    ): Result<WalkOutcome, Error> =
        walk(control, ScanReadCounter(initialReads = 0, maxReads = Int.MAX_VALUE), onProgress)

    suspend fun walk(
        control: PassControl,
        reads: ScanReadCounter,
        onProgress: suspend (ManifestWalkProgress) -> Unit = {},
    ): Result<WalkOutcome, Error> =
        withContext(dispatchers.io) {
            val rootsResult = countedRead(reads) { firestore.listCollections() }
                ?: return@withContext Result.Success(WalkOutcome.LimitReached)
            val roots = when (rootsResult) {
                is Result.Error -> {
                    AppLog.log("[Manifest] listCollections failed: ${rootsResult.error}")
                    return@withContext rootsResult
                }
                is Result.Success -> rootsResult.data
            }
            val wantedRoots = roots.filter(ManifestPaths::isWantedRoot)
            AppLog.log("[Manifest] roots: ${roots.size}, wanted: ${wantedRoots.size}")

            // Сверка с локальным кэшем: удаляем мёртвые объекты и корни, которых больше нет.
            val cachedPaths: List<String>? = cachedPathsOrNull("roots")
            if (cachedPaths != null) {
                val pruned = pruneDead(cachedPaths)
                if (pruned is Result.Error) return@withContext pruned
                val cachedRoots = cachedPaths.filter { path: String ->
                    !path.contains('/') && ManifestPaths.isWantedRoot(path)
                }
                for (cachedRoot in cachedRoots) {
                    if (cachedRoot !in wantedRoots) {
                        AppLog.log("[Manifest] removing stale root: $cachedRoot")
                        deleteStale(subtree = cachedRoot, label = "root")
                    }
                }
            }

            for (root in wantedRoots) {
                val inserted = cache.addManifestObject(
                    ManifestObject(
                        path = root,
                        parentPath = null,
                        name = root,
                        kind = KIND_COLLECTION,
                        priority = PRIORITY_COLLECTION,
                    ),
                )
                if (inserted is Result.Error) return@withContext inserted
            }
            reportProgress("", onProgress)

            while (true) {
                when (control.state) {
                    PassControlState.StopRequested -> return@withContext Result.Success(WalkOutcome.Stopped)
                    PassControlState.PauseRequested -> return@withContext Result.Success(WalkOutcome.Paused)
                    PassControlState.Running -> Unit
                }
                val next = when (val result = cache.nextPendingCollection()) {
                    is Result.Error -> return@withContext result
                    is Result.Success -> result.data
                } ?: break
                reportProgress(next.path, onProgress)
                when (val processed = processCollection(next, reads)) {
                    is Result.Error -> {
                        AppLog.log("[Manifest] collection '${next.path}' failed: ${processed.error}")
                        return@withContext processed
                    }
                    is Result.Success -> if (processed.data == WalkOutcome.LimitReached) {
                        return@withContext Result.Success(WalkOutcome.LimitReached)
                    }
                }
                reportProgress(next.path, onProgress)
            }

            val ready = cache.markManifestReady(Clock.System.now().toEpochMilliseconds())
            if (ready is Result.Error) {
                return@withContext ready
            }
            Result.Success(WalkOutcome.Complete)
        }

    private suspend fun reportProgress(
        currentPath: String,
        onProgress: suspend (ManifestWalkProgress) -> Unit,
    ) {
        val counts = when (val result = cache.counts()) {
            is Result.Error -> return
            is Result.Success -> result.data
        }
        onProgress(
            ManifestWalkProgress(
                currentPath = currentPath,
                collectionsProcessed = counts.collectionsDone,
                collectionsTotal = counts.collectionsTotal,
                objectsFound = counts.objectsTotal,
                calendarsFound = counts.calendarsTotal,
            ),
        )
    }

    /** Удаляет из манифеста мёртвые объекты, не входящие в отбор. */
    suspend fun pruneDeadObjects(): EmptyResult<Error> = withContext(dispatchers.io) {
        val paths = when (val result = cache.allObjectPaths()) {
            is Result.Error -> return@withContext result
            is Result.Success -> result.data
        }
        pruneDead(paths)
    }

    private suspend fun pruneDead(paths: List<String>): EmptyResult<Error> {
        val dead = paths.filterNot(ManifestPaths::isWantedPath)
        if (dead.isEmpty()) return EmptySuccessResult
        AppLog.log("[Manifest] pruning dead objects: ${dead.size}")
        return cache.deleteObjects(dead)
    }

    private suspend fun processCollection(
        collection: ManifestObject,
        reads: ScanReadCounter,
    ): Result<WalkOutcome, Error> {
        val documentsResult = countedRead(reads) { firestore.listDocumentsByPath(collection.path) }
            ?: return Result.Success(WalkOutcome.LimitReached)
        val documents = when (documentsResult) {
            is Result.Error -> return documentsResult
            is Result.Success -> documentsResult.data
        }
        val cachedPaths = cachedPathsOrNull(collection.path)
        val processed = when {
            collection.path == ManifestPaths.COLLECTION_USERS ||
                collection.path == ManifestPaths.COLLECTION_ANONYMOUS ->
                processUserRoot(collection.path, documents, reads, cachedPaths)

            collection.path == ManifestPaths.COLLECTION_EMAIL_INDEX ->
                addDocuments(collection.path, documents, PRIORITY_REGISTRY, cachedPaths)

            else -> addDocuments(
                collectionPath = collection.path,
                documents = documents.filter { it == ManifestPaths.DOCUMENT_DATES },
                priority = PRIORITY_CALENDAR,
                cachedPaths = cachedPaths,
            )
        }
        if (processed is Result.Error) return processed
        if ((processed as Result.Success).data == WalkOutcome.LimitReached) return processed
        val done = cache.markCollectionDone(
            path = collection.path,
            at = Clock.System.now().toEpochMilliseconds(),
        )
        return when (done) {
            is Result.Error -> done
            is Result.Success -> Result.Success(WalkOutcome.Complete)
        }
    }

    private suspend fun addDocuments(
        collectionPath: String,
        documents: List<String>,
        priority: Int,
        cachedPaths: List<String>?,
    ): Result<WalkOutcome, Error> {
        val wanted = documents.map { document -> "$collectionPath/$document" }.toSet()
        if (cachedPaths != null) {
            reconcileDirectChildren(collectionPath, wanted, cachedPaths)
        }
        for (documentPath in wanted) {
            val added = cache.addManifestObject(
                ManifestObject(
                    path = documentPath,
                    parentPath = collectionPath,
                    name = documentPath.substringAfterLast('/'),
                    kind = KIND_DOCUMENT,
                    priority = priority,
                ),
            )
            if (added is Result.Error) return added
        }
        return Result.Success(WalkOutcome.Complete)
    }

    private suspend fun processUserRoot(
        rootPath: String,
        uids: List<String>,
        reads: ScanReadCounter,
        cachedPaths: List<String>?,
    ): Result<WalkOutcome, Error> {
        if (cachedPaths != null) {
            val rootPrefix = "$rootPath/"
            val cachedUids = cachedPaths
                .filter { it.startsWith(rootPrefix) }
                .map { it.removePrefix(rootPrefix).substringBefore('/') }
                .filter { it.isNotBlank() }
                .distinct()
            for (staleUid in cachedUids) {
                if (staleUid !in uids) {
                    AppLog.log("[Manifest] removing stale user: $rootPath/$staleUid")
                    deleteStale(subtree = "$rootPath/$staleUid", label = "user")
                }
            }
        }

        for (uid in uids) {
            val userPath = "$rootPath/$uid"
            val subcollectionsResult = countedRead(reads) { firestore.listSubcollections(userPath) }
                ?: return Result.Success(WalkOutcome.LimitReached)
            val subcollections = when (subcollectionsResult) {
                is Result.Error -> return subcollectionsResult
                is Result.Success -> subcollectionsResult.data
            }
            val wantedSubs = subcollections
                .filter { sub -> sub == "$userPath/${ManifestPaths.SUBCOLLECTION_DATA}" }
                .toSet()
            if (cachedPaths != null) {
                val prefix = "$userPath/"
                val existingSubs = cachedPaths.filter { path: String ->
                    path.startsWith(prefix) && !path.substring(prefix.length).contains('/')
                }
                for (existingSub in existingSubs) {
                    if (existingSub !in wantedSubs) {
                        AppLog.log("[Manifest] removing stale subcollection: $existingSub")
                        deleteStale(subtree = existingSub, label = "subcollection")
                    }
                }
            }
            for (subcollectionPath in wantedSubs) {
                val added = cache.addManifestObject(
                    ManifestObject(
                        path = subcollectionPath,
                        parentPath = userPath,
                        name = subcollectionPath.substringAfterLast('/'),
                        kind = KIND_COLLECTION,
                        priority = PRIORITY_COLLECTION,
                    ),
                )
                if (added is Result.Error) return added
            }
        }
        return Result.Success(WalkOutcome.Complete)
    }

    private suspend fun reconcileDirectChildren(
        collectionPath: String,
        wanted: Set<String>,
        cachedPaths: List<String>,
    ) {
        val prefix = "$collectionPath/"
        val existing = cachedPaths.filter { path: String ->
            path.startsWith(prefix) && !path.substring(prefix.length).contains('/')
        }
        for (child in existing) {
            if (child !in wanted) {
                AppLog.log("[Manifest] removing stale child: $child")
                deleteStale(subtree = child, label = "child")
            }
        }
    }

    /**
     * Единственная точка чтения из Firebase в манифесте: каждое обращение
     * сначала увеличивает счётчик прохода и проверяет лимит. `null` — лимит исчерпан.
     */
    private suspend fun <T> countedRead(
        reads: ScanReadCounter,
        call: suspend () -> Result<T, Error>,
    ): Result<T, Error>? {
        if (!reads.tryConsume()) return null
        return call()
    }

    private suspend fun cachedPathsOrNull(label: String): List<String>? =
        when (val cached = cache.allObjectPaths()) {
            is Result.Error -> {
                AppLog.log("[Manifest] skip reconcile for '$label': ${cached.error}")
                null
            }
            is Result.Success -> cached.data
        }

    private suspend fun deleteStale(subtree: String, label: String) {
        when (val result = cache.deleteDocumentSubtree(subtree)) {
            is Result.Error -> AppLog.log("[Manifest] failed to remove stale $label '$subtree': ${result.error}")
            is Result.Success -> Unit
        }
    }

    private companion object {
        const val KIND_COLLECTION = "collection"
        const val KIND_DOCUMENT = "document"
        const val PRIORITY_CALENDAR = 0
        const val PRIORITY_REGISTRY = 1
        const val PRIORITY_COLLECTION = 10
    }
}
