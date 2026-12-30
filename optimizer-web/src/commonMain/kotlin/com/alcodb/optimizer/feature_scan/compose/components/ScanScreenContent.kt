package com.alcodb.optimizer.feature_scan.compose.components

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.card_limit_title
import alcodboptimizer.composeapp.generated.resources.card_scan_title
import alcodboptimizer.composeapp.generated.resources.cache_calendars
import alcodboptimizer.composeapp.generated.resources.cache_documents
import alcodboptimizer.composeapp.generated.resources.cache_last_pass
import alcodboptimizer.composeapp.generated.resources.cache_never
import alcodboptimizer.composeapp.generated.resources.cache_percent
import alcodboptimizer.composeapp.generated.resources.cache_title
import alcodboptimizer.composeapp.generated.resources.cache_users_days
import alcodboptimizer.composeapp.generated.resources.collections_format
import alcodboptimizer.composeapp.generated.resources.continue_scan
import alcodboptimizer.composeapp.generated.resources.full_refresh_title
import alcodboptimizer.composeapp.generated.resources.manifest_phase_format
import alcodboptimizer.composeapp.generated.resources.manifest_progress_format
import alcodboptimizer.composeapp.generated.resources.manifest_current_path_format
import alcodboptimizer.composeapp.generated.resources.manifest_stats_format
import alcodboptimizer.composeapp.generated.resources.pause
import alcodboptimizer.composeapp.generated.resources.paused
import alcodboptimizer.composeapp.generated.resources.read_limit_label
import alcodboptimizer.composeapp.generated.resources.reads_format
import alcodboptimizer.composeapp.generated.resources.reset_all
import alcodboptimizer.composeapp.generated.resources.reset_counter
import alcodboptimizer.composeapp.generated.resources.resume
import alcodboptimizer.composeapp.generated.resources.retry_failed
import alcodboptimizer.composeapp.generated.resources.scanning
import alcodboptimizer.composeapp.generated.resources.start_over
import alcodboptimizer.composeapp.generated.resources.start_scan
import alcodboptimizer.composeapp.generated.resources.stop
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppButton
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.ButtonTone
import com.alcodb.optimizer.common.compose.base_components.AppCircularProgressIndicator
import com.alcodb.optimizer.common.compose.base_components.AppLinearProgressIndicator
import com.alcodb.optimizer.common.compose.base_components.AppTextField
import com.alcodb.optimizer.common.compose.components.AppSectionTitle
import com.alcodb.optimizer.common.compose.theme.CardGridMinColumnWidth
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.common.compose.utils.mouseWheelScroll
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private val LoaderSlotSize = 20.dp
private val StatusLineHeight = 24.dp
private val ManifestDetailHeight = 40.dp

@Composable
internal fun ScanScreenContent(
    state: ScanScreenState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ScanScreenEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.spacing
    val gridState = rememberLazyStaggeredGridState()
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(minSize = CardGridMinColumnWidth),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .mouseWheelScroll(gridState),
            horizontalArrangement = Arrangement.spacedBy(spacing.lg),
            verticalItemSpacing = spacing.lg,
            contentPadding = PaddingValues(spacing.lg),
        ) {
            item(key = "read_limit") { ReadLimitCard(state = state, onEvent = onEvent) }
            item(key = "scan_progress") { ScanProgressCard(state = state, onEvent = onEvent) }
            item(key = "cache") { CacheProgressCard(state = state, onEvent = onEvent) }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(spacing.sm),
        )
    }
}

@Composable
private fun ReadLimitCard(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppSectionTitle(text = stringResource(Res.string.card_limit_title))
            Spacer(modifier = Modifier.height(spacing.sm))
            AppTextField(
                value = state.readLimit.toString(),
                onValueChange = { value ->
                    value.filter { it.isDigit() }.toIntOrNull()?.let { limit ->
                        onEvent(ScanScreenEvent.OnReadLimitChanged(limit))
                    }
                },
                label = stringResource(Res.string.read_limit_label),
                modifier = Modifier.width(140.dp),
                fillWidth = false,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = !state.isScanning,
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            AppButton(
                text = stringResource(Res.string.reset_counter),
                onClick = { onEvent(ScanScreenEvent.OnResetCounter) },
                enabled = !state.isScanning,
                tone = ButtonTone.Action,
                icon = Icons.Default.Refresh,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanProgressCard(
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
                AppSectionTitle(text = stringResource(Res.string.card_scan_title))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(LoaderSlotSize),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isScanning) {
                        AppCircularProgressIndicator()
                    }
                }
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StatusLineHeight),
                contentAlignment = Alignment.Center,
            ) {
                if (state.isScanning || state.isPaused) {
                    Text(
                        text = when {
                            state.isPaused -> stringResource(Res.string.paused)
                            state.isManifestPhase -> stringResource(
                                Res.string.manifest_phase_format,
                                state.scanObjectsFound,
                            )
                            else -> stringResource(Res.string.scanning)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(spacing.xs))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ManifestDetailHeight),
            ) {
                if (state.isManifestPhase) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (state.manifestCurrentPath.isNotBlank()) {
                                stringResource(
                                    Res.string.manifest_current_path_format,
                                    state.manifestCurrentPath,
                                )
                            } else {
                                stringResource(Res.string.manifest_phase_format, state.scanObjectsFound)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                Res.string.manifest_stats_format,
                                state.scanObjectsFound,
                                state.scanCalendarsFound,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            AppLinearProgressIndicator(
                progress = if (state.isManifestPhase) {
                    if (state.manifestCollectionsTotal > 0) {
                        state.manifestCollectionsProcessed.toFloat() / state.manifestCollectionsTotal
                    } else {
                        0f
                    }
                } else if (state.collectionsTotal > 0) {
                    state.collectionsProcessed.toFloat() / state.collectionsTotal
                } else {
                    0f
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = if (state.isManifestPhase) {
                    stringResource(
                        Res.string.manifest_progress_format,
                        state.manifestCollectionsProcessed,
                        state.manifestCollectionsTotal,
                    )
                } else {
                    stringResource(
                        Res.string.collections_format,
                        state.collectionsProcessed,
                        state.collectionsTotal,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.reads_format, state.readsUsed, state.maxReads),
                style = MaterialTheme.typography.bodySmall,
                color = if (state.readsUsed > state.maxReads * 0.8) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.lg, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                when {
                    state.isScanning -> {
                        AppButton(
                            onClick = { onEvent(ScanScreenEvent.OnStopScan) },
                            tone = ButtonTone.Action,
                        ) {
                            Icon(imageVector = Icons.Default.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(stringResource(Res.string.stop))
                        }
                        AppButton(
                            text = stringResource(Res.string.pause),
                            onClick = { onEvent(ScanScreenEvent.OnPauseScan) },
                            enabled = !state.isInitializingFirebase,
                            tone = ButtonTone.Action,
                            icon = Icons.Default.Pause,
                        )
                    }
                    state.isPaused -> {
                        AppButton(
                            onClick = { onEvent(ScanScreenEvent.OnResumeScan) },
                            enabled = !state.isInitializingFirebase,
                            tone = ButtonTone.Action,
                        ) {
                            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(stringResource(Res.string.resume))
                        }
                    }
                    else -> {
                        AppButton(
                            onClick = {
                                onEvent(
                                    if (state.collectionsProcessed > 0 && !state.isComplete) {
                                        ScanScreenEvent.OnContinueScan
                                    } else {
                                        ScanScreenEvent.OnStartScan
                                    },
                                )
                            },
                            enabled = !state.isInitializingFirebase,
                            tone = ButtonTone.Action,
                        ) {
                            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                when {
                                    state.isComplete -> stringResource(Res.string.start_over)
                                    state.collectionsProcessed > 0 -> stringResource(Res.string.continue_scan)
                                    else -> stringResource(Res.string.start_scan)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CacheProgressCard(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val lastPassLabel = if (state.cacheLastFullPassAt > 0L) {
        Instant.fromEpochMilliseconds(state.cacheLastFullPassAt)
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
            .toString()
    } else {
        stringResource(Res.string.cache_never)
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.lg),
        ) {
            AppSectionTitle(text = stringResource(Res.string.cache_title))
            Spacer(modifier = Modifier.height(spacing.sm))
            AppLinearProgressIndicator(
                progress = state.cachePercent / 100f,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = stringResource(Res.string.cache_percent, state.cachePercent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    Res.string.cache_calendars,
                    state.cacheCalendarsPercent,
                    state.cacheCalendarsDone,
                    state.cacheCalendarsTotal,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    Res.string.cache_documents,
                    state.cacheDocumentsDone,
                    state.cacheDocumentsTotal,
                    state.cacheDocumentsFailed,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    Res.string.cache_users_days,
                    state.cacheUsersCount,
                    state.cacheDayRecordsCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.reads_format, state.readsUsed, state.maxReads),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.cache_last_pass, lastPassLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.cacheDocumentsFailed > 0) {
                Spacer(modifier = Modifier.height(spacing.sm))
                AppButton(
                    text = stringResource(Res.string.retry_failed),
                    onClick = { onEvent(ScanScreenEvent.OnRetryFailed) },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    tone = ButtonTone.Action,
                    icon = Icons.Default.Refresh,
                )
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                AppButton(text = stringResource(Res.string.full_refresh_title), onClick = { onEvent(ScanScreenEvent.OnFullRefreshClick) }, enabled = !state.isScanning, tone = ButtonTone.Action, icon = Icons.Default.Refresh)
                AppButton(text = stringResource(Res.string.reset_all), onClick = { onEvent(ScanScreenEvent.OnCacheResetClick) }, enabled = !state.isScanning, tone = ButtonTone.Action, icon = Icons.Default.DeleteSweep)
            }
        }
    }
}

