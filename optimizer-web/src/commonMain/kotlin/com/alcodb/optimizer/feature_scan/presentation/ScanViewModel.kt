package com.alcodb.optimizer.feature_scan.presentation
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.utils.AppLog
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.common.domain.utils.onError
import com.alcodb.optimizer.common.domain.utils.onSuccess
import com.alcodb.optimizer.common.presentation.utils.BaseSharedViewModel
import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupType
import com.alcodb.optimizer.feature_scan.domain.repository.LocalDatabaseBackupRepository
import com.alcodb.optimizer.feature_scan.domain.repository.ScanRepository
import com.alcodb.optimizer.feature_scan.domain.repository.DEFAULT_MAX_READS
import com.alcodb.optimizer.feature_scan.presentation.coordinators.RemoteDocumentCopyCoordinator
import com.alcodb.optimizer.feature_scan.domain.utils.ScanError
import com.alcodb.optimizer.feature_scan.presentation.coordinators.AuthCleanupCoordinator
import com.alcodb.optimizer.feature_scan.presentation.coordinators.DeletionCoordinator
import com.alcodb.optimizer.feature_scan.presentation.coordinators.LostSearchCoordinator
import com.alcodb.optimizer.feature_scan.presentation.coordinators.RegistryCleanupCoordinator
import com.alcodb.optimizer.feature_scan.presentation.coordinators.RestoreCoordinator
import com.alcodb.optimizer.feature_scan.presentation.coordinators.ScanCacheCoordinator
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenAction
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
@Suppress("LargeClass")
class ScanViewModel(
    private val scanRepository: ScanRepository,
    private val remoteCopy: RemoteDocumentCopyCoordinator? = null,
    private val databaseBackup: LocalDatabaseBackupRepository? = null,
    private val initFirebase: suspend () -> Unit,
) : BaseSharedViewModel<ScanScreenState, ScanScreenAction, ScanScreenEvent>(
    initialState = ScanScreenState()
) {
    private val lostSearch = LostSearchCoordinator(scanRepository)
    private val deletion = DeletionCoordinator(scanRepository)
    private val restore = RestoreCoordinator(scanRepository)
    private val registryCleanup = RegistryCleanupCoordinator(scanRepository)
    private var actualizeJob: Job? = null
    private var authCheckJob: Job? = null
    private var authDeleteJob: Job? = null
    private var restoreJob: Job? = null
    private var restoreConfirmJob: Job? = null
    private var lostSearchJob: Job? = null
    private var uidLookupJob: Job? = null
    private var remoteCopyJob: Job? = null
    private val authCleanup = AuthCleanupCoordinator(scanRepository)
    private val cache = ScanCacheCoordinator(scanRepository)
    init {
        loadSavedData()
    }
    override fun obtainEvent(viewEvent: ScanScreenEvent) {
        when (viewEvent) {
            ScanScreenEvent.ClearAction -> viewAction = null
            ScanScreenEvent.OnInitFirebase -> onInitFirebase()
            ScanScreenEvent.OnStartScan -> onStartScan()
            ScanScreenEvent.OnContinueScan -> onStartScan()
            ScanScreenEvent.OnRetryFailed -> retryFailed()
            ScanScreenEvent.OnCacheResetClick -> viewState = viewState.copy(isCacheResetDialogVisible = true)
            ScanScreenEvent.OnCacheResetConfirm -> {
                viewState = viewState.copy(isCacheResetDialogVisible = false)
                backupHandler.runWithAutoBackup {
                    withViewModelScope {
                        cache.reset()
                            .onSuccess {
                                viewState = cache.cleared(viewState)
                                viewAction = ScanScreenAction.ShowCacheResetDone
                            }
                            .onError { viewAction = ScanScreenAction.ShowError(it) }
                    }
                }
            }
            ScanScreenEvent.OnCacheResetDismiss ->
                viewState = viewState.copy(isCacheResetDialogVisible = false)
            ScanScreenEvent.OnFullRefreshClick ->
                viewState = viewState.copy(isFullRefreshConfirmVisible = true)
            ScanScreenEvent.OnFullRefreshConfirm -> {
                viewState = viewState.copy(isFullRefreshConfirmVisible = false)
                backupHandler.runWithAutoBackup {
                    viewState = viewState.copy(
                        isScanning = true,
                        isPaused = false,
                        errorMessage = null,
                        maxReads = viewState.readLimit,
                    )
                    withViewModelScope {
                        scanRepository.startFullRefresh(maxReads = viewState.readLimit)
                            .onSuccess {
                                viewState = viewState.copy(isScanning = false)
                                viewAction = if (viewState.cacheDocumentsFailed > 0) {
                                    ScanScreenAction.ShowScanCompletedWithErrors(viewState.cacheDocumentsFailed)
                                } else {
                                    ScanScreenAction.ShowScanComplete
                                }
                            }
                            .onError { error ->
                                AppLog.log("[ViewModel] Full refresh error: $error")
                                viewState = viewState.copy(isScanning = false)
                                viewAction = if (error == ScanError.ScanPaused) {
                                    null
                                } else {
                                    scanActionFor(error, viewState.maxReads)
                                }
                            }
                    }
                }
            }
            ScanScreenEvent.OnFullRefreshDismiss ->
                viewState = viewState.copy(isFullRefreshConfirmVisible = false)
            ScanScreenEvent.OnStopScan -> {
                viewState = viewState.copy(isScanning = false, isPaused = false)
                withViewModelScope { scanRepository.stopScan() }
            }
            ScanScreenEvent.OnPauseScan -> {
                viewState = viewState.copy(isScanning = false, isPaused = true)
                withViewModelScope { scanRepository.pauseScan() }
            }
            ScanScreenEvent.OnResumeScan -> onResumeScan()
            ScanScreenEvent.OnDeleteAllClick -> viewState = viewState.copy(isDeleteAllConfirmVisible = true)
            ScanScreenEvent.OnDeleteSelectedClick -> viewState = viewState.copy(isDeleteSelectedDialogVisible = true)
            ScanScreenEvent.OnDeleteSelectedDismiss -> viewState = viewState.copy(isDeleteSelectedDialogVisible = false)
            ScanScreenEvent.OnDeleteAllConfirm -> startDeletion(isRetry = false)
            ScanScreenEvent.OnDeleteAllDismiss -> viewState = viewState.copy(isDeleteAllConfirmVisible = false)
            ScanScreenEvent.OnDeleteFailedDismiss -> viewState = deletion.dismissFailed(viewState)
            ScanScreenEvent.OnDeleteFailedRetry -> startDeletion(isRetry = true)
            ScanScreenEvent.OnDeleteFailedExport -> exportFailedUsers()
            ScanScreenEvent.OnDeletePause -> {
                if (viewState.isDeleting && !viewState.isDeletionPaused) {
                    viewState = deletion.pause(viewState)
                    withViewModelScope { deletion.pauseDeletion() }
                }
            }
            ScanScreenEvent.OnDeleteResume -> {
                if (viewState.isDeleting && viewState.isDeletionPaused) {
                    viewState = deletion.resume(viewState)
                    withViewModelScope { deletion.resumeDeletion() }
                }
            }
            ScanScreenEvent.OnDeleteStop -> {
                if (viewState.isDeleting) {
                    viewState = deletion.resume(viewState)
                    withViewModelScope { deletion.stopDeletion() }
                }
            }
            ScanScreenEvent.OnDeletionLogClick ->
                viewState = viewState.copy(isDeletionLogDialogVisible = true)
            ScanScreenEvent.OnDeletionLogDismiss ->
                viewState = viewState.copy(isDeletionLogDialogVisible = false)
            is ScanScreenEvent.OnUserClick -> viewState = viewState.copy(
                selectedUser = viewEvent.user,
                showAllDatesInUserDetail = false,
            )
            ScanScreenEvent.OnUserDetailDismiss -> viewState = viewState.copy(
                selectedUser = null,
                showAllDatesInUserDetail = false,
            )
            ScanScreenEvent.OnUserDetailToggleAllDates -> viewState = viewState.copy(
                showAllDatesInUserDetail = !viewState.showAllDatesInUserDetail,
            )
            ScanScreenEvent.OnDeleteSingleUserClick -> viewState = viewState.copy(isDeleteSingleConfirmVisible = true)
            ScanScreenEvent.OnDeleteSingleConfirm -> onDeleteSingleConfirm()
            ScanScreenEvent.OnDeleteSingleDismiss -> viewState = viewState.copy(isDeleteSingleConfirmVisible = false)
            is ScanScreenEvent.OnReadLimitChanged -> viewState = viewState.copy(readLimit = viewEvent.limit.coerceAtLeast(1))
            ScanScreenEvent.OnResetCounter -> onResetCounter()
            ScanScreenEvent.OnResetAll -> viewState = viewState.copy(isCacheResetDialogVisible = true)
            ScanScreenEvent.OnToggleRegisteredOnly ->
                viewState = viewState.copy(showOnlyRegistered = !viewState.showOnlyRegistered)
            ScanScreenEvent.OnManualBackupClick -> backupHandler.createManualBackup()
            ScanScreenEvent.OnSaveBackupToDownloadsClick -> backupHandler.saveBackupToDownloads()
            ScanScreenEvent.OnBackupRestoreClick -> backupHandler.openRestoreDialog()
            ScanScreenEvent.OnBackupRestoreDismiss ->
                viewState = viewState.copy(isBackupRestoreDialogVisible = false)
            is ScanScreenEvent.OnBackupRestoreSelect -> backupHandler.selectRestoreType(viewEvent.type)
            ScanScreenEvent.OnBackupRestoreConfirm -> backupHandler.confirmRestore()
            ScanScreenEvent.OnBackupRestoreConfirmDismiss -> viewState = viewState.copy(
                isBackupRestoreConfirmVisible = false,
                pendingBackupRestore = null,
                backupRestoreToFirebase = false,
            )
            is ScanScreenEvent.OnBackupRestoreFirebaseToggle ->
                viewState = viewState.copy(backupRestoreToFirebase = viewEvent.enabled)
            is ScanScreenEvent.OnRestoreFromFileSelected -> backupHandler.onFileSelected(viewEvent.file)
            ScanScreenEvent.OnRestoreFromFileDismiss -> viewState = viewState.copy(
                isRestoreFromFileDialogVisible = false,
                restoreFromFile = null,
                restoreFromFileToFirebase = false,
                isRestoreFromFileValidating = false,
            )
            is ScanScreenEvent.OnRestoreFromFileFirebaseToggle ->
                viewState = viewState.copy(restoreFromFileToFirebase = viewEvent.enabled)
            ScanScreenEvent.OnRestoreFromFileConfirm -> backupHandler.confirmRestoreFromFile()
            ScanScreenEvent.OnRestoreFromFileConfirmDismiss -> viewState = viewState.copy(
                isRestoreFromFileDialogVisible = false,
                restoreFromFile = null,
                restoreFromFileToFirebase = false,
            )
            ScanScreenEvent.OnRestoreClick -> loadBackupEntries()
            ScanScreenEvent.OnRestoreDismiss -> {
                restoreJob?.cancel()
                restoreJob = null
                restoreConfirmJob?.cancel()
                restoreConfirmJob = null
                viewState = restore.stopRestoring(viewState)
                viewState = restore.dismiss(viewState)
            }
            is ScanScreenEvent.OnRestoreFilterChanged -> viewState = restore.filterChanged(viewState, viewEvent.filter)
            is ScanScreenEvent.OnRestoreSelectEntry ->
                viewState = restore.selectEntry(viewState, viewEvent.entry)
            ScanScreenEvent.OnRestoreConfirm -> confirmRestore()
            ScanScreenEvent.OnActualizeClick -> loadOrphanedRegistryUsers()
            ScanScreenEvent.OnActualizeDismiss -> {
                actualizeJob?.cancel()
                actualizeJob = null
                viewState = registryCleanup.stopLoading(viewState)
                viewState = registryCleanup.dismiss(viewState)
            }
            is ScanScreenEvent.OnActualizeFilterChanged -> viewState = registryCleanup.filterChanged(viewState, viewEvent.filter)
            ScanScreenEvent.OnActualizeRemoveAll ->
                viewState = viewState.copy(isActualizeRemoveAllConfirmVisible = true)
            ScanScreenEvent.OnActualizeRemoveAllConfirm -> {
                viewState = viewState.copy(isActualizeRemoveAllConfirmVisible = false)
                removeAllOrphanedUsers()
            }
            ScanScreenEvent.OnActualizeRemoveAllDismiss ->
                viewState = viewState.copy(isActualizeRemoveAllConfirmVisible = false)
            is ScanScreenEvent.OnActualizeRemoveSingle ->
                removeSingleOrphanedUser(viewEvent.user.email)
            ScanScreenEvent.OnAuthCheckClick -> loadAuthOrphans()
            ScanScreenEvent.OnAuthCheckDismiss -> {
                authCheckJob?.cancel()
                authCheckJob = null
                authDeleteJob?.cancel()
                authDeleteJob = null
                viewState = authCleanup.stopChecking(viewState)
                viewState = authCleanup.dismiss(viewState)
            }
            is ScanScreenEvent.OnAuthCheckFilterChanged -> viewState = authCleanup.filterChanged(viewState, viewEvent.filter)
            ScanScreenEvent.OnAuthCheckDeleteAll ->
                viewState = viewState.copy(isAuthCheckDeleteAllConfirmVisible = true)
            ScanScreenEvent.OnAuthCheckDeleteAllConfirm -> {
                viewState = viewState.copy(isAuthCheckDeleteAllConfirmVisible = false)
                deleteAllAuthOrphans()
            }
            ScanScreenEvent.OnAuthCheckDeleteAllDismiss ->
                viewState = viewState.copy(isAuthCheckDeleteAllConfirmVisible = false)
            is ScanScreenEvent.OnAuthCheckDeleteSingle -> deleteSingleAuthOrphan(viewEvent.email)
            ScanScreenEvent.OnLostSearchClick -> viewState = lostSearch.open(viewState)
            ScanScreenEvent.OnLostSearchDismiss -> {
                lostSearchJob?.cancel()
                lostSearchJob = null
                viewState = lostSearch.stopRunning(viewState)
                viewState = lostSearch.dismiss(viewState)
            }
            ScanScreenEvent.OnLostSearchRun -> runLostSearch()
            is ScanScreenEvent.OnMessageLogged -> {
                val messages = (viewState.sessionMessages + viewEvent.message)
                    .takeLast(MAX_SESSION_MESSAGES)
                viewState = viewState.copy(
                    sessionMessages = messages,
                    sessionMessagesReadCount = viewState.sessionMessagesReadCount.coerceAtMost(messages.size),
                )
            }
            ScanScreenEvent.OnSessionMessagesClick ->
                viewState = viewState.copy(
                    isSessionMessagesDialogVisible = true,
                    sessionMessagesReadCount = viewState.sessionMessages.size,
                )
            ScanScreenEvent.OnSessionMessagesDismiss ->
                viewState = viewState.copy(isSessionMessagesDialogVisible = false)
            is ScanScreenEvent.OnRemoteCopyClick,
            is ScanScreenEvent.OnRemoteCopyDismiss,
            is ScanScreenEvent.OnRemoteCopyEmailChanged,
            is ScanScreenEvent.OnRemoteCopySourceCollectionChanged,
            is ScanScreenEvent.OnRemoteCopySubmit,
            is ScanScreenEvent.OnRemoteCopyConfirm,
            is ScanScreenEvent.OnRemoteCopyConfirmDismiss -> remoteCopyHandler.handle(viewEvent)

            ScanScreenEvent.OnUidLookupClick -> viewState = viewState.copy(
                isUidLookupDialogVisible = true,
                uidLookupEmail = "",
                uidLookupUid = null,
                uidLookupNotFound = false,
            )
            ScanScreenEvent.OnUidLookupDismiss -> {
                uidLookupJob?.cancel()
                uidLookupJob = null
                viewState = viewState.copy(isUidLookupDialogVisible = false)
            }
            is ScanScreenEvent.OnUidLookupEmailChanged -> viewState = viewState.copy(
                uidLookupEmail = viewEvent.email,
                uidLookupUid = null,
                uidLookupNotFound = false,
            )
            ScanScreenEvent.OnUidLookupSubmit -> onUidLookupSubmit()

            else -> viewState = lostSearch.applyEvent(viewState, viewEvent)
        }
    }
    private fun onUidLookupSubmit() {
        val email = viewState.uidLookupEmail.trim()
        if (email.isBlank()) return
        uidLookupJob = withViewModelScope {
            scanRepository.findUidByEmail(email)
                .onSuccess { uid ->
                    if (uid.isNullOrBlank()) {
                        viewState = viewState.copy(uidLookupNotFound = true, uidLookupUid = null)
                    } else {
                        viewState = viewState.copy(uidLookupUid = uid, uidLookupNotFound = false)
                    }
                }
                .onError { viewAction = ScanScreenAction.ShowError(it) }
        }
    }

    private fun loadSavedData() {
        withViewModelScope {
            val backup = databaseBackup ?: return@withViewModelScope
            backup.getManualBackupInfo().onSuccess { info ->
                viewState = viewState.copy(
                    manualBackupExists = info.exists,
                    manualBackupCreatedAt = info.createdAt,
                    manualBackupRecords = info.recordCount,
                )
            }
            backup.getAutomaticBackupInfo().onSuccess { info ->
                viewState = viewState.copy(
                    autoBackupExists = info.exists,
                    autoBackupCreatedAt = info.createdAt,
                    autoBackupRecords = info.recordCount,
                )
            }
        }
        withViewModelScope {
            scanRepository.getInactiveUsers().collectLatest { result ->
                result.onSuccess { users ->
                    viewState = viewState.copy(inactiveUsers = users)
                }
            }
        }
        withViewModelScope {
            scanRepository.getScanProgress().collectLatest { progress ->
                viewState = viewState.copy(
                    isScanning = progress.isScanning,
                    isPaused = progress.isPaused,
                    isManifestPhase = progress.isManifestPhase,
                    scanObjectsFound = progress.objectsFound,
                    scanCalendarsFound = progress.calendarsFound,
                    manifestCollectionsProcessed = progress.manifestCollectionsProcessed,
                    manifestCollectionsTotal = progress.manifestCollectionsTotal,
                    manifestCurrentPath = progress.manifestCurrentPath,
                    collectionsTotal = progress.collectionsTotal,
                    collectionsProcessed = progress.collectionsProcessed,
                    readsUsed = progress.readsUsed,
                    maxReads = progress.maxReads,
                    lastScanDate = progress.lastScanDate,
                    canScanToday = progress.canScanToday,
                    isComplete = progress.isComplete,
                )
            }
        }
        withViewModelScope {
            scanRepository.getCacheProgress().collectLatest { progress ->
                viewState = cache.applyProgress(viewState, progress)
            }
        }
        withViewModelScope {
            scanRepository.getDeletionProgress().collectLatest { (deleted, total) ->
                viewState = viewState.copy(
                    isDeleting = total > 0,
                    isDeletionPaused = if (total > 0) viewState.isDeletionPaused else false,
                    deletedCount = deleted,
                    deletionTotal = total,
                )
            }
        }
        withViewModelScope {
            scanRepository.getDeletionLog().collectLatest { log ->
                viewState = viewState.copy(deletionLog = log)
            }
        }
    }
    private fun onInitFirebase() {
        viewState = viewState.copy(isInitializingFirebase = true)
        withViewModelScope {
            try {
                initFirebase()
                viewState = viewState.copy(isInitializingFirebase = false)
            } catch (e: Exception) {
                viewState = viewState.copy(
                    isInitializingFirebase = false,
                    errorMessage = e.message ?: "Failed to initialize Firebase",
                )
                viewAction = ScanScreenAction.FirebaseInitFailed
            }
        }
    }
    private fun onStartScan() {
        backupHandler.runWithAutoBackup {
            viewState = viewState.copy(
                isScanning = true,
                isPaused = false,
                errorMessage = null,
                maxReads = viewState.readLimit,
            )
            withViewModelScope { runScan() }
        }
    }

    private fun onResumeScan() {
        backupHandler.runWithAutoBackup {
            viewState = viewState.copy(
                isScanning = true,
                isPaused = false,
                errorMessage = null,
                maxReads = viewState.readLimit,
            )
            withViewModelScope {
                scanRepository.resumeScan()
                runScan()
            }
        }
    }

    private suspend fun runScan() {
        scanRepository.startScan(maxReads = viewState.readLimit)
            .onSuccess {
                viewState = viewState.copy(isScanning = false)
                if (viewState.isPaused) return@onSuccess
                viewAction = if (viewState.cacheDocumentsFailed > 0) {
                    ScanScreenAction.ShowScanCompletedWithErrors(viewState.cacheDocumentsFailed)
                } else {
                    ScanScreenAction.ShowScanComplete
                }
            }
            .onError { error ->
                AppLog.log("[ViewModel] Scan error: $error")
                viewState = viewState.copy(isScanning = false)
                viewAction = if (error == ScanError.ScanPaused) {
                    null
                } else {
                    scanActionFor(error, viewState.maxReads)
                }
            }
    }
    
    private fun startDeletion(isRetry: Boolean) {
        if (isRetry && viewState.isDeleting) return
        viewState = (if (isRetry) deletion.startRetry(viewState) else deletion.startDeleteAll(viewState))
            .copy(isDeletionPaused = false)
        backupHandler.runWithAutoBackup {
            withViewModelScope {
                deletion.deleteAll()
                    .onSuccess { result ->
                        viewState = deletion.applyResult(viewState, result)
                            .copy(isDeletionPaused = false)
                        viewAction = when {
                            result.stopped -> ScanScreenAction.ShowDeletionStopped
                            result.failedUsers.isEmpty() -> ScanScreenAction.ShowDeleteComplete(
                                deleted = result.deleted,
                                total = result.total,
                                failed = result.failed,
                            )
                            else -> null
                        }
                    }
                    .onError { error ->
                        viewState = viewState.copy(isDeletionPaused = false)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }

    private fun exportFailedUsers() {
        withViewModelScope {
            deletion.exportFailedUsers(viewState.failedDeletionUsers)
                .onSuccess { path -> viewState = deletion.applyExport(viewState, path) }
                .onError { viewState = deletion.applyExportError(viewState) }
        }
    }
    private fun onDeleteSingleConfirm() {
        val user = viewState.selectedUser ?: return
        viewState = viewState.copy(isDeleteSingleConfirmVisible = false)
        backupHandler.runWithAutoBackup {
            withViewModelScope {
                scanRepository.deleteUser(user.id, user.isAnonymous)
                    .onSuccess {
                        viewState = viewState.copy(selectedUser = null)
                        viewAction = ScanScreenAction.ShowUserDeleted(user.id)
                    }
                    .onError { error ->
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }
    private fun onResetCounter() {
        withViewModelScope {
            scanRepository.resetCounter()
                .onSuccess {
                    viewState = viewState.copy(
                        readsUsed = 0,
                        collectionsProcessed = 0,
                        collectionsTotal = 0,
                        maxReads = DEFAULT_MAX_READS,
                        isComplete = false,
                        lastScanDate = 0L,
                    )
                }
        }
    }
    private fun retryFailed() {
        withViewModelScope {
            cache.retryFailed()
                .onSuccess { onStartScan() }
                .onError { viewAction = ScanScreenAction.ShowError(it) }
        }
    }
    private fun loadBackupEntries() {
        restoreJob = withViewModelScope {
            restore.loadEntries()
                .onSuccess { entries -> viewState = restore.show(viewState, entries) }
                .onError { error ->
                    viewAction = ScanScreenAction.ShowError(error)
                }
        }
    }
    private fun confirmRestore() {
        val entry: BackupEntry = viewState.selectedBackupEntry ?: return
        backupHandler.runWithAutoBackup {
            viewState = restore.startRestore(viewState)
            restoreConfirmJob = withViewModelScope {
                restore.restore(entry)
                    .onSuccess {
                        viewState = restore.applySuccess(viewState)
                        viewAction = if (entry.snapshot?.uid.isNullOrBlank()) {
                            ScanScreenAction.ShowRestoreUidUnknown(entry.user.id)
                        } else {
                            ScanScreenAction.ShowRestoreComplete(entry.user.id)
                        }
                    }
                    .onError { error ->
                        viewState = restore.stopRestoring(viewState)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }
    private fun loadOrphanedRegistryUsers() {
        viewState = registryCleanup.show(viewState)
        actualizeJob = withViewModelScope {
            registryCleanup.findOrphaned()
                .onSuccess { (total, users) ->
                    viewState = registryCleanup.applyLoaded(viewState, total, users)
                }
                .onError { error ->
                    viewState = registryCleanup.stopLoading(viewState)
                    viewAction = ScanScreenAction.ShowError(error)
                }
        }
    }
    private fun removeAllOrphanedUsers() {
        val users = viewState.orphanedRegistryUsers
        if (users.isEmpty()) return
        backupHandler.runWithAutoBackup {
            viewState = registryCleanup.startRemoveAll(viewState)
            withViewModelScope {
                registryCleanup.removeAll(users)
                    .onSuccess {
                        viewState = registryCleanup.applyRemoveAllSuccess(viewState)
                        viewAction = ScanScreenAction.ShowActualizeComplete(users.size)
                    }
                    .onError { error ->
                        viewState = registryCleanup.stopRemoving(viewState)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }

    private fun removeSingleOrphanedUser(email: String) {
        backupHandler.runWithAutoBackup {
            withViewModelScope {
                registryCleanup.removeSingle(email)
                    .onSuccess {
                        viewState = registryCleanup.applyRemoveSingle(viewState, email)
                        viewAction = ScanScreenAction.ShowActualizeComplete(1)
                    }
                    .onError { error ->
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }
    private fun loadAuthOrphans() {
        viewState = authCleanup.show(viewState)
        authCheckJob = withViewModelScope {
            authCleanup.findOrphaned()
                .onSuccess { emails ->
                    viewState = authCleanup.applyLoaded(viewState, emails)
                }
                .onError { error ->
                    viewState = authCleanup.stopChecking(viewState)
                    viewAction = ScanScreenAction.ShowError(error)
                }
        }
    }
        private fun deleteAllAuthOrphans() {
        backupHandler.runWithAutoBackup {
            viewState = authCleanup.startDeleteAll(viewState)
            authDeleteJob = withViewModelScope {
                val deleted = authCleanup.deleteAll(viewState.authOrphanEmails.toList())
                viewState = authCleanup.applyDeleteAllSuccess(viewState)
                viewAction = ScanScreenAction.ShowAuthCheckComplete(deleted)
            }
        }
    }

    private fun deleteSingleAuthOrphan(email: String) {
        backupHandler.runWithAutoBackup {
            authDeleteJob = withViewModelScope {
                authCleanup.deleteSingle(email)
                    .onSuccess {
                        viewState = authCleanup.applyDeleteSingle(viewState, email)
                        viewAction = ScanScreenAction.ShowAuthCheckComplete(1)
                    }
                    .onError { error ->
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }
    private fun runLostSearch() {
        if (viewState.isLostSearchRunning || !lostSearch.canRun(viewState)) return
        val (prepared, criteria) = lostSearch.prepareRun(viewState)
        viewState = prepared
        lostSearchJob = withViewModelScope {
            lostSearch.search(criteria)
                .onSuccess { result ->
                    viewState = lostSearch.applyResult(viewState, result)
                }
                .onError { error ->
                    viewState = lostSearch.stopRunning(viewState)
                    viewAction = ScanScreenAction.ShowError(error)
                }
        }
    }

    inner class RemoteCopyHandler {
        fun handle(viewEvent: ScanScreenEvent) {
            when (viewEvent) {
                ScanScreenEvent.OnRemoteCopyClick ->
                    viewState = viewState.copy(
                        isRemoteCopyDialogVisible = true,
                        remoteCopyEmail = "",
                        remoteCopySourceCollection = "",
                        remoteCopyError = null,
                        isRemoteCopyLoading = false,
                        isRemoteCopyConfirmVisible = false,
                    )
                ScanScreenEvent.OnRemoteCopyDismiss -> {
                    remoteCopyJob?.cancel()
                    remoteCopyJob = null
                    viewState = viewState.copy(isRemoteCopyDialogVisible = false)
                }
                is ScanScreenEvent.OnRemoteCopyEmailChanged ->
                    viewState = viewState.copy(remoteCopyEmail = viewEvent.email, remoteCopyError = null)
                is ScanScreenEvent.OnRemoteCopySourceCollectionChanged ->
                    viewState = viewState.copy(remoteCopySourceCollection = viewEvent.collection, remoteCopyError = null)
                ScanScreenEvent.OnRemoteCopySubmit -> submit()
                ScanScreenEvent.OnRemoteCopyConfirm -> confirmCopy()
                ScanScreenEvent.OnRemoteCopyConfirmDismiss ->
                    viewState = viewState.copy(isRemoteCopyConfirmVisible = false)
                else -> Unit
            }
        }

        private fun submit() {
            val coordinator = remoteCopy ?: return
            val email = viewState.remoteCopyEmail.trim()
            if (email.isBlank()) {
                viewState = viewState.copy(remoteCopyError = "Email is required")
                return
            }
            val sourceCollection = viewState.remoteCopySourceCollection.trim().ifBlank { email }
            viewState = viewState.copy(isRemoteCopyLoading = true, remoteCopyError = null)
            remoteCopyJob = withViewModelScope {
                val uidResult = scanRepository.findUidByEmail(email)
                when (uidResult) {
                    is Result.Error -> {
                        viewState = viewState.copy(isRemoteCopyLoading = false, remoteCopyError = uidResult.error.toString())
                        viewAction = ScanScreenAction.ShowError(uidResult.error)
                    }
                    is Result.Success -> {
                        val uid = uidResult.data
                        if (uid.isNullOrBlank()) {
                            viewState = viewState.copy(isRemoteCopyLoading = false, remoteCopyError = "UID not found for email")
                            return@withViewModelScope
                        }
                        val targetCollection = "users/$uid/data"
                        val targetDocument = coordinator.getDocument(targetCollection, "Dates")
                        when (targetDocument) {
                            is Result.Error -> {
                                viewState = viewState.copy(isRemoteCopyLoading = false, remoteCopyError = targetDocument.error.toString())
                                viewAction = ScanScreenAction.ShowError(targetDocument.error)
                            }
                            is Result.Success -> {
                                val data = targetDocument.data
                                val count = data?.size ?: 0
                                if (count == 0) {
                                    doCopy(coordinator, sourceCollection, uid)
                                } else {
                                    val dates = data.orEmpty().values.mapNotNull { value ->
                                        (value as? Map<*, *>)?.get("date")?.let { raw ->
                                            (raw as? Number)?.toLong()
                                        }
                                    }
                                    viewState = viewState.copy(
                                        isRemoteCopyLoading = false,
                                        remoteCopyTargetCount = count,
                                        remoteCopyTargetEarliest = dates.minOrNull(),
                                        remoteCopyTargetLatest = dates.maxOrNull(),
                                        remoteCopyResolvedSource = sourceCollection,
                                        remoteCopyResolvedUid = uid,
                                        isRemoteCopyConfirmVisible = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun confirmCopy() {
            val coordinator = remoteCopy ?: return
            val source = viewState.remoteCopyResolvedSource ?: return
            val uid = viewState.remoteCopyResolvedUid ?: return
            viewState = viewState.copy(isRemoteCopyConfirmVisible = false, isRemoteCopyLoading = true)
            doCopy(coordinator, source, uid)
        }

        private fun doCopy(coordinator: RemoteDocumentCopyCoordinator, sourceCollection: String, uid: String) {
            val targetCollection = "users/$uid/data"
            remoteCopyJob = withViewModelScope {
                val sourceDocument = coordinator.getDocument(sourceCollection, "Dates")
                when (sourceDocument) {
                    is Result.Error -> {
                        viewState = viewState.copy(isRemoteCopyLoading = false, remoteCopyError = sourceDocument.error.toString())
                        viewAction = ScanScreenAction.ShowError(sourceDocument.error)
                    }
                    is Result.Success -> {
                        val data = sourceDocument.data
                        if (data == null) {
                            viewState = viewState.copy(isRemoteCopyLoading = false, remoteCopyError = "Source document not found")
                            return@withViewModelScope
                        }
                        backupHandler.runWithAutoBackup {
                            withViewModelScope {
                                coordinator.copy(sourceCollection, "Dates", targetCollection, "Dates")
                                    .onSuccess {
                                        viewState = viewState.copy(
                                            isRemoteCopyLoading = false,
                                            isRemoteCopyDialogVisible = false,
                                        )
                                        withViewModelScope { scanRepository.refreshInactiveUsers() }
                                    }
                                    .onError { error ->
                                        viewState = viewState.copy(
                                            isRemoteCopyLoading = false,
                                            remoteCopyError = error.toString(),
                                        )
                                        viewAction = ScanScreenAction.ShowError(error)
                                    }
                            }
                        }
                    }
                }
            }
        }
    }

    private val remoteCopyHandler = RemoteCopyHandler()
    private val backupHandler = BackupHandler()

    private inner class BackupHandler {
        fun runWithAutoBackup(onReady: () -> Unit) {
            if (viewState.isDatabaseBackupRunning) return
            val backup = databaseBackup
            if (backup == null) {
                onReady()
                return
            }
            withViewModelScope {
                backup.isAutomaticBackupDue()
                    .onSuccess { due ->
                        if (!due) {
                            onReady()
                            return@withViewModelScope
                        }
                        viewState = viewState.copy(isDatabaseBackupRunning = true)
                        backup.ensureAutomaticBackup()
                            .onSuccess {
                                viewState = viewState.copy(isDatabaseBackupRunning = false)
                                onReady()
                            }
                            .onError { error ->
                                viewState = viewState.copy(isDatabaseBackupRunning = false)
                                viewAction = ScanScreenAction.ShowError(error)
                            }
                    }
                    .onError { error -> viewAction = ScanScreenAction.ShowError(error) }
            }
        }

        fun openRestoreDialog() {
            if (viewState.isScanning || viewState.isDatabaseBackupRunning || viewState.isDatabaseRestoreRunning) return
            if (!viewState.autoBackupExists && !viewState.manualBackupExists) return
            viewState = viewState.copy(
                isBackupRestoreDialogVisible = true,
                backupRestoreToFirebase = false,
            )
        }

        fun selectRestoreType(type: DatabaseBackupType) {
            val exists = if (type == DatabaseBackupType.Automatic) {
                viewState.autoBackupExists
            } else {
                viewState.manualBackupExists
            }
            if (!exists) return
            viewState = viewState.copy(
                isBackupRestoreDialogVisible = false,
                isBackupRestoreConfirmVisible = true,
                pendingBackupRestore = type,
            )
        }

        fun confirmRestore() {
            val type = viewState.pendingBackupRestore ?: return
            val backup = databaseBackup ?: return
            if (viewState.isDatabaseBackupRunning || viewState.isDatabaseRestoreRunning) return
            val syncToFirebase = viewState.backupRestoreToFirebase
            viewState = viewState.copy(
                isBackupRestoreConfirmVisible = false,
                pendingBackupRestore = null,
                backupRestoreToFirebase = false,
                isDatabaseRestoreRunning = true,
            )
            withViewModelScope {
                backup.restoreBackup(type, syncToFirebase)
                    .onSuccess {
                        viewState = viewState.copy(isDatabaseRestoreRunning = false)
                        withViewModelScope { scanRepository.refreshInactiveUsers() }
                        viewAction = ScanScreenAction.ShowDatabaseRestored
                    }
                    .onError { error ->
                        viewState = viewState.copy(isDatabaseRestoreRunning = false)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }

        fun saveBackupToDownloads() {
            val backup = databaseBackup ?: return
            if (viewState.isDatabaseBackupRunning) return
            viewState = viewState.copy(isDatabaseBackupRunning = true)
            withViewModelScope {
                backup.saveBackupToDownloads()
                    .onSuccess {
                        viewState = viewState.copy(isDatabaseBackupRunning = false)
                        viewAction = ScanScreenAction.ShowDatabaseBackupSaved
                    }
                    .onError { error ->
                        viewState = viewState.copy(isDatabaseBackupRunning = false)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }

        fun onFileSelected(file: BackupFile) {
            val backup = databaseBackup ?: return
            if (viewState.isDatabaseBackupRunning || viewState.isDatabaseRestoreRunning) return
            viewState = viewState.copy(isDatabaseBackupRunning = true)
            withViewModelScope {
                backup.validateBackupFile(file)
                    .onSuccess {
                        viewState = viewState.copy(
                            isDatabaseBackupRunning = false,
                            isRestoreFromFileDialogVisible = true,
                            restoreFromFile = file,
                            restoreFromFileToFirebase = false,
                        )
                    }
                    .onError { error ->
                        viewState = viewState.copy(isDatabaseBackupRunning = false)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }

        fun confirmRestoreFromFile() {
            val file = viewState.restoreFromFile ?: return
            val backup = databaseBackup ?: return
            if (viewState.isDatabaseBackupRunning || viewState.isDatabaseRestoreRunning) return
            val syncToFirebase = viewState.restoreFromFileToFirebase
            viewState = viewState.copy(
                isRestoreFromFileDialogVisible = false,
                isDatabaseRestoreRunning = true,
            )
            withViewModelScope {
                backup.restoreBackupFromFile(file, syncToFirebase)
                    .onSuccess {
                        viewState = viewState.copy(
                            isDatabaseRestoreRunning = false,
                            restoreFromFile = null,
                            restoreFromFileToFirebase = false,
                        )
                        withViewModelScope { scanRepository.refreshInactiveUsers() }
                        viewAction = ScanScreenAction.ShowDatabaseRestored
                    }
                    .onError { error ->
                        viewState = viewState.copy(
                            isDatabaseRestoreRunning = false,
                            restoreFromFile = null,
                            restoreFromFileToFirebase = false,
                        )
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }

        fun createManualBackup() {
            val backup = databaseBackup ?: return
            if (viewState.isDatabaseBackupRunning) return
            viewState = viewState.copy(isDatabaseBackupRunning = true)
            withViewModelScope {
                backup.createManualBackup()
                    .onSuccess { info ->
                        viewState = viewState.copy(
                            isDatabaseBackupRunning = false,
                            manualBackupExists = info.exists,
                            manualBackupCreatedAt = info.createdAt,
                            manualBackupRecords = info.recordCount,
                        )
                        viewAction = ScanScreenAction.ShowManualBackupCreated(info.recordCount)
                    }
                    .onError { error ->
                        viewState = viewState.copy(isDatabaseBackupRunning = false)
                        viewAction = ScanScreenAction.ShowError(error)
                    }
            }
        }
    }
}

private const val MAX_SESSION_MESSAGES = 200

private fun scanActionFor(
    error: Error,
    maxReads: Int,
): ScanScreenAction = when (error) {
    is ScanError -> when (error) {
        ScanError.DailyLimitReached -> ScanScreenAction.ShowDailyLimitReached(maxReads)
        ScanError.ScanStopped -> ScanScreenAction.ShowScanStopped
        ScanError.FirebaseNotInitialized -> ScanScreenAction.FirebaseNotInitialized
        else -> ScanScreenAction.ShowError(error)
    }

    else -> ScanScreenAction.ShowError(error)

}
