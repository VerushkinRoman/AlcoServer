package com.alcodb.optimizer.feature_scan.compose.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.uid_lookup_email_label
import alcodboptimizer.composeapp.generated.resources.uid_lookup_not_found
import alcodboptimizer.composeapp.generated.resources.uid_lookup_result
import alcodboptimizer.composeapp.generated.resources.uid_lookup_search
import alcodboptimizer.composeapp.generated.resources.close
import alcodboptimizer.composeapp.generated.resources.uid_lookup_title
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.base_components.AppTextField
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import org.jetbrains.compose.resources.stringResource

@Composable
fun UidLookupDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isUidLookupDialogVisible) return
    AppDialog(
        title = stringResource(Res.string.uid_lookup_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnUidLookupDismiss) },
        confirmText = stringResource(Res.string.uid_lookup_search),
        cancelText = stringResource(Res.string.close),
        onConfirm = { onEvent(ScanScreenEvent.OnUidLookupSubmit) },
        confirmEnabled = state.uidLookupEmail.isNotBlank(),
    ) {
        Column {
            AppTextField(
                value = state.uidLookupEmail,
                onValueChange = { onEvent(ScanScreenEvent.OnUidLookupEmailChanged(it)) },
                label = stringResource(Res.string.uid_lookup_email_label),
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.uidLookupUid != null) {
                Text(
                    text = stringResource(Res.string.uid_lookup_result, state.uidLookupUid),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else if (state.uidLookupNotFound) {
                Text(
                    text = stringResource(Res.string.uid_lookup_not_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
