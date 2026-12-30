package ru.alcoserver.optimizer.feature_scan.domain.utils

import ru.alcoserver.optimizer.common.domain.utils.Error

enum class ScanError : Error {
    FirebaseNotInitialized,
    FailedToReadDatabase,
    FailedToDeleteUser,
    UserNoLongerOrphaned,
    FailedToLoadProgress,
    FailedToSaveProgress,
    DailyLimitReached,
    QuotaExceeded,
    PermissionDenied,
    ServiceUnavailable,
    ScanStopped,
    ScanPaused,
    NoDataAvailable,
    FailedToExportUsers,
    FailedToBackupDatabase,
    FailedToRestoreDatabase,
    FailedToSyncRestoredDatabase,
}
