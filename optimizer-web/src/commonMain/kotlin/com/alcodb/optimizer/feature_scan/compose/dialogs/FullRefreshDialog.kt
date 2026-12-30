package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.cancel
import alcodboptimizer.composeapp.generated.resources.full_refresh_confirm
import alcodboptimizer.composeapp.generated.resources.full_refresh_message
import alcodboptimizer.composeapp.generated.resources.full_refresh_title
import androidx.compose.runtime.Composable
import com.alcodb.optimizer.common.compose.base_components.AppConfirmDialog
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FullRefreshDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isFullRefreshConfirmVisible) return

    AppConfirmDialog(
        title = stringResource(Res.string.full_refresh_title),
        message = stringResource(Res.string.full_refresh_message),
        confirmText = stringResource(Res.string.full_refresh_confirm),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnFullRefreshConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnFullRefreshDismiss) },
    )
}
