package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.cache_reset_confirm
import alcodboptimizer.composeapp.generated.resources.cache_reset_message
import alcodboptimizer.composeapp.generated.resources.cache_reset_title
import alcodboptimizer.composeapp.generated.resources.cancel
import androidx.compose.runtime.Composable
import com.alcodb.optimizer.common.compose.base_components.AppConfirmDialog
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CacheResetDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isCacheResetDialogVisible) return

    AppConfirmDialog(
        title = stringResource(Res.string.cache_reset_title),
        message = stringResource(Res.string.cache_reset_message),
        confirmText = stringResource(Res.string.cache_reset_confirm),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnCacheResetConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnCacheResetDismiss) },
    )
}
