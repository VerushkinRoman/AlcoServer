package com.alcodb.optimizer.common.compose.base_components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.theme.cardBackgroundColor
import com.alcodb.optimizer.common.compose.theme.isDarkTheme

private val CardElevation = 2.dp
private val DarkCardOutlineWidth = 1.dp

/** Смысловой тон карточки: обычная поверхность или предупреждение об ошибке. */
enum class AppCardTone {
    Normal,
    Error,
    Warning,
}

/**
 * Карточка приложения: скруглённые края, тень и тонкая обводка в тёмной теме.
 * [selected] рисует брендовую рамку выбранного элемента.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    tone: AppCardTone = AppCardTone.Normal,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val containerColor = when (tone) {
        AppCardTone.Normal -> cardBackgroundColor()
        AppCardTone.Error -> MaterialTheme.colorScheme.errorContainer
        AppCardTone.Warning -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = contentColorFor(containerColor)
    Card(
        modifier = modifier
            .selectionBorder(selected = selected, shape = shape)
            .then(if (isDarkTheme()) Modifier.border(DarkCardOutlineWidth, MaterialTheme.colorScheme.outline, shape) else Modifier),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = CardElevation),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/** Кликабельная карточка: для элементов списков (пользователи, записи бэкапа). */
@Composable
fun AppCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    tone: AppCardTone = AppCardTone.Normal,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val containerColor = when (tone) {
        AppCardTone.Normal -> cardBackgroundColor()
        AppCardTone.Error -> MaterialTheme.colorScheme.errorContainer
        AppCardTone.Warning -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = contentColorFor(containerColor)
    Card(
        onClick = onClick,
        modifier = modifier
            .selectionBorder(selected = selected, shape = shape)
            .then(if (isDarkTheme()) Modifier.border(DarkCardOutlineWidth, MaterialTheme.colorScheme.outline, shape) else Modifier),
        enabled = enabled,
        shape = shape,
        colors = CardDefaults.elevatedCardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = CardElevation),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}
