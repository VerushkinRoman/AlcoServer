package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.cancel
import alcodboptimizer.composeapp.generated.resources.remote_copy
import alcodboptimizer.composeapp.generated.resources.remote_copy_email
import alcodboptimizer.composeapp.generated.resources.remote_copy_source_collection
import alcodboptimizer.composeapp.generated.resources.remote_copy_submit
import alcodboptimizer.composeapp.generated.resources.remote_copy_target_summary
import alcodboptimizer.composeapp.generated.resources.remote_copy_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.alcodb.optimizer.common.compose.base_components.AppConfirmDialog
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.base_components.AppTextField
import com.alcodb.optimizer.common.compose.theme.WideDialogMaxWidth
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RemoteCopyDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isRemoteCopyDialogVisible) return
    val spacing = MaterialTheme.spacing

    AppDialog(
        title = stringResource(Res.string.remote_copy_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnRemoteCopyDismiss) },
        maxWidth = WideDialogMaxWidth,
        confirmText = stringResource(Res.string.remote_copy_submit),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnRemoteCopySubmit) },
        onCancel = { onEvent(ScanScreenEvent.OnRemoteCopyDismiss) },
        confirmEnabled = !state.isRemoteCopyLoading,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            AppTextField(
                value = state.remoteCopySourceCollection,
                onValueChange = { onEvent(ScanScreenEvent.OnRemoteCopySourceCollectionChanged(it)) },
                label = stringResource(Res.string.remote_copy_source_collection),
            )
            AppTextField(
                value = state.remoteCopyEmail,
                onValueChange = { onEvent(ScanScreenEvent.OnRemoteCopyEmailChanged(it)) },
                label = stringResource(Res.string.remote_copy_email),
            )
            if (state.isRemoteCopyLoading) {
                Text(
                    text = stringResource(Res.string.remote_copy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.remoteCopyError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (state.isRemoteCopyConfirmVisible) {
        val earliest = state.remoteCopyTargetEarliest?.let { formatDate(it) } ?: "?"
        val latest = state.remoteCopyTargetLatest?.let { formatDate(it) } ?: "?"
        AppConfirmDialog(
            title = stringResource(Res.string.remote_copy_title),
            message = stringResource(
                Res.string.remote_copy_target_summary,
                state.remoteCopyTargetCount,
                earliest,
                latest,
            ),
            confirmText = stringResource(Res.string.remote_copy_submit),
            cancelText = stringResource(Res.string.cancel),
            onConfirm = { onEvent(ScanScreenEvent.OnRemoteCopyConfirm) },
            onDismissRequest = { onEvent(ScanScreenEvent.OnRemoteCopyConfirmDismiss) },
        )
    }
}

private fun formatDate(epochDays: Long): String {
    return try {
        val date = LocalDate.fromEpochDays(epochDays.toInt())
        "${date.day}.${date.month.number}.${date.year}"
    } catch (_: Exception) {
        epochDays.toString()
    }
}
