package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.delete_log_copy_all
import alcodboptimizer.composeapp.generated.resources.delete_log_empty
import alcodboptimizer.composeapp.generated.resources.delete_log_title
import alcodboptimizer.composeapp.generated.resources.pause
import alcodboptimizer.composeapp.generated.resources.resume
import alcodboptimizer.composeapp.generated.resources.stop
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppButton
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.base_components.ButtonTone
import com.alcodb.optimizer.common.compose.components.AppEmptyStateText
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.common.compose.utils.mouseWheelScroll
import com.alcodb.optimizer.common.compose.utils.rememberCopyTextToClipboard
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DeletionLogDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isDeletionLogDialogVisible) return
    val spacing = MaterialTheme.spacing
    val scrollState = rememberScrollState()
    val copyTextToClipboard = rememberCopyTextToClipboard()

    LaunchedEffect(state.deletionLog.size) {
        withFrameNanos { }
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    AppDialog(
        title = stringResource(Res.string.delete_log_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnDeletionLogDismiss) },
        maxWidth = Dp.Infinity,
        fillMaxHeight = true,
        bodyPadding = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            if (state.deletionLog.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    AppEmptyStateText(text = stringResource(Res.string.delete_log_empty))
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .mouseWheelScroll(scrollState)
                        .verticalScroll(scrollState)
                        .padding(horizontal = spacing.lg, vertical = spacing.xs),
                ) {
                    SelectionContainer {
                        Text(
                            text = state.deletionLog.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterVertically),
            ) {
                AppButton(
                    text = stringResource(Res.string.stop),
                    onClick = { onEvent(ScanScreenEvent.OnDeleteStop) },
                    enabled = state.isDeleting,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Stop,
                )
                if (state.isDeletionPaused) {
                    AppButton(
                        text = stringResource(Res.string.resume),
                        onClick = { onEvent(ScanScreenEvent.OnDeleteResume) },
                        enabled = state.isDeleting,
                        tone = ButtonTone.Action,
                        icon = Icons.Default.PlayArrow,
                    )
                } else {
                    AppButton(
                        text = stringResource(Res.string.pause),
                        onClick = { onEvent(ScanScreenEvent.OnDeletePause) },
                        enabled = state.isDeleting,
                        tone = ButtonTone.Action,
                        icon = Icons.Default.Pause,
                    )
                }
                AppButton(
                    text = stringResource(Res.string.delete_log_copy_all),
                    onClick = { copyTextToClipboard(state.deletionLog.joinToString("\n")) },
                    enabled = state.deletionLog.isNotEmpty(),
                    tone = ButtonTone.Action,
                    icon = Icons.Default.ContentCopy,
                )
            }
        }
    }
}
