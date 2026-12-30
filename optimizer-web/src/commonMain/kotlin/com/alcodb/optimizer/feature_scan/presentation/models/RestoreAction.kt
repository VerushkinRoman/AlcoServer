package com.alcodb.optimizer.feature_scan.presentation.models

import com.alcodb.optimizer.common.domain.utils.Error

sealed interface RestoreAction {
    data class ShowError(val error: Error) : RestoreAction
    data class ShowRestoreComplete(val userId: String) : RestoreAction
    data class ShowRestoreUidUnknown(val userId: String) : RestoreAction
}