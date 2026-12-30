package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.backup_restore_confirm_firebase
import alcodboptimizer.composeapp.generated.resources.backup_restore_confirm_local
import alcodboptimizer.composeapp.generated.resources.backup_restore_confirm_title
import alcodboptimizer.composeapp.generated.resources.database_backup_auto_never
import alcodboptimizer.composeapp.generated.resources.database_backup_info
import alcodboptimizer.composeapp.generated.resources.database_backup_auto_info
import alcodboptimizer.composeapp.generated.resources.database_backup_never
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_auto
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_firebase
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_manual
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_title
import alcodboptimizer.composeapp.generated.resources.no
import alcodboptimizer.composeapp.generated.resources.yes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alcodb.optimizer.common.compose.base_components.AppButton
import com.alcodb.optimizer.common.compose.base_components.AppConfirmDialog
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.compose.formatBackupTimestamp
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupType
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DatabaseBackupRestoreDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isBackupRestoreDialogVisible) return
    val spacing = MaterialTheme.spacing
    val autoDate = formatBackupTimestamp(state.autoBackupCreatedAt)
    val manualDate = formatBackupTimestamp(state.manualBackupCreatedAt)

    AppDialog(
        title = stringResource(Res.string.database_backup_restore_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnBackupRestoreDismiss) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (state.autoBackupExists && autoDate != null) {
                    stringResource(Res.string.database_backup_auto_info, state.autoBackupRecords, autoDate)
                } else {
                    stringResource(Res.string.database_backup_auto_never)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (state.manualBackupExists && manualDate != null) {
                    stringResource(Res.string.database_backup_info, state.manualBackupRecords, manualDate)
                } else {
                    stringResource(Res.string.database_backup_never)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CheckboxRow(
                checked = state.backupRestoreToFirebase,
                onCheckedChange = { onEvent(ScanScreenEvent.OnBackupRestoreFirebaseToggle(it)) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                AppButton(
                    text = stringResource(Res.string.database_backup_restore_auto),
                    onClick = { onEvent(ScanScreenEvent.OnBackupRestoreSelect(DatabaseBackupType.Automatic)) },
                    enabled = state.autoBackupExists,
                    modifier = Modifier.weight(1f),
                )
                AppButton(
                    text = stringResource(Res.string.database_backup_restore_manual),
                    onClick = { onEvent(ScanScreenEvent.OnBackupRestoreSelect(DatabaseBackupType.Manual)) },
                    enabled = state.manualBackupExists,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primaryContainer,
                checkmarkColor = MaterialTheme.colorScheme.onPrimaryContainer,
                uncheckedColor = MaterialTheme.colorScheme.primaryContainer,
            ),
        )
        Text(
            text = stringResource(Res.string.database_backup_restore_firebase),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
internal fun DatabaseBackupRestoreConfirmDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isBackupRestoreConfirmVisible) return
    if (state.pendingBackupRestore == null) return
    val message = if (state.backupRestoreToFirebase) {
        stringResource(Res.string.backup_restore_confirm_firebase)
    } else {
        stringResource(Res.string.backup_restore_confirm_local)
    }

    AppConfirmDialog(
        title = stringResource(Res.string.backup_restore_confirm_title),
        message = message,
        confirmText = stringResource(Res.string.yes),
        cancelText = stringResource(Res.string.no),
        onConfirm = { onEvent(ScanScreenEvent.OnBackupRestoreConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnBackupRestoreConfirmDismiss) },
    )
}
