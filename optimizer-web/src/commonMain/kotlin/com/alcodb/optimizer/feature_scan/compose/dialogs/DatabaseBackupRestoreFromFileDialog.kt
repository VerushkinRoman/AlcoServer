package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_firebase
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_from_file_continue
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_from_file_name
import alcodboptimizer.composeapp.generated.resources.database_backup_restore_from_file_title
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
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DatabaseBackupRestoreFromFileDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isRestoreFromFileDialogVisible) return
    val file = state.restoreFromFile ?: return

    AppDialog(
        title = stringResource(Res.string.database_backup_restore_from_file_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnRestoreFromFileConfirmDismiss) },
        confirmText = stringResource(Res.string.yes),
        cancelText = stringResource(Res.string.no),
        onConfirm = { onEvent(ScanScreenEvent.OnRestoreFromFileConfirm) },
        onCancel = { onEvent(ScanScreenEvent.OnRestoreFromFileConfirmDismiss) },
        confirmLoading = state.isDatabaseRestoreRunning,
    ) {
        val spacing = MaterialTheme.spacing
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(Res.string.database_backup_restore_from_file_name, file.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Checkbox(
                    checked = state.restoreFromFileToFirebase,
                    onCheckedChange = { onEvent(ScanScreenEvent.OnRestoreFromFileFirebaseToggle(it)) },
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
            Text(
                text = stringResource(Res.string.database_backup_restore_from_file_continue),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}