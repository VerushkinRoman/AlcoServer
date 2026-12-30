package com.alcodb.optimizer.feature_scan.compose.dialogs

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.actualize_description
import alcodboptimizer.composeapp.generated.resources.actualize_hint
import alcodboptimizer.composeapp.generated.resources.actualize_no_orphans
import alcodboptimizer.composeapp.generated.resources.actualize_orphan_count
import alcodboptimizer.composeapp.generated.resources.actualize_remove_all
import alcodboptimizer.composeapp.generated.resources.actualize_remove_all_confirm_message
import alcodboptimizer.composeapp.generated.resources.actualize_remove_all_confirm_title
import alcodboptimizer.composeapp.generated.resources.actualize_remove_single
import alcodboptimizer.composeapp.generated.resources.actualize_searching
import alcodboptimizer.composeapp.generated.resources.actualize_title
import alcodboptimizer.composeapp.generated.resources.auth_check_description
import alcodboptimizer.composeapp.generated.resources.auth_check_hint
import alcodboptimizer.composeapp.generated.resources.auth_check_orphan_count
import alcodboptimizer.composeapp.generated.resources.auth_check_remove_all
import alcodboptimizer.composeapp.generated.resources.auth_check_remove_all_confirm_message
import alcodboptimizer.composeapp.generated.resources.auth_check_remove_all_confirm_title
import alcodboptimizer.composeapp.generated.resources.auth_check_remove_single
import alcodboptimizer.composeapp.generated.resources.auth_check_searching
import alcodboptimizer.composeapp.generated.resources.auth_check_title
import alcodboptimizer.composeapp.generated.resources.cancel
import alcodboptimizer.composeapp.generated.resources.loading
import alcodboptimizer.composeapp.generated.resources.no_inactive_users
import alcodboptimizer.composeapp.generated.resources.close
import alcodboptimizer.composeapp.generated.resources.delete
import alcodboptimizer.composeapp.generated.resources.delete_all
import alcodboptimizer.composeapp.generated.resources.delete_selected
import alcodboptimizer.composeapp.generated.resources.filter_registered
import alcodboptimizer.composeapp.generated.resources.inactive_users_count
import alcodboptimizer.composeapp.generated.resources.delete_all_message
import alcodboptimizer.composeapp.generated.resources.delete_all_title
import alcodboptimizer.composeapp.generated.resources.delete_failed_export
import alcodboptimizer.composeapp.generated.resources.delete_failed_export_error
import alcodboptimizer.composeapp.generated.resources.delete_failed_exported
import alcodboptimizer.composeapp.generated.resources.delete_failed_message
import alcodboptimizer.composeapp.generated.resources.delete_failed_retry
import alcodboptimizer.composeapp.generated.resources.delete_failed_title
import alcodboptimizer.composeapp.generated.resources.delete_user_message
import alcodboptimizer.composeapp.generated.resources.delete_user_title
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.AppFilterChip
import com.alcodb.optimizer.common.compose.base_components.AppConfirmDialog
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.base_components.AppIconButton
import com.alcodb.optimizer.common.compose.base_components.AppLoadingRow
import com.alcodb.optimizer.common.compose.base_components.AppOutlinedButton
import com.alcodb.optimizer.common.compose.base_components.AppTextField
import com.alcodb.optimizer.common.compose.components.AppEmptyStateText
import com.alcodb.optimizer.common.compose.theme.CardGridMinColumnWidth
import com.alcodb.optimizer.common.compose.theme.WideDialogMaxWidth
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.common.compose.utils.mouseWheelScroll
import com.alcodb.optimizer.common.compose.utils.rememberCopyTextToClipboard
import com.alcodb.optimizer.feature_scan.compose.components.LostDataSearchDialog
import com.alcodb.optimizer.feature_scan.compose.components.UserListItem
import com.alcodb.optimizer.feature_scan.compose.components.UserDetailCard
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
internal fun DeleteAllConfirmDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isDeleteAllConfirmVisible) return

    AppConfirmDialog(
        title = stringResource(Res.string.delete_all_title),
        message = stringResource(Res.string.delete_all_message, state.inactiveUsers.size),
        confirmText = stringResource(Res.string.delete_all),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnDeleteAllConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnDeleteAllDismiss) },
    )
}

@Composable
internal fun DeleteFailedDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isDeleteFailedDialogVisible) return
    val spacing = MaterialTheme.spacing

    AppDialog(
        title = stringResource(Res.string.delete_failed_title, state.failedDeletionUsers.size),
        onDismissRequest = { onEvent(ScanScreenEvent.OnDeleteFailedDismiss) },
        confirmText = stringResource(Res.string.delete_failed_retry),
        cancelText = stringResource(Res.string.close),
        onConfirm = { onEvent(ScanScreenEvent.OnDeleteFailedRetry) },
        onCancel = { onEvent(ScanScreenEvent.OnDeleteFailedDismiss) },
        maxWidth = WideDialogMaxWidth,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.delete_failed_message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                items(state.failedDeletionUsers) { user ->
                    Text(
                        text = user.id,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AppOutlinedButton(
                text = stringResource(Res.string.delete_failed_export),
                onClick = { onEvent(ScanScreenEvent.OnDeleteFailedExport) },
                modifier = Modifier.fillMaxWidth(),
            )
            state.exportedFailedUsersPath?.let { path ->
                Text(
                    text = stringResource(Res.string.delete_failed_exported, path),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.failedUsersExportError) {
                Text(
                    text = stringResource(Res.string.delete_failed_export_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun DeleteSingleConfirmDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isDeleteSingleConfirmVisible) return

    AppConfirmDialog(
        title = stringResource(Res.string.delete_user_title),
        message = stringResource(Res.string.delete_user_message, state.selectedUser?.id.orEmpty()),
        confirmText = stringResource(Res.string.delete),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnDeleteSingleConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnDeleteSingleDismiss) },
    )
}

@Composable
internal fun UserDetailDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val user = state.selectedUser ?: return
    AppDialog(
        title = user.id,
        onDismissRequest = { onEvent(ScanScreenEvent.OnUserDetailDismiss) },
        confirmText = stringResource(Res.string.delete),
        cancelText = stringResource(Res.string.close),
        onConfirm = { onEvent(ScanScreenEvent.OnDeleteSingleUserClick) },
        onCancel = { onEvent(ScanScreenEvent.OnUserDetailDismiss) },
    ) {
        UserDetailCard(
            user = user,
            showAllDates = state.showAllDatesInUserDetail,
            onToggleAllDates = { onEvent(ScanScreenEvent.OnUserDetailToggleAllDates) },
        )
    }
}

@Composable
internal fun RestoreDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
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
        onDismissRequest = { onEvent(ScanScreenEvent.OnRestoreDismiss) },
        maxWidth = WideDialogMaxWidth,
        confirmText = stringResource(Res.string.restore_confirm),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnRestoreConfirm) },
        onCancel = { onEvent(ScanScreenEvent.OnRestoreDismiss) },
        confirmEnabled = selectedEntry != null && !state.isRestoring,
        confirmLoading = state.isRestoring,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            AppTextField(
                value = state.backupFilter,
                onValueChange = { onEvent(ScanScreenEvent.OnRestoreFilterChanged(it)) },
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
                            onClick = { onEvent(ScanScreenEvent.OnRestoreSelectEntry(entry)) },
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

@Composable
internal fun ActualizeDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isActualizeDialogVisible) return
    val spacing = MaterialTheme.spacing
    val filtered = state.orphanedRegistryUsers.filter { user ->
        state.actualizeFilter.isEmpty() || user.email.contains(state.actualizeFilter, ignoreCase = true)
    }
    val showRemoveAll = !state.isActualizing && state.orphanedRegistryUsers.isNotEmpty()

    AppDialog(
        title = stringResource(Res.string.actualize_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnActualizeDismiss) },
        maxWidth = WideDialogMaxWidth,
        confirmText = if (showRemoveAll) stringResource(Res.string.actualize_remove_all) else null,
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnActualizeRemoveAll) },
        onCancel = { onEvent(ScanScreenEvent.OnActualizeDismiss) },
        confirmEnabled = !state.isRemovingOrphans,
        confirmLoading = state.isRemovingOrphans,
    ) {
        if (state.isActualizing) {
            AppLoadingRow(
                text = stringResource(Res.string.actualize_searching),
                modifier = Modifier.padding(vertical = spacing.lg),
            )
            return@AppDialog
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.actualize_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    Res.string.actualize_orphan_count,
                    state.orphanedRegistryUsers.size,
                    state.totalRegistryUsers,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            AppTextField(
                value = state.actualizeFilter,
                onValueChange = { onEvent(ScanScreenEvent.OnActualizeFilterChanged(it)) },
                label = stringResource(Res.string.actualize_hint),
            )
            if (filtered.isEmpty()) {
                AppEmptyStateText(
                    text = stringResource(Res.string.actualize_no_orphans),
                    modifier = Modifier.padding(vertical = spacing.lg),
                )
            } else {
                val copyTextToClipboard = rememberCopyTextToClipboard()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    items(filtered) { user ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AppIconButton(
                                imageVector = Icons.Outlined.ContentCopy,
                                onClick = { copyTextToClipboard(user.email) },
                            )
                            AppOutlinedButton(
                                text = stringResource(Res.string.actualize_remove_single),
                                onClick = { onEvent(ScanScreenEvent.OnActualizeRemoveSingle(user)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LostSearchDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isLostSearchDialogVisible) return
    LostDataSearchDialog(state = state, onEvent = onEvent)
}

@Composable
internal fun AuthOrphanDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isAuthOrphanDialogVisible) return
    val spacing = MaterialTheme.spacing
    val filtered = state.authOrphanEmails.filter { email ->
        state.authOrphanFilter.isEmpty() || email.contains(state.authOrphanFilter, ignoreCase = true)
    }
    val showDeleteAll = !state.isCheckingAuthOrphans && state.authOrphanEmails.isNotEmpty()

    AppDialog(
        title = stringResource(Res.string.auth_check_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnAuthCheckDismiss) },
        maxWidth = WideDialogMaxWidth,
        confirmText = if (showDeleteAll) stringResource(Res.string.auth_check_remove_all) else null,
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnAuthCheckDeleteAll) },
        onCancel = { onEvent(ScanScreenEvent.OnAuthCheckDismiss) },
        confirmEnabled = !state.isDeletingAuthOrphans,
        confirmLoading = state.isDeletingAuthOrphans,
    ) {
        if (state.isCheckingAuthOrphans) {
            AppLoadingRow(
                text = stringResource(Res.string.auth_check_searching),
                modifier = Modifier.padding(vertical = spacing.lg),
            )
            return@AppDialog
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.auth_check_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.auth_check_orphan_count, state.authOrphanEmails.size),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            AppTextField(
                value = state.authOrphanFilter,
                onValueChange = { onEvent(ScanScreenEvent.OnAuthCheckFilterChanged(it)) },
                label = stringResource(Res.string.auth_check_hint),
            )
            if (filtered.isNotEmpty()) {
                val copyTextToClipboard = rememberCopyTextToClipboard()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    items(filtered) { email ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AppIconButton(
                                imageVector = Icons.Outlined.ContentCopy,
                                onClick = { copyTextToClipboard(email) },
                            )
                            AppOutlinedButton(
                                text = stringResource(Res.string.auth_check_remove_single),
                                onClick = { onEvent(ScanScreenEvent.OnAuthCheckDeleteSingle(email)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActualizeRemoveAllConfirmDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isActualizeRemoveAllConfirmVisible) return

    AppConfirmDialog(
        title = stringResource(Res.string.actualize_remove_all_confirm_title),
        message = stringResource(Res.string.actualize_remove_all_confirm_message),
        confirmText = stringResource(Res.string.actualize_remove_all),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnActualizeRemoveAllConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnActualizeRemoveAllDismiss) },
    )
}

@Composable
internal fun AuthCheckDeleteAllConfirmDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isAuthCheckDeleteAllConfirmVisible) return

    AppConfirmDialog(
        title = stringResource(Res.string.auth_check_remove_all_confirm_title),
        message = stringResource(Res.string.auth_check_remove_all_confirm_message),
        confirmText = stringResource(Res.string.auth_check_remove_all),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnAuthCheckDeleteAllConfirm) },
        onDismissRequest = { onEvent(ScanScreenEvent.OnAuthCheckDeleteAllDismiss) },
    )
}

@Composable
internal fun DeleteSelectedDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    if (!state.isDeleteSelectedDialogVisible) return
    val spacing = MaterialTheme.spacing
    val filteredUsers = if (state.showOnlyRegistered) {
        state.inactiveUsers.filter { it.id.contains("@") }
    } else {
        state.inactiveUsers
    }
    val gridState = rememberLazyStaggeredGridState()
    val filterRowItemHeight = 40.dp

    AppDialog(
        title = stringResource(Res.string.delete_selected),
        onDismissRequest = { onEvent(ScanScreenEvent.OnDeleteSelectedDismiss) },
        maxWidth = Dp.Infinity,
        fillMaxHeight = true,
        cancelText = stringResource(Res.string.close),
        onCancel = { onEvent(ScanScreenEvent.OnDeleteSelectedDismiss) },
        bodyPadding = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterVertically),
            ) {
                Box(
                    modifier = Modifier.height(filterRowItemHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.inactive_users_count, state.inactiveUsers.size),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
                Box(
                    modifier = Modifier.height(filterRowItemHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    AppFilterChip(
                        selected = state.showOnlyRegistered,
                        onClick = { onEvent(ScanScreenEvent.OnToggleRegisteredOnly) },
                        label = stringResource(Res.string.filter_registered),
                    )
                }
            }
            if (state.isScanning) {
                AppLoadingRow(text = stringResource(Res.string.loading))
            } else if (filteredUsers.isEmpty()) {
                AppEmptyStateText(
                    text = stringResource(Res.string.no_inactive_users),
                    modifier = Modifier.padding(vertical = spacing.lg, horizontal = spacing.lg),
                )
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = CardGridMinColumnWidth),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .mouseWheelScroll(gridState),
                    contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                    verticalItemSpacing = spacing.lg,
                ) {
                    items(filteredUsers, key = { it.id }) { user ->
                        UserListItem(
                            user = user,
                            onClick = { onEvent(ScanScreenEvent.OnUserClick(user)) },
                            onDelete = {
                                onEvent(ScanScreenEvent.OnUserClick(user))
                                onEvent(ScanScreenEvent.OnDeleteSingleUserClick)
                            },
                        )
                    }
                }
            }
        }
    }
}
