package com.alcodb.optimizer.common.compose.base_components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.alcodb.optimizer.common.compose.theme.FocusRingInset
import com.alcodb.optimizer.common.compose.theme.FocusRingWidth

/**
 * Рамка фокуса снаружи элемента: цвет бренда, толщина [FocusRingWidth] и зазор [FocusRingInset]
 * от края. Рисуется за границами элемента и не участвует в измерении.
 */
@Composable
fun Modifier.focusBorder(
    shape: Shape = MaterialTheme.shapes.medium,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val rounded = shape as? RoundedCornerShape
    return this
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer { clip = false }
        .drawWithContent {
            drawContent()
            if (!focused) return@drawWithContent
            drawRing(color = color, rounded = rounded)
        }
}

/** Рамка выбранного элемента (карточка, элемент списка): тот же цвет и толщина, что у фокуса. */
@Composable
fun Modifier.selectionBorder(
    selected: Boolean,
    shape: Shape = MaterialTheme.shapes.medium,
): Modifier {
    val color = MaterialTheme.colorScheme.primaryContainer
    val rounded = shape as? RoundedCornerShape
    return this
        .graphicsLayer { clip = false }
        .drawWithContent {
            drawContent()
            if (!selected) return@drawWithContent
            drawRing(color = color, rounded = rounded)
        }
}

private fun DrawScope.drawRing(color: Color, rounded: RoundedCornerShape?) {
    val gap = FocusRingInset.toPx()
    val strokeWidth = FocusRingWidth.toPx()
    val radius = if (rounded != null) {
        rounded.topStart.toPx(size, this) + gap + strokeWidth / 2f
    } else {
        (size.minDimension + 2f * gap + strokeWidth) / 2f
    }
    drawRoundRect(
        color = color,
        topLeft = Offset(-gap - strokeWidth / 2f, -gap - strokeWidth / 2f),
        size = Size(
            width = size.width + 2f * gap + strokeWidth,
            height = size.height + 2f * gap + strokeWidth,
        ),
        cornerRadius = CornerRadius(radius.coerceAtLeast(0f)),
        style = Stroke(width = strokeWidth),
    )
}
