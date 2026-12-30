package com.alcodb.optimizer.feature_scan.compose.components

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.anonymous_user
import alcodboptimizer.composeapp.generated.resources.drink_days
import alcodboptimizer.composeapp.generated.resources.hide_all_dates
import alcodboptimizer.composeapp.generated.resources.last_drink_date
import alcodboptimizer.composeapp.generated.resources.registered_user
import alcodboptimizer.composeapp.generated.resources.show_all_dates
import alcodboptimizer.composeapp.generated.resources.total_days
import alcodboptimizer.composeapp.generated.resources.value_unknown
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.base_components.AppCard
import com.alcodb.optimizer.common.compose.base_components.AppCardTone
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.feature_scan.domain.models.InactiveUser
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun UserDetailCard(
    user: InactiveUser,
    showAllDates: Boolean,
    onToggleAllDates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (user.isAnonymous) Icons.Default.PersonOff else Icons.Default.Person,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = if (user.isAnonymous) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = spacing.md),
            ) {
                Text(
                    text = user.id,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (user.isAnonymous) {
                        stringResource(Res.string.anonymous_user)
                    } else {
                        stringResource(Res.string.registered_user)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            StatItem(stringResource(Res.string.total_days), "${user.totalDays}")
            StatItem(stringResource(Res.string.drink_days), "${user.drinkDays}")
            StatItem(
                stringResource(Res.string.last_drink_date),
                formatDate(user.lastDrinkDate) ?: stringResource(Res.string.value_unknown),
            )
        }

        AppCard(
            modifier = Modifier.fillMaxWidth(),
            tone = AppCardTone.Error,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.md),
            ) {
                Text(
                    text = stringResource(Res.string.last_drink_date),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = formatDate(user.lastDrinkDate) ?: stringResource(Res.string.value_unknown),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleAllDates)
                .padding(vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (showAllDates) {
                    stringResource(Res.string.hide_all_dates)
                } else {
                    stringResource(Res.string.show_all_dates)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (showAllDates) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
            )
        }

        AnimatedVisibility(
            visible = showAllDates,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                items(user.allDates.entries.toList().sortedByDescending { it.value }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = entry.key,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = formatDate(entry.value) ?: stringResource(Res.string.value_unknown),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatDate(epochDays: Long): String? {
    return try {
        val date = LocalDate.fromEpochDays(epochDays.toInt())
        "${date.day}.${date.month.number}.${date.year}"
    } catch (_: Exception) {
        null
    }
}
