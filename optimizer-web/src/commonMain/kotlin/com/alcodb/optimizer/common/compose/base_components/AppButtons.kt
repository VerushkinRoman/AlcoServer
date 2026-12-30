package com.alcodb.optimizer.common.compose.base_components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alcodb.optimizer.common.compose.theme.inverseButtonColors
import com.alcodb.optimizer.common.compose.theme.spacing

private val ButtonElevation = 4.dp
private val ConfirmLoadingSize = 16.dp

/** Тон кнопки: брендовый по умолчанию или красный для действий. */
enum class ButtonTone {
    Default,
    Action,
}

/** Основная кнопка приложения: заливка бренда и полностью скруглённые края. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    tone: ButtonTone = ButtonTone.Default,
    icon: ImageVector? = null,
) {
    AppButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled && !loading,
        tone = tone,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(ConfirmLoadingSize),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
        }
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: ButtonTone = ButtonTone.Default,
    content: @Composable RowScope.() -> Unit,
) {
    // Как в CalendarKMP: все основные кнопки — брендовая красная заливка и светлый текст/иконка.
    val (containerColor, contentColor) = when (tone) {
        ButtonTone.Default, ButtonTone.Action ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.4f),
            disabledContentColor = contentColor.copy(alpha = 0.4f),
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = ButtonElevation),
        contentPadding = PaddingValues(
            horizontal = MaterialTheme.spacing.lg,
            vertical = MaterialTheme.spacing.xs,
        ),
        modifier = modifier,
        content = content,
    )
}

/** Второстепенная кнопка: прозрачный фон и контур цвета бренда. */
@Composable
fun AppOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: ButtonTone = ButtonTone.Default,
    icon: ImageVector? = null,
) {
    val color = when (tone) {
        ButtonTone.Default, ButtonTone.Action -> MaterialTheme.colorScheme.primaryContainer
    }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(
            width = 1.dp,
            color = color,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = color,
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = ButtonDefaults.elevatedButtonElevation(ButtonElevation),
        contentPadding = PaddingValues(
            horizontal = MaterialTheme.spacing.lg,
            vertical = MaterialTheme.spacing.xs,
        ),
        modifier = modifier,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
        }
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Текстовая кнопка для действий внутри карточек и диалогов. */
@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = MaterialTheme.spacing.sm,
            vertical = MaterialTheme.spacing.xs,
        ),
    ) {
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Иконочная кнопка: брендовый круг со светлой иконкой. */
@Composable
fun AppIconButton(
    imageVector: ImageVector,
    onClick: () -> Unit,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    StyledIconButton(
        imageVector = imageVector,
        onClick = onClick,
        contentDescription = contentDescription,
        modifier = modifier,
        enabled = enabled,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
}

/**
 * Инверсная иконочная кнопка шапки: белый круг с иконкой цвета бренда.
 * Контрастна на брендовой подложке в обеих темах.
 */
@Composable
fun AppInvertedIconButton(
    imageVector: ImageVector,
    onClick: () -> Unit,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = inverseButtonColors()
    StyledIconButton(
        imageVector = imageVector,
        onClick = onClick,
        contentDescription = contentDescription,
        modifier = modifier,
        enabled = enabled,
        containerColor = colors.container,
        contentColor = colors.content,
    )
}

@Composable
private fun StyledIconButton(
    imageVector: ImageVector,
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.4f),
            disabledContentColor = contentColor.copy(alpha = 0.4f),
        ),
        modifier = modifier,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
        )
    }
}

/** Строка из индикатора загрузки и подписи: единый вид для статусов операций. */
@Composable
internal fun AppLoadingRow(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        AppCircularProgressIndicator()
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
