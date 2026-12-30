package com.alcodb.optimizer.feature_scan.presentation

import com.alcodb.optimizer.common.domain.utils.onError
import com.alcodb.optimizer.common.domain.utils.onSuccess
import com.alcodb.optimizer.common.presentation.utils.BaseSharedViewModel
import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry
import com.alcodb.optimizer.feature_scan.domain.repository.BackupRepository
import com.alcodb.optimizer.feature_scan.domain.repository.LocalDatabaseBackupRepository
import com.alcodb.optimizer.feature_scan.presentation.models.RestoreAction
import com.alcodb.optimizer.feature_scan.presentation.models.RestoreEvent
import com.alcodb.optimizer.feature_scan.presentation.models.RestoreState

class RestoreViewModel(
    private val backupRepository: BackupRepository,
    private val databaseBackup: LocalDatabaseBackupRepository? = null,
) : BaseSharedViewModel<RestoreState, RestoreAction, RestoreEvent>(
    initialState = RestoreState()
) {
    override fun obtainEvent(viewEvent: RestoreEvent) {
        if (viewState.isDatabaseBackupRunning && viewEvent != RestoreEvent.ClearAction) return
        when (viewEvent) {
            RestoreEvent.ClearAction -> viewAction = null
            RestoreEvent.OnRestoreClick -> loadBackupEntries()
            RestoreEvent.OnRestoreDismiss -> viewState = viewState.copy(
                isRestoreDialogVisible = false,
                selectedBackupEntry = null,
            )
            is RestoreEvent.OnRestoreFilterChanged -> viewState = viewState.copy(backupFilter = viewEvent.filter)
            is RestoreEvent.OnRestoreSelectEntry -> viewState = viewState.copy(selectedBackupEntry = viewEvent.entry)
            RestoreEvent.OnRestoreConfirm -> confirmRestore()
        }
    }

    private fun loadBackupEntries() {
        viewState = viewState.copy(isRestoreDialogVisible = true, backupEntries = emptyList(), backupFilter = "", selectedBackupEntry = null)
        withViewModelScope {
            backupRepository.getBackupEntries()
                .onSuccess { entries -> viewState = viewState.copy(backupEntries = entries) }
                .onError { viewAction = RestoreAction.ShowError(it) }
        }
    }

    private fun confirmRestore() {
        val entry = viewState.selectedBackupEntry ?: return
        if (viewState.isRestoring || viewState.isDatabaseBackupRunning) return
        val backup = databaseBackup
        if (backup == null) {
            proceedRestore(entry)
            return
        }
        viewState = viewState.copy(isRestoreDialogVisible = false)
        withViewModelScope {
            backup.isAutomaticBackupDue()
                .onSuccess { due ->
                    if (!due) {
                        proceedRestore(entry)
                        return@withViewModelScope
                    }
                    viewState = viewState.copy(isDatabaseBackupRunning = true)
                    backup.ensureAutomaticBackup()
                        .onSuccess {
                            viewState = viewState.copy(isDatabaseBackupRunning = false)
                            proceedRestore(entry)
                        }
                        .onError { error ->
                            viewState = viewState.copy(
                                isDatabaseBackupRunning = false,
                                isRestoreDialogVisible = true,
                            )
                            viewAction = RestoreAction.ShowError(error)
                        }
                }
                .onError { error ->
                    viewState = viewState.copy(isRestoreDialogVisible = true)
                    viewAction = RestoreAction.ShowError(error)
                }
        }
    }

    private fun proceedRestore(entry: BackupEntry) {
        viewState = viewState.copy(isRestoring = true)
        withViewModelScope {
            backupRepository.restoreUser(entry)
                .onSuccess {
                    viewState = viewState.copy(isRestoring = false, isRestoreDialogVisible = false, selectedBackupEntry = null)
                    viewAction = if (entry.snapshot?.uid.isNullOrBlank()) {
                        RestoreAction.ShowRestoreUidUnknown(entry.user.id)
                    } else {
                        RestoreAction.ShowRestoreComplete(entry.user.id)
                    }
                }
                .onError { error ->
                    viewState = viewState.copy(isRestoring = false, isRestoreDialogVisible = true)
                    viewAction = RestoreAction.ShowError(error)
                }
        }
    }
}
