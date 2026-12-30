package com.alcodb.optimizer.feature_scan.compose.components

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.card_deletion_title
import alcodboptimizer.composeapp.generated.resources.delete_all
import alcodboptimizer.composeapp.generated.resources.delete_selected
import alcodboptimizer.composeapp.generated.resources.pause
import alcodboptimizer.composeapp.generated.resources.paused
import alcodboptimizer.composeapp.generated.resources.resume
import alcodboptimizer.composeapp.generated.resources.show_log
import alcodboptimizer.composeapp.generated.resources.stop
import alcodboptimizer.composeapp.generated.resources.inactive_users_count
import alcodboptimizer.composeapp.generated.resources.deleting
import alcodboptimizer.composeapp.generated.resources.deleting_progress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import com.alcodb.optimizer.common.compose.base_components.AppButton
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.ButtonTone
import com.alcodb.optimizer.common.compose.base_components.AppCircularProgressIndicator
import com.alcodb.optimizer.common.compose.base_components.AppLinearProgressIndicator
import com.alcodb.optimizer.common.compose.components.AppSectionTitle
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import org.jetbrains.compose.resources.stringResource

private val LoaderSlotSize = 20.dp

@Composable
internal fun DeletionProgressCard(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.lg),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AppSectionTitle(text = stringResource(Res.string.card_deletion_title))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(LoaderSlotSize),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isDeleting && !state.isDeletionPaused) {
                        AppCircularProgressIndicator(color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            AppLinearProgressIndicator(
                progress = if (state.deletionTotal > 0) {
                    state.deletedCount.toFloat() / state.deletionTotal
                } else {
                    0f
                },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(Res.string.deleting_progress, state.deletedCount, state.deletionTotal),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.isDeleting) {
                    Text(
                        text = stringResource(
                            if (state.isDeletionPaused) Res.string.paused else Res.string.deleting,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = stringResource(Res.string.inactive_users_count, state.inactiveUsers.size),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                AppButton(
                    text = stringResource(Res.string.delete_all),
                    onClick = { onEvent(ScanScreenEvent.OnDeleteAllClick) },
                    enabled = state.inactiveUsers.isNotEmpty() && !state.isScanning && !state.isDeleting,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.DeleteForever,
                )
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
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(spacing.sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                AppButton(
                    text = stringResource(Res.string.delete_selected),
                    onClick = { onEvent(ScanScreenEvent.OnDeleteSelectedClick) },
                    enabled = state.inactiveUsers.isNotEmpty() && !state.isScanning && !state.isDeleting,
                    tone = ButtonTone.Action,
                    icon = Icons.Default.DeleteSweep,
                )
                AppButton(
                    text = stringResource(Res.string.show_log),
                    onClick = { onEvent(ScanScreenEvent.OnDeletionLogClick) },
                    tone = ButtonTone.Action,
                    icon = Icons.AutoMirrored.Filled.List,
                )
            }
        }
    }
}
