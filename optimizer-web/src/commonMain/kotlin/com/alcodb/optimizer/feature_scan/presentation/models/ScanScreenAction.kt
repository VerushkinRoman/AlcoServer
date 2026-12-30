package com.alcodb.optimizer.feature_scan.presentation.models

import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.feature_scan.domain.models.CacheStopReason

sealed interface ScanScreenAction {
    data class ShowError(val error: Error) : ScanScreenAction
    data object ShowScanComplete : ScanScreenAction
    data object ShowScanStopped : ScanScreenAction
    data class ShowScanAutoStopped(val reason: CacheStopReason?) : ScanScreenAction
    data class ShowScanCompletedWithErrors(val failed: Int) : ScanScreenAction
    data class ShowDailyLimitReached(val limit: Int) : ScanScreenAction
    data class ShowDeleteComplete(
        val deleted: Int,
        val total: Int,
        val failed: Int,
    ) : ScanScreenAction
    data object ShowDeletionStopped : ScanScreenAction
    data class ShowUserDeleted(val userId: String) : ScanScreenAction
    data object FirebaseInitFailed : ScanScreenAction
    data object FirebaseNotInitialized : ScanScreenAction
    data object UnknownError : ScanScreenAction
    data class ShowRestoreComplete(val userId: String) : ScanScreenAction
    data class ShowRestoreUidUnknown(val userId: String) : ScanScreenAction
    data object ShowCacheResetDone : ScanScreenAction
    data class ShowManualBackupCreated(val recordCount: Int) : ScanScreenAction
    data object ShowDatabaseRestored : ScanScreenAction
    data object ShowDatabaseBackupSaved : ScanScreenAction
    data class ShowActualizeComplete(val removedCount: Int) : ScanScreenAction
    data class ShowAuthCheckComplete(val removedCount: Int) : ScanScreenAction
}
