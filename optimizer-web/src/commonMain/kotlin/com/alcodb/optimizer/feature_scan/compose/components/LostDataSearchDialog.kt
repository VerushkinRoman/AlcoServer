package com.alcodb.optimizer.feature_scan.compose.components

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.cancel
import alcodboptimizer.composeapp.generated.resources.lost_search_add_date
import alcodboptimizer.composeapp.generated.resources.lost_search_any
import alcodboptimizer.composeapp.generated.resources.lost_search_approx
import alcodboptimizer.composeapp.generated.resources.lost_search_close
import alcodboptimizer.composeapp.generated.resources.lost_search_collection_filter
import alcodboptimizer.composeapp.generated.resources.lost_search_collection_filter_hint
import alcodboptimizer.composeapp.generated.resources.lost_search_days
import alcodboptimizer.composeapp.generated.resources.lost_search_days_tolerance
import alcodboptimizer.composeapp.generated.resources.lost_search_end
import alcodboptimizer.composeapp.generated.resources.lost_search_exact
import alcodboptimizer.composeapp.generated.resources.lost_search_half
import alcodboptimizer.composeapp.generated.resources.lost_search_many
import alcodboptimizer.composeapp.generated.resources.lost_search_months
import alcodboptimizer.composeapp.generated.resources.lost_search_months_description
import alcodboptimizer.composeapp.generated.resources.lost_search_months_hint
import alcodboptimizer.composeapp.generated.resources.lost_search_months_title
import alcodboptimizer.composeapp.generated.resources.lost_search_ok
import alcodboptimizer.composeapp.generated.resources.lost_search_peak_max_days
import alcodboptimizer.composeapp.generated.resources.lost_search_peak_min_days
import alcodboptimizer.composeapp.generated.resources.lost_search_peak_min_streak
import alcodboptimizer.composeapp.generated.resources.lost_search_peak_pick
import alcodboptimizer.composeapp.generated.resources.lost_search_peak_title
import alcodboptimizer.composeapp.generated.resources.lost_search_pick_date
import alcodboptimizer.composeapp.generated.resources.lost_search_quiet_from
import alcodboptimizer.composeapp.generated.resources.lost_search_quiet_max
import alcodboptimizer.composeapp.generated.resources.lost_search_quiet_title
import alcodboptimizer.composeapp.generated.resources.lost_search_quiet_to
import alcodboptimizer.composeapp.generated.resources.lost_search_quiet_toggle
import alcodboptimizer.composeapp.generated.resources.lost_search_remove_date
import alcodboptimizer.composeapp.generated.resources.lost_search_run
import alcodboptimizer.composeapp.generated.resources.lost_search_running
import alcodboptimizer.composeapp.generated.resources.lost_search_start
import alcodboptimizer.composeapp.generated.resources.lost_search_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.AppDialog
import com.alcodb.optimizer.common.compose.base_components.AppFilterChip
import com.alcodb.optimizer.common.compose.base_components.AppIconButton
import com.alcodb.optimizer.common.compose.base_components.AppLoadingRow
import com.alcodb.optimizer.common.compose.base_components.AppOutlinedButton
import com.alcodb.optimizer.common.compose.base_components.AppTextField
import com.alcodb.optimizer.common.compose.components.AppSectionTitle
import com.alcodb.optimizer.common.compose.theme.WideDialogMaxWidth
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.domain.models.ExpectedDay
import com.alcodb.optimizer.feature_scan.domain.models.ExpectedDrinkType
import com.alcodb.optimizer.feature_scan.presentation.models.LostSearchDateTarget
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import com.alcodb.optimizer.feature_scan.presentation.models.canRunLostSearch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LostDataSearchDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    AppDialog(
        title = stringResource(Res.string.lost_search_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnLostSearchDismiss) },
        maxWidth = WideDialogMaxWidth,
        confirmText = stringResource(Res.string.lost_search_run),
        cancelText = stringResource(Res.string.lost_search_close),
        onConfirm = { onEvent(ScanScreenEvent.OnLostSearchRun) },
        onCancel = { onEvent(ScanScreenEvent.OnLostSearchDismiss) },
        confirmEnabled = !state.isLostSearchRunning && state.canRunLostSearch(),
        bodyPadding = PaddingValues(0.dp),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            item {
                AppTextField(
                    value = state.lostSearchCollectionFilter,
                    onValueChange = {
                        onEvent(ScanScreenEvent.OnLostSearchCollectionFilterChanged(it))
                    },
                    label = stringResource(Res.string.lost_search_collection_filter),
                    placeholder = stringResource(Res.string.lost_search_collection_filter_hint),
                    singleLine = true,
                )
            }
            item {
                BoundarySection(
                    label = stringResource(Res.string.lost_search_start),
                    date = state.lostSearchStartDate,
                    exact = state.lostSearchStartExact,
                    months = state.lostSearchStartMonths,
                    onPick = {
                        onEvent(ScanScreenEvent.OnLostSearchDatePickerOpen(LostSearchDateTarget.Start))
                    },
                    onExactChanged = {
                        onEvent(ScanScreenEvent.OnLostSearchStartExactChanged(it))
                    },
                    onMonthsClick = {
                        onEvent(ScanScreenEvent.OnLostSearchMonthsDialogOpen(forStart = true))
                    },
                )
            }
            item {
                BoundarySection(
                    label = stringResource(Res.string.lost_search_end),
                    date = state.lostSearchEndDate,
                    exact = state.lostSearchEndExact,
                    months = state.lostSearchEndMonths,
                    onPick = {
                        onEvent(ScanScreenEvent.OnLostSearchDatePickerOpen(LostSearchDateTarget.End))
                    },
                    onExactChanged = {
                        onEvent(ScanScreenEvent.OnLostSearchEndExactChanged(it))
                    },
                    onMonthsClick = {
                        onEvent(ScanScreenEvent.OnLostSearchMonthsDialogOpen(forStart = false))
                    },
                )
            }
            item { PeakMonthSection(state = state, onEvent = onEvent) }
            item { LowActivitySection(state = state, onEvent = onEvent) }
            item { AppSectionTitle(text = stringResource(Res.string.lost_search_days)) }
            items(state.lostSearchExpectedDays, key = { it.date.toString() }) { day ->
                ExpectedDayRow(
                    day = day,
                    onRemove = { onEvent(ScanScreenEvent.OnLostSearchRemoveDay(day.date)) },
                    onExactChanged = {
                        onEvent(ScanScreenEvent.OnLostSearchDayExactChanged(day.date, it))
                    },
                    onToleranceChanged = {
                        onEvent(ScanScreenEvent.OnLostSearchDayToleranceChanged(day.date, it))
                    },
                    onDrinkTypeChanged = {
                        onEvent(ScanScreenEvent.OnLostSearchDayDrinkTypeChanged(day.date, it))
                    },
                )
            }
            item {
                AppOutlinedButton(
                    text = stringResource(Res.string.lost_search_add_date),
                    onClick = {
                        onEvent(ScanScreenEvent.OnLostSearchDatePickerOpen(LostSearchDateTarget.New))
                    },
                )
            }
            if (state.isLostSearchRunning) {
                item { AppLoadingRow(text = stringResource(Res.string.lost_search_running)) }
            }

        }
    }

    if (state.isLostSearchMonthsDialogVisible) {
        MonthsDialog(state = state, onEvent = onEvent)
    }

    state.lostSearchDatePickerTarget?.let { target ->
        val initialMillis = when (target) {
            LostSearchDateTarget.Start -> state.lostSearchStartDate?.toUtcMillis()
            LostSearchDateTarget.End -> state.lostSearchEndDate?.toUtcMillis()
            LostSearchDateTarget.New -> null
            LostSearchDateTarget.PeakMonth -> state.lostSearchPeakMonth?.toUtcMillis()
            LostSearchDateTarget.QuietFrom -> state.lostSearchQuietFrom?.toUtcMillis()
            LostSearchDateTarget.QuietTo -> state.lostSearchQuietTo?.toUtcMillis()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        AppDialog(
            title = stringResource(Res.string.lost_search_pick_date),
            onDismissRequest = { onEvent(ScanScreenEvent.OnLostSearchDatePickerDismiss) },
            maxWidth = WideDialogMaxWidth,
            confirmText = stringResource(Res.string.lost_search_ok),
            cancelText = stringResource(Res.string.cancel),
            onConfirm = {
                pickerState.selectedDateMillis?.let { millis ->
                    val date = Instant.fromEpochMilliseconds(millis)
                        .toLocalDateTime(TimeZone.UTC)
                        .date
                    when (target) {
                        LostSearchDateTarget.Start -> onEvent(
                            ScanScreenEvent.OnLostSearchStartDateChanged(date),
                        )
                        LostSearchDateTarget.End -> onEvent(
                            ScanScreenEvent.OnLostSearchEndDateChanged(date),
                        )
                        LostSearchDateTarget.New -> onEvent(
                            ScanScreenEvent.OnLostSearchAddDay(date),
                        )
                        LostSearchDateTarget.PeakMonth -> onEvent(
                            ScanScreenEvent.OnLostSearchPeakMonthChanged(date),
                        )
                        LostSearchDateTarget.QuietFrom -> onEvent(
                            ScanScreenEvent.OnLostSearchQuietFromChanged(date),
                        )
                        LostSearchDateTarget.QuietTo -> onEvent(
                            ScanScreenEvent.OnLostSearchQuietToChanged(date),
                        )
                    }
                }
                onEvent(ScanScreenEvent.OnLostSearchDatePickerDismiss)
            },
            onCancel = { onEvent(ScanScreenEvent.OnLostSearchDatePickerDismiss) },
            confirmEnabled = pickerState.selectedDateMillis != null,
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun BoundarySection(
    label: String,
    date: LocalDate?,
    exact: Boolean,
    months: Int,
    onPick: () -> Unit,
    onExactChanged: (Boolean) -> Unit,
    onMonthsClick: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        AppSectionTitle(text = label)
        AppOutlinedButton(
            text = date?.let(::formatDate) ?: stringResource(Res.string.lost_search_pick_date),
            onClick = onPick,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            AppFilterChip(
                selected = exact,
                onClick = { onExactChanged(true) },
                label = stringResource(Res.string.lost_search_exact),
            )
            AppFilterChip(
                selected = !exact,
                onClick = { onExactChanged(false) },
                label = stringResource(Res.string.lost_search_approx),
            )
            if (!exact) {
                AppOutlinedButton(
                    text = stringResource(Res.string.lost_search_months, months),
                    onClick = onMonthsClick,
                )
            }
        }
    }
}

@Composable
private fun PeakMonthSection(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        AppSectionTitle(text = stringResource(Res.string.lost_search_peak_title))
        AppOutlinedButton(
            text = state.lostSearchPeakMonth?.let(::formatMonth)
                ?: stringResource(Res.string.lost_search_peak_pick),
            onClick = {
                onEvent(ScanScreenEvent.OnLostSearchDatePickerOpen(LostSearchDateTarget.PeakMonth))
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            NumberField(
                label = stringResource(Res.string.lost_search_peak_min_days),
                value = state.lostSearchPeakMinDays,
                onValueChange = { onEvent(ScanScreenEvent.OnLostSearchPeakMinDaysChanged(it)) },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = stringResource(Res.string.lost_search_peak_max_days),
                value = state.lostSearchPeakMaxDays,
                onValueChange = { onEvent(ScanScreenEvent.OnLostSearchPeakMaxDaysChanged(it)) },
                modifier = Modifier.weight(1f),
            )
        }
        NumberField(
            label = stringResource(Res.string.lost_search_peak_min_streak),
            value = state.lostSearchPeakMinConsecutive,
            onValueChange = { onEvent(ScanScreenEvent.OnLostSearchPeakMinConsecutiveChanged(it)) },
        )
    }
}

@Composable
private fun LowActivitySection(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        AppSectionTitle(text = stringResource(Res.string.lost_search_quiet_title))
        AppFilterChip(
            selected = state.lostSearchQuietEnabled,
            onClick = { onEvent(ScanScreenEvent.OnLostSearchQuietToggle(!state.lostSearchQuietEnabled)) },
            label = stringResource(Res.string.lost_search_quiet_toggle),
        )
        if (state.lostSearchQuietEnabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                AppOutlinedButton(
                    text = state.lostSearchQuietFrom?.let(::formatMonth)
                        ?: stringResource(Res.string.lost_search_quiet_from),
                    onClick = {
                        onEvent(
                            ScanScreenEvent.OnLostSearchDatePickerOpen(LostSearchDateTarget.QuietFrom),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                AppOutlinedButton(
                    text = state.lostSearchQuietTo?.let(::formatMonth)
                        ?: stringResource(Res.string.lost_search_quiet_to),
                    onClick = {
                        onEvent(
                            ScanScreenEvent.OnLostSearchDatePickerOpen(LostSearchDateTarget.QuietTo),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            NumberField(
                label = stringResource(Res.string.lost_search_quiet_max),
                value = state.lostSearchQuietMaxPerMonth,
                onValueChange = { onEvent(ScanScreenEvent.OnLostSearchQuietMaxChanged(it)) },
            )
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppTextField(
        value = if (value == 0) "" else value.toString(),
        onValueChange = { input ->
            onValueChange(input.filter { it.isDigit() }.take(2).toIntOrNull() ?: 0)
        },
        label = label,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun ExpectedDayRow(
    day: ExpectedDay,
    onRemove: () -> Unit,
    onExactChanged: (Boolean) -> Unit,
    onToleranceChanged: (Int) -> Unit,
    onDrinkTypeChanged: (ExpectedDrinkType) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDate(day.date),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                AppIconButton(
                    imageVector = Icons.Default.Delete,
                    onClick = onRemove,
                    contentDescription = stringResource(Res.string.lost_search_remove_date),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppFilterChip(
                    selected = day.exact,
                    onClick = { onExactChanged(true) },
                    label = stringResource(Res.string.lost_search_exact),
                )
                AppFilterChip(
                    selected = !day.exact,
                    onClick = { onExactChanged(false) },
                    label = stringResource(Res.string.lost_search_approx),
                )
                if (!day.exact) {
                    AppTextField(
                        value = day.dayTolerance.toString(),
                        onValueChange = { value ->
                            value.filter { it.isDigit() }.toIntOrNull()?.let(onToleranceChanged)
                        },
                        label = stringResource(Res.string.lost_search_days_tolerance),
                        modifier = Modifier.width(130.dp),
                        fillWidth = false,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                AppFilterChip(
                    selected = day.drinkType == ExpectedDrinkType.Any,
                    onClick = { onDrinkTypeChanged(ExpectedDrinkType.Any) },
                    label = stringResource(Res.string.lost_search_any),
                )
                AppFilterChip(
                    selected = day.drinkType == ExpectedDrinkType.Full,
                    onClick = { onDrinkTypeChanged(ExpectedDrinkType.Full) },
                    label = stringResource(Res.string.lost_search_many),
                )
                AppFilterChip(
                    selected = day.drinkType == ExpectedDrinkType.Half,
                    onClick = { onDrinkTypeChanged(ExpectedDrinkType.Half) },
                    label = stringResource(Res.string.lost_search_half),
                )
            }
        }
    }
}

@Composable
private fun MonthsDialog(
    state: ScanScreenState,
    onEvent: (ScanScreenEvent) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    AppDialog(
        title = stringResource(Res.string.lost_search_months_title),
        onDismissRequest = { onEvent(ScanScreenEvent.OnLostSearchMonthsDismiss) },
        confirmText = stringResource(Res.string.lost_search_ok),
        cancelText = stringResource(Res.string.cancel),
        onConfirm = { onEvent(ScanScreenEvent.OnLostSearchMonthsConfirm) },
        onCancel = { onEvent(ScanScreenEvent.OnLostSearchMonthsDismiss) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = stringResource(Res.string.lost_search_months_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppTextField(
                value = state.lostSearchMonthsInput,
                onValueChange = { onEvent(ScanScreenEvent.OnLostSearchMonthsInputChanged(it)) },
                label = stringResource(Res.string.lost_search_months_hint),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
    }
}

private fun formatDate(date: LocalDate): String =
    "${date.day}.${date.month.ordinal + 1}.${date.year}"

private fun formatMonth(date: LocalDate): String =
    "${date.month.ordinal + 1}.${date.year}"

private fun LocalDate.toUtcMillis(): Long =
    atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
