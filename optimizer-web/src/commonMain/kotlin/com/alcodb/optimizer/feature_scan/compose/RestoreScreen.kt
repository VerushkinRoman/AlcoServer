package com.alcodb.optimizer.feature_scan.compose

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.auth_check
import alcodboptimizer.composeapp.generated.resources.actualize
import alcodboptimizer.composeapp.generated.resources.actualize_complete
import alcodboptimizer.composeapp.generated.resources.card_remote_title
import alcodboptimizer.composeapp.generated.resources.card_search_title
import alcodboptimizer.composeapp.generated.resources.database_backup_auto_info
import alcodboptimizer.composeapp.generated.resources.database_backup_auto_never
import alcodboptimizer.composeapp.generated.resources.database_backup_button
import alcodboptimizer.composeapp.generated.resources.database_backup_done
import alcodboptimizer.composeapp.generated.resources.database_backup_info
import alcodboptimizer.composeapp.generated.resources.database_backup_never
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_button
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_from_file_button
import alcodboptimizer.composeapp.generated.resources.database_backup_save_button
import alcodboptimizer.composeapp.generated.resources.database_backup_saved
import alcodboptimizer.composeapp.generated.resources.delete_stopped
import alcodboptimizer.composeapp.generated.resources.delete_partial
import alcodboptimizer.composeapp.generated.resources.all_deleted
import alcodboptimizer.composeapp.generated.resources.database_backup_title
import alcodboptimizer.composeapp.generated.resources.restore_user_button
import alcodboptimizer.composeapp.generated.resources.lost_search
import alcodboptimizer.composeapp.generated.resources.remote_copy
import alcodboptimizer.composeapp.generated.resources.uid_lookup_button
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alcodb.optimizer.common.compose.base_components.AppButton
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.ButtonTone
import com.alcodb.optimizer.common.compose.components.AppSectionTitle
import com.alcodb.optimizer.common.compose.theme.CardGridMinColumnWidth
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.common.compose.utils.mouseWheelScroll
import com.alcodb.optimizer.feature_scan.compose.components.DeletionProgressCard
import com.alcodb.optimizer.feature_scan.compose.dialogs.DatabaseBackupRestoreConfirmDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DatabaseBackupRestoreDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DatabaseBackupRestoreFromFileDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.AuthCheckDeleteAllConfirmDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DeleteSingleConfirmDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.UserDetailDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.AuthOrphanDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.ActualizeDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.ActualizeRemoveAllConfirmDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DeleteSelectedDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DeleteAllConfirmDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DeleteFailedDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.DeletionLogDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.LostSearchDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.RemoteCopyDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.RestoreDialog
import com.alcodb.optimizer.feature_scan.compose.dialogs.UidLookupDialog
import com.alcodb.optimizer.feature_scan.presentation.RestoreViewModel
import com.alcodb.optimizer.feature_scan.presentation.ScanViewModel
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenAction
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun RestoreScreen(
    scanViewModel: ScanViewModel,
    restoreViewModel: RestoreViewModel,
    modifier: Modifier = Modifier,
) {
    val scanState by scanViewModel.viewStates().collectAsStateWithLifecycle()
    val restoreState by restoreViewModel.viewStates().collectAsStateWithLifecycle()
    val scanAction by scanViewModel.viewActions().collectAsStateWithLifecycle(initialValue = null)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(scanAction) {
        scanAction?.let { action ->
            val message = when (action) {
                is ScanScreenAction.ShowError -> getString(errorResource(action.error))
                ScanScreenAction.ShowDatabaseBackupSaved -> getString(Res.string.database_backup_saved)
                is ScanScreenAction.ShowManualBackupCreated -> getString(
                    Res.string.database_backup_done,
                    action.recordCount,
                )
                ScanScreenAction.ShowDeletionStopped -> getString(Res.string.delete_stopped)
                is ScanScreenAction.ShowDeleteComplete -> if (action.failed > 0) {
                    getString(Res.string.delete_partial, action.deleted, action.total, action.failed)
                } else {
                    getString(Res.string.all_deleted, action.deleted)
                }
                is ScanScreenAction.ShowActualizeComplete -> getString(Res.string.actualize_complete, action.removedCount)
                else -> null
            }
            if (message != null) snackbarHostState.showSnackbar(message)
            scanViewModel.obtainEvent(ScanScreenEvent.ClearAction)
        }
    }

    val onScanEvent = scanViewModel::obtainEvent
    LostSearchDialog(state = scanState, onEvent = onScanEvent)
    UidLookupDialog(state = scanState, onEvent = onScanEvent)
    RemoteCopyDialog(state = scanState, onEvent = onScanEvent)
    DeleteAllConfirmDialog(state = scanState, onEvent = onScanEvent)
    DeleteFailedDialog(state = scanState, onEvent = onScanEvent)
    DeletionLogDialog(state = scanState, onEvent = onScanEvent)
    RestoreDialog(state = scanState, onEvent = onScanEvent)
    DatabaseBackupRestoreDialog(state = scanState, onEvent = onScanEvent)
    DatabaseBackupRestoreConfirmDialog(state = scanState, onEvent = onScanEvent)
    DatabaseBackupRestoreFromFileDialog(state = scanState, onEvent = onScanEvent)
    AuthOrphanDialog(state = scanState, onEvent = onScanEvent)
    AuthCheckDeleteAllConfirmDialog(state = scanState, onEvent = onScanEvent)
    ActualizeDialog(state = scanState, onEvent = onScanEvent)
    ActualizeRemoveAllConfirmDialog(state = scanState, onEvent = onScanEvent)
    DeleteSelectedDialog(state = scanState, onEvent = onScanEvent)
    UserDetailDialog(state = scanState, onEvent = onScanEvent)
    DeleteSingleConfirmDialog(state = scanState, onEvent = onScanEvent)

    val gridState = rememberLazyStaggeredGridState()
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(minSize = CardGridMinColumnWidth),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .mouseWheelScroll(gridState),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            verticalItemSpacing = MaterialTheme.spacing.lg,
            contentPadding = PaddingValues(MaterialTheme.spacing.lg),
        ) {
            RestoreCard.entries.forEach { card ->
                item(key = card.name) {
                    when (card) {
                        RestoreCard.Deletion -> DeletionProgressCard(
                            state = scanState,
                            onEvent = onScanEvent,
                        )
                        RestoreCard.Backup -> LocalDatabaseBackupCard(
                            state = scanState,
                            backupBusy = restoreState.isDatabaseBackupRunning,
                            onEvent = onScanEvent,
                        )
                        RestoreCard.Search -> LostSearchCard(onEvent = onScanEvent)
                        RestoreCard.Remote -> RemoteToolsCard(state = scanState, onEvent = onScanEvent)
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun LocalDatabaseBackupCard(
    state: ScanScreenState,
    backupBusy: Boolean,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppSectionTitle(text = stringResource(Res.string.database_backup_title))
            val autoDate = formatBackupTimestamp(state.autoBackupCreatedAt)
            val manualDate = formatBackupTimestamp(state.manualBackupCreatedAt)
            Text(
                text = if (state.autoBackupExists && autoDate != null) {
                    stringResource(
                        Res.string.database_backup_auto_info,
                        state.autoBackupRecords,
                        autoDate,
                    )
                } else {
                    stringResource(Res.string.database_backup_auto_never)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (state.manualBackupExists && manualDate != null) {
                    stringResource(
                        Res.string.database_backup_info,
                        state.manualBackupRecords,
                        manualDate,
                    )
                } else {
                    stringResource(Res.string.database_backup_never)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val backupBusyNow = state.isDatabaseBackupRunning ||
                state.isDatabaseRestoreRunning ||
                backupBusy
            val restoreFromFileLauncher = rememberBackupFilePickerLauncher { file ->
                if (file != null) onEvent(ScanScreenEvent.OnRestoreFromFileSelected(file))
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                AppButton(
                    text = stringResource(Res.string.database_backup_button),
                    onClick = { onEvent(ScanScreenEvent.OnManualBackupClick) },
                    enabled = !state.isScanning && !backupBusyNow,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Save,
                )
                AppButton(
                    text = stringResource(Res.string.database_backup_restore_button),
                    onClick = { onEvent(ScanScreenEvent.OnBackupRestoreClick) },
                    enabled = !state.isScanning && !backupBusyNow &&
                        (state.autoBackupExists || state.manualBackupExists),
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Restore,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                AppButton(
                    text = stringResource(Res.string.database_backup_save_button),
                    onClick = { onEvent(ScanScreenEvent.OnSaveBackupToDownloadsClick) },
                    enabled = !state.isScanning && !backupBusyNow,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Save,
                )
                AppButton(
                    text = stringResource(Res.string.database_backup_restore_from_file_button),
                    onClick = { restoreFromFileLauncher() },
                    enabled = !state.isScanning && !backupBusyNow,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Restore,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                AppButton(
                    text = stringResource(Res.string.restore_user_button),
                    onClick = { onEvent(ScanScreenEvent.OnRestoreClick) },
                    enabled = !state.isScanning,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Restore,
                )
            }
        }
    }
}

private enum class RestoreCard {
    Deletion,
    Backup,
    Search,
    Remote,
}

@Composable
private fun LostSearchCard(onEvent: (ScanScreenEvent) -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppSectionTitle(text = stringResource(Res.string.card_search_title))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                AppButton(
                    text = stringResource(Res.string.lost_search),
                    onClick = { onEvent(ScanScreenEvent.OnLostSearchClick) },
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Search,
                )
                AppButton(
                    text = stringResource(Res.string.uid_lookup_button),
                    onClick = { onEvent(ScanScreenEvent.OnUidLookupClick) },
                    tone = ButtonTone.Action,
                    icon = Icons.Default.PersonSearch,
                )
            }
        }
    }
}

@Composable
private fun RemoteToolsCard(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppSectionTitle(text = stringResource(Res.string.card_remote_title))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                AppButton(
                    text = stringResource(Res.string.actualize),
                    onClick = { onEvent(ScanScreenEvent.OnActualizeClick) },
                    enabled = !state.isScanning,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Sync,
                )
                AppButton(
                    text = stringResource(Res.string.auth_check),
                    onClick = { onEvent(ScanScreenEvent.OnAuthCheckClick) },
                    enabled = !state.isScanning,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.VerifiedUser,
                )
                AppButton(
                    text = stringResource(Res.string.remote_copy),
                    onClick = { onEvent(ScanScreenEvent.OnRemoteCopyClick) },
                    enabled = !state.isScanning,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.ContentCopy,
                )
            }
        }
    }
}
