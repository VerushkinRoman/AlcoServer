package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.close
import alcodboptimizer.composeapp.generated.resources.session_messages_empty
import alcodboptimizer.composeapp.generated.resources.session_messages_title
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SessionMessagesDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isSessionMessagesDialogVisible) return

    AppDialog(
        title = stringResource(Res.string.session_messages_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnSessionMessagesDismiss) },
        cancelText = stringResource(Res.string.close),
        onCancel = { onEvent(ScanScreenEvent.OnSessionMessagesDismiss) },
    ) {
        if (state.sessionMessages.isEmpty()) {
            Text(
                text = stringResource(Res.string.session_messages_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp),
            ) {
                items(state.sessionMessages) { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = MaterialTheme.spacing.xs),
                    )
                }
            }
        }
    }
}
