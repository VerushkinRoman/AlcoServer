package ru.alcoserver.optimizer.api

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ApiErrorDto(val error: String)

@Serializable
data class MessageResponse(val ok: Boolean = true)

@Serializable
data class StringListResponse(val items: List<String> = emptyList())

@Serializable
data class IntResponse(val value: Int = 0)

@Serializable
data class LongResponse(val value: Long = 0L)

@Serializable
data class BoolResponse(val value: Boolean = false)

@Serializable
data class StringResponse(val value: String = "")

@Serializable
data class UidLookupResponse(val uid: String? = null)

@Serializable
data class UidLookupRequest(val email: String)

@Serializable
data class SessionRequest(val idToken: String)

@Serializable
data class SessionResponse(val ok: Boolean = true, val email: String = "", val redirect: String = "/admin/app/")

// Firestore generic documents

@Serializable
data class CollectionRequest(val collection: String)

@Serializable
data class DocumentRequest(val collection: String, val document: String)

@Serializable
data class PathRequest(val path: String)

@Serializable
data class SetDocumentRequest(
    val collection: String,
    val document: String,
    val data: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class DeleteFieldRequest(val path: String, val field: String)

@Serializable
data class DocumentResponse(val data: JsonObject? = null)

@Serializable
data class AuthUserRecordDto(val uid: String, val email: String? = null)

@Serializable
data class AuthUserRecordsResponse(val users: List<AuthUserRecordDto> = emptyList())

@Serializable
data class EmailRequest(val email: String)

@Serializable
data class UidRequest(val uid: String)

@Serializable
data class SetRegistryUserRequest(val email: String, val data: JsonObject = JsonObject(emptyMap()))

// Scan

@Serializable
data class MaxReadsRequest(val maxReads: Int = 10000)

@Serializable
data class IncrementalRefreshRequest(val maxReads: Int = 10000, val staleLimit: Int = 0)

@Serializable
data class ScanProgressDto(
    val isScanning: Boolean = false,
    val isPaused: Boolean = false,
    val isManifestPhase: Boolean = false,
    val objectsFound: Int = 0,
    val calendarsFound: Int = 0,
    val manifestCollectionsProcessed: Int = 0,
    val manifestCollectionsTotal: Int = 0,
    val manifestCurrentPath: String = "",
    val collectionsTotal: Int = 0,
    val collectionsProcessed: Int = 0,
    val readsUsed: Int = 0,
    val maxReads: Int = 10000,
    val lastScanDate: Long = 0L,
    val canScanToday: Boolean = true,
    val isComplete: Boolean = false,
    val isRefreshMode: Boolean = false,
)

@Serializable
enum class CachePassStateDto {
    Idle,
    Manifest,
    Running,
    Paused,
    Complete,
    CompleteWithErrors,
    Stopped,
}

@Serializable
enum class CacheStopReasonDto {
    DailyLimit,
    SuspectedLimit,
    PermissionDenied,
    ServiceUnavailable,
    UserStopped,
}

@Serializable
data class CacheProgressDto(
    val documentsTotal: Int = 0,
    val documentsDone: Int = 0,
    val documentsFailed: Int = 0,
    val calendarsTotal: Int = 0,
    val calendarsDone: Int = 0,
    val usersCount: Int = 0,
    val dayRecordsCount: Int = 0,
    val objectsFound: Int = 0,
    val collectionsTotal: Int = 0,
    val collectionsDone: Int = 0,
    val readsUsed: Int = 0,
    val maxReads: Int = 0,
    val lastFullPassAt: Long = 0L,
    val state: CachePassStateDto = CachePassStateDto.Idle,
    val stopReason: CacheStopReasonDto? = null,
    val isManifestPhase: Boolean = false,
)

@Serializable
data class DeletionProgressDto(val deleted: Int = 0, val total: Int = 0)

@Serializable
data class RegistryDataDto(
    val nickname: String = "",
    val email: String = "",
    val locale: String = "",
    val token: String = "",
    val donations: Double = 0.0,
)

@Serializable
data class InactiveUserDto(
    val id: String,
    val isAnonymous: Boolean,
    val lastDrinkDate: Long,
    val allDates: Map<String, Long> = emptyMap(),
    val totalDays: Int = 0,
    val drinkDays: Int = 0,
    val registryData: RegistryDataDto? = null,
)

@Serializable
data class InactiveUsersResponse(val users: List<InactiveUserDto> = emptyList())

@Serializable
data class DeleteAllResultDto(
    val deleted: Int = 0,
    val total: Int = 0,
    val failedUsers: List<InactiveUserDto> = emptyList(),
    val stopped: Boolean = false,
)

@Serializable
data class DeleteUserRequest(val userId: String, val isAnonymous: Boolean)

@Serializable
data class ExportFailedRequest(val users: List<InactiveUserDto> = emptyList())

// User backups (JSON)

@Serializable
data class BackupDayDto(
    val key: String,
    val date: Long,
    val drinkType: String? = null,
    val drinkingPlace: String? = null,
)

@Serializable
data class BackupDocumentDto(val path: String, val payload: String? = null)

@Serializable
data class BackupSnapshotDto(
    val user: InactiveUserDto,
    val uid: String? = null,
    val email: String? = null,
    val isAnonymous: Boolean = false,
    val days: List<BackupDayDto> = emptyList(),
    val documents: List<BackupDocumentDto> = emptyList(),
)

@Serializable
data class BackupEntryDto(
    val fileName: String,
    val deletedAt: Long,
    val user: InactiveUserDto,
    val snapshot: BackupSnapshotDto? = null,
)

@Serializable
data class BackupEntriesResponse(val entries: List<BackupEntryDto> = emptyList())

@Serializable
data class RestoreUserRequest(val entry: BackupEntryDto)

// Registry / auth cleanup

@Serializable
data class OrphanedRegistryUserDto(val email: String)

@Serializable
data class OrphanedRegistryResponse(
    val total: Int = 0,
    val users: List<OrphanedRegistryUserDto> = emptyList(),
)

@Serializable
data class RegistryRemoveAllRequest(val users: List<OrphanedRegistryUserDto> = emptyList())

// Lost data search

@Serializable
enum class ExpectedDrinkTypeDto {
    Any,
    Full,
    Half,
}

@Serializable
data class ExpectedDayDto(
    val date: LocalDate,
    val exact: Boolean = true,
    val dayTolerance: Int = 0,
    val drinkType: ExpectedDrinkTypeDto = ExpectedDrinkTypeDto.Any,
)

@Serializable
data class PeakMonthCriteriaDto(
    val month: LocalDate,
    val minDrinkDays: Int = 0,
    val maxDrinkDays: Int = 0,
    val minConsecutiveDays: Int = 0,
)

@Serializable
data class LowActivityPeriodDto(
    val fromMonth: LocalDate,
    val toMonth: LocalDate,
    val maxDrinkDaysPerMonth: Int,
)

@Serializable
data class LostDataSearchCriteriaDto(
    val startDate: LocalDate? = null,
    val startExact: Boolean = true,
    val startMonthTolerance: Int = 0,
    val endDate: LocalDate? = null,
    val endExact: Boolean = true,
    val endMonthTolerance: Int = 0,
    val expectedDays: List<ExpectedDayDto> = emptyList(),
    val collectionFilter: String = "",
    val peakMonth: PeakMonthCriteriaDto? = null,
    val lowActivityPeriod: LowActivityPeriodDto? = null,
)

@Serializable
data class FoundCollectionDto(
    val id: String,
    val totalDays: Int,
    val drinkDays: Int,
    val firstDate: LocalDate? = null,
    val lastDate: LocalDate? = null,
    val matchedExpectedDays: Int,
    val peakDrinkDays: Int = 0,
    val maxConsecutiveDays: Int = 0,
)

@Serializable
data class LostDataSearchRequest(val criteria: LostDataSearchCriteriaDto)

@Serializable
data class LostDataSearchResultDto(
    val collections: List<FoundCollectionDto> = emptyList(),
    val checkedCollections: Int = 0,
    val totalCollections: Int = 0,
    val stoppedByLimit: Boolean = false,
    val cachePartial: Boolean = false,
    val cacheCoveragePercent: Int = 100,
)

// Cache

@Serializable
data class CachePassRecordDto(
    val status: String,
    val manifestAt: Long? = null,
    val finishedAt: Long? = null,
    val readsUsed: Int = 0,
    val readsDay: Long = 0L,
    val readsToday: Int = 0,
    val stopReason: String? = null,
    val maxReads: Int = 0,
)

@Serializable
data class CacheCountsDto(
    val documentsTotal: Int = 0,
    val documentsDone: Int = 0,
    val documentsFailed: Int = 0,
    val calendarsTotal: Int = 0,
    val calendarsDone: Int = 0,
    val objectsTotal: Int = 0,
    val collectionsTotal: Int = 0,
    val collectionsDone: Int = 0,
)

@Serializable
data class ManifestObjectDto(
    val path: String,
    val parentPath: String? = null,
    val name: String,
    val kind: String,
    val priority: Int,
)

@Serializable
data class CachedDocumentDto(
    val path: String,
    val payload: String? = null,
    val payloadSkipped: Boolean = false,
)

@Serializable
data class CachedDayDto(
    val documentPath: String,
    val logicalUserId: String,
    val dayKey: String,
    val epochDay: Long,
    val drinkType: String? = null,
    val drinkingPlace: String? = null,
    val sourcePriority: Int = 0,
)

@Serializable
data class LogicalUserDto(
    val id: String,
    val uid: String? = null,
    val email: String? = null,
    val isAnonymous: Boolean = false,
    val hasLegacy: Boolean = false,
    val hasNew: Boolean = false,
)

@Serializable
data class CachedRegistryUserDto(
    val email: String,
    val uid: String? = null,
    val nickname: String = "",
    val locale: String = "",
    val token: String = "",
    val donations: Double = 0.0,
)

@Serializable
data class UserCalendarSummaryDto(
    val userId: String,
    val totalDays: Int = 0,
    val drinkDays: Int = 0,
    val lastDrinkDay: Long? = null,
)

@Serializable
data class CachedDocumentResponse(val document: CachedDocumentDto? = null)

@Serializable
data class CachedDocumentsResponse(val documents: List<CachedDocumentDto> = emptyList())

@Serializable
data class CachedDaysResponse(val days: List<CachedDayDto> = emptyList())

@Serializable
data class LogicalUsersResponse(val users: List<LogicalUserDto> = emptyList())

@Serializable
data class SummariesResponse(val summaries: List<UserCalendarSummaryDto> = emptyList())

@Serializable
data class CachedRegistryUserResponse(val user: CachedRegistryUserDto? = null)

@Serializable
data class SaveDocumentRequest(val path: String, val payload: String = "", val sizeBytes: Int = 0)

@Serializable
data class SaveDocumentMetadataRequest(val path: String, val sizeBytes: Int = 0)

@Serializable
data class ProjectDocumentRequest(val path: String, val payload: String)

@Serializable
data class DaysForUserRequest(val userId: String)

@Serializable
data class DeleteUserDataRequest(val userId: String, val email: String? = null, val uid: String? = null)

@Serializable
data class OpenPassRequest(val readsDay: Long, val readsToday: Int, val maxReads: Int)

@Serializable
data class UpdateReadsRequest(val readsUsed: Int, val readsToday: Int)

@Serializable
data class FinishPassRequest(
    val state: CachePassStateDto,
    val stopReason: CacheStopReasonDto? = null,
    val finishedAt: Long,
)

@Serializable
data class CachePassRecordResponse(val record: CachePassRecordDto? = null)

@Serializable
data class MarkDoneRequest(val path: String, val at: Long)

@Serializable
data class MarkFailedRequest(val path: String, val attempts: Int, val error: String, val at: Long)

@Serializable
data class LimitRequest(val limit: Int)

@Serializable
data class MarkStaleRequest(val olderThan: Long, val limit: Int)

@Serializable
data class ManifestObjectsResponse(val objects: List<ManifestObjectDto> = emptyList())

@Serializable
data class ManifestObjectResponse(val manifestObject: ManifestObjectDto? = null)

@Serializable
data class DeleteObjectsRequest(val paths: List<String> = emptyList())

@Serializable
data class CacheCountsResponse(val counts: CacheCountsDto = CacheCountsDto())

@Serializable
data class CachePassRecordResult(val record: CachePassRecordDto? = null)

// Local database backups

@Serializable
data class DatabaseBackupInfoDto(
    val exists: Boolean = false,
    val createdAt: Long = 0L,
    val recordCount: Int = 0,
)

@Serializable
data class DatabaseBackupInfoResponse(val info: DatabaseBackupInfoDto = DatabaseBackupInfoDto())

@Serializable
enum class DatabaseBackupTypeDto {
    Automatic,
    Manual,
}

@Serializable
data class RestoreBackupRequest(
    val type: DatabaseBackupTypeDto,
    val syncToFirebase: Boolean = false,
)

@Serializable
data class DatabaseRestoreResultResponse(val ok: Boolean = true)
