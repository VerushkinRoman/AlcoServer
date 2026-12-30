package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.FirestoreDataSource
import ru.alcoserver.optimizer.common.data.datasource.LocalStorageDataSource
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.BackupEntry
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.CacheProgress
import ru.alcoserver.optimizer.feature_scan.domain.models.DeleteAllResult
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import ru.alcoserver.optimizer.feature_scan.domain.models.LostDataSearchResult
import ru.alcoserver.optimizer.feature_scan.domain.models.OrphanedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanProgressState
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.DEFAULT_MAX_READS
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Фасад фичи сканирования: держит роли и делегирует им вызовы.
 * Собственной логики не содержит.
 */
internal class ScanRepositoryImpl(
    scanDataSource: ScanDataSource,
    firestoreDataSource: FirestoreDataSource,
    localStorageDataSource: LocalStorageDataSource,
    private val cacheRepository: ScanCacheRepository,
    dispatchers: Dispatchers,
    private val manifest: ManifestBuilder,
    loader: DocumentLoader,
) : ScanRepository {
    private val state = ScanStateStore()
    private val manifestPruneMutex = Mutex()
    private var manifestPruned = false
    private val backups = BackupService(
        scanDataSource = scanDataSource,
        firestore = firestoreDataSource,
        cache = cacheRepository,
        projection = cacheRepository,
        dispatchers = dispatchers,
        json = state.json,
    )
    private val collections = CollectionsProvider(scanDataSource)
    private val inactiveReader = InactiveUserReader(cache = cacheRepository, detector = InactiveUserDetector())
    private val runner = ScanRunner(
        cache = cacheRepository,
        manifest = manifest,
        loader = loader,
        firestoreDataSource = firestoreDataSource,
        localStorageDataSource = localStorageDataSource,
        dispatchers = dispatchers,
        state = state,
        inactiveReader = inactiveReader,
    )
    private val deletion = UserDeletionService(
        scanDataSource = scanDataSource,
        firestore = firestoreDataSource,
        firestoreFields = firestoreDataSource,
        cache = cacheRepository,
        cacheMirror = cacheRepository,
        dispatchers = dispatchers,
        state = state,
        backups = backups,
        json = state.json,
    )
    private val registryCleanup = RegistryCleanupService(
        scanDataSource = scanDataSource,
        cache = cacheRepository,
        dispatchers = dispatchers,
        collections = collections,
        backups = backups,
        json = state.json,
    )
    private val authCleanup = AuthCleanupService(
        scanDataSource = scanDataSource,
        dispatchers = dispatchers,
        collections = collections,
    )
    private val lostDataSearch = LostDataSearchService(
        cache = cacheRepository,
        dispatchers = dispatchers,
    )

    override fun getDeletionProgress(): Flow<Pair<Int, Int>> = state.deletionProgressFlow

    override fun getInactiveUsers(): Flow<Result<List<InactiveUser>, Error>> = flow {
        when (val cached = inactiveReader.read()) {
            is Result.Error -> emit(cached)
            is Result.Success -> {
                state.inactiveUsers = cached.data
                emit(cached)
            }
        }
        state.inactiveUsersFlow.collect { users ->
            emit(Result.Success(users))
        }
    }

    override fun getScanProgress(): Flow<ScanProgressState> = flow {
        pruneManifestOnce()
        while (true) {
            val progress = cacheRepository.progress().getOrNull()
            val maxReads = progress?.maxReads?.takeIf { it > 0 } ?: DEFAULT_MAX_READS
            val intent = runner.passIntent
            val stopping = intent == PassControlState.StopRequested
            val pausing = intent == PassControlState.PauseRequested
            val runningInCache = progress?.state == CachePassState.Manifest ||
                progress?.state == CachePassState.Running
            // Проход активен только в текущем процессе: после перезапуска приложения
            // статус running/manifest в кэше не означает, что сканирование идёт.
            val active = runner.isPassActive
            val manifestPhase = progress?.isManifestPhase == true
            val live = state.progress
            emit(
                ScanProgressState(
                    isScanning = runningInCache && !stopping && !pausing && active,
                    isPaused = !stopping && (progress?.state == CachePassState.Paused || pausing),
                    isManifestPhase = manifestPhase,
                    objectsFound = progress?.objectsFound ?: 0,
                    calendarsFound = progress?.calendarsTotal ?: 0,
                    manifestCollectionsProcessed = progress?.collectionsDone ?: 0,
                    manifestCollectionsTotal = progress?.collectionsTotal ?: 0,
                    manifestCurrentPath = if (manifestPhase) live.manifestCurrentPath else "",
                    collectionsTotal = progress?.documentsTotal ?: 0,
                    collectionsProcessed = progress?.documentsDone ?: 0,
                    readsUsed = progress?.readsUsed ?: 0,
                    maxReads = maxReads,
                    lastScanDate = progress?.lastFullPassAt ?: 0L,
                    canScanToday = (progress?.readsUsed ?: 0) < maxReads,
                    isComplete = progress?.state == CachePassState.Complete ||
                        progress?.state == CachePassState.CompleteWithErrors,
                ),
            )
            delay(1_000)
        }
    }

    override fun getCacheProgress(): Flow<CacheProgress> = flow {
        pruneManifestOnce()
        while (true) {
            emit(cacheRepository.progress().getOrNull() ?: CacheProgress())
            delay(1_000)
        }
    }

    private suspend fun pruneManifestOnce() {
        if (manifestPruned) return
        manifestPruneMutex.withLock {
            if (manifestPruned) return@withLock
            when (val pruned = manifest.pruneDeadObjects()) {
                is Result.Error -> AppLog.log("[Scan] prune dead objects failed: ${pruned.error}")
                is Result.Success -> manifestPruned = true
            }
        }
    }

    override suspend fun retryFailed(): EmptyResult<Error> = cacheRepository.resetFailedToPending()

    override suspend fun resetCache(): EmptyResult<Error> = cacheRepository.resetCache()

    override suspend fun startScan(maxReads: Int): EmptyResult<Error> = runner.startScan(maxReads)

    override suspend fun startIncrementalRefresh(maxReads: Int, staleLimit: Int): EmptyResult<Error> =
        runner.startIncrementalRefresh(maxReads = maxReads, staleLimit = staleLimit)

    override suspend fun startFullRefresh(maxReads: Int): EmptyResult<Error> =
        runner.startFullRefresh(maxReads = maxReads)

    override suspend fun stopScan(): EmptyResult<Error> = runner.stopScan()

    override suspend fun pauseScan(): EmptyResult<Error> = runner.pauseScan()

    override suspend fun resumeScan(): EmptyResult<Error> = runner.resumeScan()

    override suspend fun deleteAllInactiveUsers(): Result<DeleteAllResult, Error> =
        deletion.deleteAllInactiveUsers()

    override suspend fun deleteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error> =
        deletion.deleteUser(userId, isAnonymous)

    override suspend fun exportFailedUsers(users: List<InactiveUser>): Result<String, Error> =
        deletion.exportFailedUsers(users)

    override fun getDeletionLog(): Flow<List<String>> = state.deletionLogFlow

    override suspend fun pauseDeletion(): EmptyResult<Error> {
        deletion.pauseDeletion()
        return EmptySuccessResult
    }

    override suspend fun resumeDeletion(): EmptyResult<Error> {
        deletion.resumeDeletion()
        return EmptySuccessResult
    }

    override suspend fun stopDeletion(): EmptyResult<Error> {
        deletion.stopDeletion()
        return EmptySuccessResult
    }

    override suspend fun refreshInactiveUsers(): EmptyResult<Error> = runner.refreshInactiveUsers()

    override suspend fun resetCounter(): EmptyResult<Error> = runner.resetCounter()

    override suspend fun resetAll(): EmptyResult<Error> = runner.resetAll()

    override suspend fun findUidByEmail(email: String): Result<String?, Error> {
        val normalized = email.trim().lowercase()
        if (normalized.isBlank()) return Result.Success(null)
        return when (val users = cacheRepository.logicalUsers()) {
            is Result.Error -> users
            is Result.Success -> Result.Success(
                users.data.firstOrNull { it.email == normalized || it.id == normalized }?.uid,
            )
        }
    }

    override suspend fun getBackupEntries(): Result<List<BackupEntry>, Error> =
        backups.getBackupEntries()

    override suspend fun restoreUser(entry: BackupEntry): EmptyResult<Error> = backups.restoreUser(entry)

    override suspend fun findOrphanedRegistryUsers(): Result<Pair<Int, List<OrphanedRegistryUser>>, Error> =
        registryCleanup.findOrphanedRegistryUsers()

    override suspend fun removeRegistryUser(email: String): EmptyResult<Error> =
        registryCleanup.removeRegistryUser(email)

    override suspend fun removeAllOrphanedRegistryUsers(
        users: List<OrphanedRegistryUser>,
    ): EmptyResult<Error> = registryCleanup.removeAllOrphanedRegistryUsers(users)

    override suspend fun findOrphanedAuthUsers(): Result<List<String>, Error> =
        authCleanup.findOrphanedAuthUsers()

    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> =
        authCleanup.deleteAuthUserByEmail(email)

    override suspend fun deleteAuthUserByIdentifier(id: String): EmptyResult<Error> =
        authCleanup.deleteAuthUserByIdentifier(id)

    override suspend fun searchLostData(
        criteria: LostDataSearchCriteria,
    ): Result<LostDataSearchResult, Error> = lostDataSearch.searchLostData(criteria)
}
