package com.alcodb.optimizer.common.compose.base_components

import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.alcodb.optimizer.common.compose.theme.themedFilterChipColors

/** Фильтр-чип приложения: единые цвета для выбранного и обычного состояния. */
@Composable
fun AppFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        colors = themedFilterChipColors(),
        modifier = modifier,
    )
}
