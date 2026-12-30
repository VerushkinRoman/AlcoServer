package com.alcodb.optimizer.feature_scan.compose

import androidx.compose.runtime.Composable
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile

@Composable
expect fun rememberBackupFilePickerLauncher(onResult: (BackupFile?) -> Unit): () -> Unit
