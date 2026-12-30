package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.cancel
import alcodboptimizer.composeapp.generated.resources.restore_confirm
import alcodboptimizer.composeapp.generated.resources.restore_deleted_at
import alcodboptimizer.composeapp.generated.resources.restore_drink_days
import alcodboptimizer.composeapp.generated.resources.restore_filter_hint
import alcodboptimizer.composeapp.generated.resources.restore_last_drink
import alcodboptimizer.composeapp.generated.resources.restore_no_backups
import alcodboptimizer.composeapp.generated.resources.restore_title
import alcodboptimizer.composeapp.generated.resources.value_not_available
import alcodboptimizer.composeapp.generated.resources.value_unknown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.base_components.AppTextField
import com.alcodb.optimizer.common.compose.components.AppEmptyStateText
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.presentation.models.RestoreEvent
import com.alcodb.optimizer.feature_scan.presentation.models.RestoreState
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
@Composable
fun RestoreDialog(
    state: RestoreState,
    onEvent: (RestoreEvent) -> Unit,
) {
    if (!state.isRestoreDialogVisible) return
    val spacing = MaterialTheme.spacing
    val filter = state.backupFilter
    val filteredEntries = state.backupEntries.filter { entry ->
        val email = entry.snapshot?.email ?: entry.user.registryData?.email
        filter.isEmpty() ||
            entry.user.id.contains(filter, ignoreCase = true) ||
            email?.contains(filter, ignoreCase = true) == true
    }
    val selectedEntry = state.selectedBackupEntry

    AppDialog(
        title = stringResource(Res.string.restore_title),
        onDismissRequest = { onEvent(RestoreEvent.OnRestoreDismiss) },
        maxWidth = 600.dp,
        confirmText = stringResource(Res.string.restore_confirm),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(RestoreEvent.OnRestoreConfirm) },
        onCancel = { onEvent(RestoreEvent.OnRestoreDismiss) },
        confirmEnabled = selectedEntry != null && !state.isRestoring,
        confirmLoading = state.isRestoring,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            AppTextField(
                value = state.backupFilter,
                onValueChange = { onEvent(RestoreEvent.OnRestoreFilterChanged(it)) },
                label = stringResource(Res.string.restore_filter_hint),
            )
            if (filteredEntries.isEmpty()) {
                AppEmptyStateText(
                    text = stringResource(Res.string.restore_no_backups),
                    modifier = Modifier.padding(vertical = spacing.lg),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    items(filteredEntries) { entry ->
                        val isSelected = selectedEntry != null &&
                            selectedEntry.fileName == entry.fileName &&
                            selectedEntry.user.id == entry.user.id
                        val deletedAtDate = try {
                            Instant.fromEpochMilliseconds(entry.deletedAt)
                                .toLocalDateTime(TimeZone.currentSystemDefault())
                                .date
                                .toString()
                        } catch (_: Exception) {
                            stringResource(Res.string.value_unknown)
                        }
                        val lastDrinkDate = try {
                            LocalDate.fromEpochDays(entry.user.lastDrinkDate.toInt()).toString()
                        } catch (_: Exception) {
                            stringResource(Res.string.value_not_available)
                        }
                        val email = entry.snapshot?.email ?: entry.user.registryData?.email
                        AppCard(
                            onClick = { onEvent(RestoreEvent.OnRestoreSelectEntry(entry)) },
                            selected = isSelected,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            ) {
                                Text(
                                    text = entry.user.id,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!email.isNullOrBlank()) {
                                    Text(
                                        text = email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.restore_deleted_at, deletedAtDate),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = stringResource(Res.string.restore_last_drink, lastDrinkDate),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = stringResource(Res.string.restore_drink_days, entry.user.drinkDays),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}