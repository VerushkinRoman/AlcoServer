package com.alcodb.optimizer.feature_scan.presentation.models

import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry

sealed interface RestoreEvent {
    data object ClearAction : RestoreEvent
    data object OnRestoreClick : RestoreEvent
    data object OnRestoreDismiss : RestoreEvent
    data class OnRestoreFilterChanged(val filter: String) : RestoreEvent
    data class OnRestoreSelectEntry(val entry: BackupEntry) : RestoreEvent
    data object OnRestoreConfirm : RestoreEvent
}