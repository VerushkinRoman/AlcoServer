package com.alcodb.optimizer.feature_scan.presentation.models

import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry

data class RestoreState(
    val backupEntries: List<BackupEntry> = emptyList(),
    val backupFilter: String = "",
    val selectedBackupEntry: BackupEntry? = null,
    val isRestoring: Boolean = false,
    val isRestoreDialogVisible: Boolean = false,
    val isDatabaseBackupRunning: Boolean = false,
)