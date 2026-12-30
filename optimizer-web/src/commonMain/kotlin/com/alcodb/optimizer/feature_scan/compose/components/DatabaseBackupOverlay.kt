package com.alcodb.optimizer.feature_scan.compose.components

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.database_backup_running
import alcodboptimizer.composeapp.generated.resources.database_restore_running
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alcodb.optimizer.common.compose.base_components.AppCircularProgressIndicator
import com.alcodb.optimizer.common.compose.theme.spacing
import org.jetbrains.compose.resources.stringResource

private val OVERLAY_PROPERTIES = DialogProperties(
    usePlatformDefaultWidth = false,
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
)

@Composable
internal fun DatabaseBackupOverlay(isRestoring: Boolean = false) {
    Dialog(
        onDismissRequest = {},
        properties = OVERLAY_PROPERTIES,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.padding(MaterialTheme.spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                AppCircularProgressIndicator(size = MaterialTheme.spacing.xxl)
                Text(
                    text = stringResource(
                        if (isRestoring) Res.string.database_restore_running else Res.string.database_backup_running,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}
