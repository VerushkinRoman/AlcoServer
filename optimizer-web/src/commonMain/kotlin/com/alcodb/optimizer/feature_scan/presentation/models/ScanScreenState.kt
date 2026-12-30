package com.alcodb.optimizer.feature_scan.presentation.models

import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry
import com.alcodb.optimizer.feature_scan.domain.models.CachePassState
import com.alcodb.optimizer.feature_scan.domain.models.CacheStopReason
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupType
import com.alcodb.optimizer.feature_scan.domain.models.ExpectedDay
import com.alcodb.optimizer.feature_scan.domain.models.FoundCollection
import com.alcodb.optimizer.feature_scan.domain.models.InactiveUser
import com.alcodb.optimizer.feature_scan.domain.repository.DEFAULT_MAX_READS
import com.alcodb.optimizer.feature_scan.domain.models.OrphanedRegistryUser
import kotlinx.datetime.LocalDate

enum class LostSearchDateTarget { Start, End, New, PeakMonth, QuietFrom, QuietTo }

fun ScanScreenState.canRunLostSearch(): Boolean {
    val quietReady = !lostSearchQuietEnabled ||
        (
            lostSearchQuietFrom != null &&
                lostSearchQuietTo != null &&
                lostSearchQuietFrom <= lostSearchQuietTo
            )
    val hasCriteria = lostSearchStartDate != null ||
        lostSearchEndDate != null ||
        lostSearchExpectedDays.isNotEmpty() ||
        lostSearchCollectionFilter.isNotBlank() ||
        lostSearchPeakMonth != null ||
        lostSearchQuietEnabled
    return hasCriteria && quietReady
}

data class ScanScreenState(
    val inactiveUsers: List<InactiveUser> = emptyList(),
    val isScanning: Boolean = false,
    val isPaused: Boolean = false,
    val isManifestPhase: Boolean = false,
    val scanObjectsFound: Int = 0,
    val scanCalendarsFound: Int = 0,
    val manifestCollectionsProcessed: Int = 0,
    val manifestCollectionsTotal: Int = 0,
    val manifestCurrentPath: String = "",
    val isDeleting: Boolean = false,
    val isDeletionPaused: Boolean = false,
    val deletionLog: List<String> = emptyList(),
    val isDeletionLogDialogVisible: Boolean = false,
    val deletedCount: Int = 0,
    val deletionTotal: Int = 0,
    val collectionsTotal: Int = 0,
    val collectionsProcessed: Int = 0,
    val readsUsed: Int = 0,
    val maxReads: Int = DEFAULT_MAX_READS,
    val readLimit: Int = DEFAULT_MAX_READS,
    val selectedUser: InactiveUser? = null,
    val showAllDatesInUserDetail: Boolean = false,
    val isDeleteAllConfirmVisible: Boolean = false,
    val isDeleteSelectedDialogVisible: Boolean = false,
    val isDeleteFailedDialogVisible: Boolean = false,
    val failedDeletionUsers: List<InactiveUser> = emptyList(),
    val exportedFailedUsersPath: String? = null,
    val failedUsersExportError: Boolean = false,
    val isDeleteSingleConfirmVisible: Boolean = false,
    val isInitializingFirebase: Boolean = true,
    val errorMessage: String? = null,
    val lastScanDate: Long = 0L,
    val canScanToday: Boolean = true,
    val isComplete: Boolean = false,
    val isRestoreDialogVisible: Boolean = false,
    val backupEntries: List<BackupEntry> = emptyList(),
    val backupFilter: String = "",
    val selectedBackupEntry: BackupEntry? = null,
    val isRestoring: Boolean = false,
    val isActualizeDialogVisible: Boolean = false,
    val isActualizeRemoveAllConfirmVisible: Boolean = false,
    val isActualizing: Boolean = false,
    val orphanedRegistryUsers: List<OrphanedRegistryUser> = emptyList(),
    val totalRegistryUsers: Int = 0,
    val actualizeFilter: String = "",
    val isRemovingOrphans: Boolean = false,
    val showOnlyRegistered: Boolean = false,
    val isAuthOrphanDialogVisible: Boolean = false,
    val isAuthCheckDeleteAllConfirmVisible: Boolean = false,
    val isCheckingAuthOrphans: Boolean = false,
    val authOrphanEmails: List<String> = emptyList(),
    val authOrphanFilter: String = "",
    val isDeletingAuthOrphans: Boolean = false,
    val isLostSearchDialogVisible: Boolean = false,
    val lostSearchStartDate: LocalDate? = null,
    val lostSearchStartExact: Boolean = true,
    val lostSearchStartMonths: Int = 1,
    val lostSearchEndDate: LocalDate? = null,
    val lostSearchEndExact: Boolean = true,
    val lostSearchEndMonths: Int = 1,
    val lostSearchExpectedDays: List<ExpectedDay> = emptyList(),
    val lostSearchCollectionFilter: String = "",
    val lostSearchPeakMonth: LocalDate? = null,
    val lostSearchPeakMinDays: Int = 0,
    val lostSearchPeakMaxDays: Int = 0,
    val lostSearchPeakMinConsecutive: Int = 0,
    val lostSearchQuietEnabled: Boolean = false,
    val lostSearchQuietFrom: LocalDate? = null,
    val lostSearchQuietTo: LocalDate? = null,
    val lostSearchQuietMaxPerMonth: Int = 8,
    val isLostSearchRunning: Boolean = false,
    val lostSearchChecked: Int = 0,
    val lostSearchTotal: Int = 0,
    val lostSearchResults: List<FoundCollection> = emptyList(),
    val lostSearchStoppedByLimit: Boolean = false,
    val lostSearchHasRun: Boolean = false,
    val isLostSearchMonthsDialogVisible: Boolean = false,
    val lostSearchMonthsDialogForStart: Boolean = true,
    val lostSearchMonthsInput: String = "",
    val lostSearchDatePickerTarget: LostSearchDateTarget? = null,
    val cacheDocumentsTotal: Int = 0,
    val cacheDocumentsDone: Int = 0,
    val cacheDocumentsFailed: Int = 0,
    val cacheCalendarsTotal: Int = 0,
    val cacheCalendarsDone: Int = 0,
    val cacheUsersCount: Int = 0,
    val cacheDayRecordsCount: Int = 0,
    val cacheObjectsFound: Int = 0,
    val cachePercent: Int = 0,
    val cacheCalendarsPercent: Int = 0,
    val cacheLastFullPassAt: Long = 0L,
    val cacheState: CachePassState = CachePassState.Idle,
    val cacheStopReason: CacheStopReason? = null,
    val isCacheResetDialogVisible: Boolean = false,
    val isFullRefreshConfirmVisible: Boolean = false,
    val isRemoteCopyDialogVisible: Boolean = false,
    val isUidLookupDialogVisible: Boolean = false,
    val uidLookupEmail: String = "",
    val uidLookupUid: String? = null,
    val uidLookupNotFound: Boolean = false,
    val remoteCopyEmail: String = "",
    val remoteCopySourceCollection: String = "",
    val isRemoteCopyLoading: Boolean = false,
    val remoteCopyError: String? = null,
    val remoteCopyTargetCount: Int = 0,
    val remoteCopyTargetEarliest: Long? = null,
    val remoteCopyTargetLatest: Long? = null,
    val remoteCopyResolvedSource: String? = null,
    val remoteCopyResolvedUid: String? = null,
    val isRemoteCopyConfirmVisible: Boolean = false,
    val isDatabaseBackupRunning: Boolean = false,
    val manualBackupExists: Boolean = false,
    val manualBackupCreatedAt: Long = 0L,
    val manualBackupRecords: Int = 0,
    val autoBackupExists: Boolean = false,
    val autoBackupCreatedAt: Long = 0L,
    val autoBackupRecords: Int = 0,
    val isBackupRestoreDialogVisible: Boolean = false,
    val isBackupRestoreConfirmVisible: Boolean = false,
    val pendingBackupRestore: DatabaseBackupType? = null,
    val isRestoreFromFileDialogVisible: Boolean = false,
    val restoreFromFile: BackupFile? = null,
    val restoreFromFileToFirebase: Boolean = false,
    val isRestoreFromFileValidating: Boolean = false,
    val backupRestoreToFirebase: Boolean = false,
    val isDatabaseRestoreRunning: Boolean = false,
    val sessionMessages: List<String> = emptyList(),
    val sessionMessagesReadCount: Int = 0,
    val isSessionMessagesDialogVisible: Boolean = false,
)
