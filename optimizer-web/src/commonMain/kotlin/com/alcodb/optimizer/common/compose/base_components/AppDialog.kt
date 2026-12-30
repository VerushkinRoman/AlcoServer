package com.alcodb.optimizer.common.compose.base_components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alcodb.optimizer.common.compose.theme.DialogScrimPadding
import com.alcodb.optimizer.common.compose.theme.NarrowDialogMaxWidth
import com.alcodb.optimizer.common.compose.theme.cardBackgroundColor
import com.alcodb.optimizer.common.compose.theme.spacing
import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.close
import org.jetbrains.compose.resources.stringResource

/**
 * Свойства окна создаются один раз: новый экземпляр на каждую перерисовку
 * заставляет Android заново применять параметры окна и сбрасывает клавиатуру.
 */
private val DIALOG_PROPERTIES = DialogProperties(usePlatformDefaultWidth = false)

/**
 * Единый диалог приложения: карточка по центру скрыма, брендовая шапка с заголовком и крестиком,
 * тело и ряд кнопок внизу. Все подтверждения, формы и списки строятся на этом компоненте.
 */
@Composable
fun AppDialog(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = NarrowDialogMaxWidth,
    fillMaxHeight: Boolean = false,
    confirmText: String? = null,
    cancelText: String? = null,
    onConfirm: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    confirmLoading: Boolean = false,
    dismissible: Boolean = true,
    bodyPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val resolvedBodyPadding = bodyPadding ?: PaddingValues(
        horizontal = spacing.lg,
        vertical = spacing.md,
    )
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DIALOG_PROPERTIES,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(DialogScrimPadding),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .then(if (fillMaxHeight) Modifier.fillMaxHeight() else Modifier.heightIn(max = maxHeight)),
                shape = MaterialTheme.shapes.large,
                color = cardBackgroundColor(),
            ) {
                Column {
                    DialogHeader(
                        title = title,
                        onClose = onDismissRequest,
                        closeEnabled = dismissible,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = fillMaxHeight)
                            .padding(resolvedBodyPadding),
                        content = content,
                    )
                    if (confirmText != null || cancelText != null) {
                        DialogActions(
                            confirmText = confirmText,
                            cancelText = cancelText,
                            onConfirm = onConfirm,
                            onCancel = onCancel,
                            confirmEnabled = confirmEnabled,
                            confirmLoading = confirmLoading,
                        )
                    }
                }
            }
        }
    }
}

/** Диалог подтверждения: заголовок, сообщение и пара кнопок. */
@Composable
fun AppConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    cancelText: String,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
) {
    AppDialog(
        title = title,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        confirmText = confirmText,
        cancelText = cancelText,
        onConfirm = onConfirm,
        onCancel = onDismissRequest,
        confirmEnabled = confirmEnabled,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DialogHeader(
    title: String,
    onClose: () -> Unit,
    closeEnabled: Boolean,
) {
    val spacing = MaterialTheme.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(start = spacing.lg, end = spacing.sm, top = spacing.sm, bottom = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AppInvertedIconButton(
            imageVector = Icons.Rounded.Close,
            onClick = onClose,
            contentDescription = stringResource(Res.string.close),
            enabled = closeEnabled,
        )
    }
}

@Composable
private fun DialogActions(
    confirmText: String?,
    cancelText: String?,
    onConfirm: (() -> Unit)?,
    onCancel: (() -> Unit)?,
    confirmEnabled: Boolean,
    confirmLoading: Boolean,
) {
    val spacing = MaterialTheme.spacing
    val showCancel = cancelText != null
    val showConfirm = confirmText != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = spacing.lg, end = spacing.lg, bottom = spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        if (showCancel) {
            Box(
                modifier = if (showConfirm) Modifier.weight(1f) else Modifier.fillMaxWidth(),
            ) {
                AppOutlinedButton(
                    text = cancelText.orEmpty(),
                    onClick = { onCancel?.invoke() },
                    enabled = !confirmLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (showConfirm) {
            Box(
                modifier = if (showCancel) Modifier.weight(1f) else Modifier.fillMaxWidth(),
            ) {
                AppButton(
                    text = confirmText.orEmpty(),
                    onClick = { onConfirm?.invoke() },
                    enabled = confirmEnabled,
                    loading = confirmLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
