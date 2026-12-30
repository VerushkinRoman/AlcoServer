package com.alcodb.optimizer.feature_scan.data.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import ru.alcoserver.optimizer.api.BackupDayDto
import ru.alcoserver.optimizer.api.BackupDocumentDto
import ru.alcoserver.optimizer.api.BackupEntryDto
import ru.alcoserver.optimizer.api.BackupSnapshotDto
import ru.alcoserver.optimizer.api.CacheCountsDto
import ru.alcoserver.optimizer.api.CachePassRecordDto
import ru.alcoserver.optimizer.api.CachePassStateDto
import ru.alcoserver.optimizer.api.CacheProgressDto
import ru.alcoserver.optimizer.api.CacheStopReasonDto
import ru.alcoserver.optimizer.api.CachedDayDto
import ru.alcoserver.optimizer.api.CachedDocumentDto
import ru.alcoserver.optimizer.api.CachedRegistryUserDto
import ru.alcoserver.optimizer.api.DatabaseBackupInfoDto
import ru.alcoserver.optimizer.api.DeleteAllResultDto
import ru.alcoserver.optimizer.api.DatabaseBackupTypeDto
import ru.alcoserver.optimizer.api.ExpectedDayDto
import ru.alcoserver.optimizer.api.ExpectedDrinkTypeDto
import ru.alcoserver.optimizer.api.FoundCollectionDto
import ru.alcoserver.optimizer.api.InactiveUserDto
import ru.alcoserver.optimizer.api.LogicalUserDto
import ru.alcoserver.optimizer.api.LostDataSearchCriteriaDto
import ru.alcoserver.optimizer.api.LostDataSearchResultDto
import ru.alcoserver.optimizer.api.LowActivityPeriodDto
import ru.alcoserver.optimizer.api.ManifestObjectDto
import ru.alcoserver.optimizer.api.OrphanedRegistryUserDto
import ru.alcoserver.optimizer.api.PeakMonthCriteriaDto
import ru.alcoserver.optimizer.api.RegistryDataDto
import ru.alcoserver.optimizer.api.ScanProgressDto
import ru.alcoserver.optimizer.api.UserCalendarSummaryDto
import com.alcodb.optimizer.feature_scan.domain.models.BackupDay
import com.alcodb.optimizer.feature_scan.domain.models.BackupDocument
import com.alcodb.optimizer.feature_scan.domain.models.BackupEntry
import com.alcodb.optimizer.feature_scan.domain.models.BackupSnapshot
import com.alcodb.optimizer.feature_scan.domain.models.CacheCounts
import com.alcodb.optimizer.feature_scan.domain.models.CachePassRecord
import com.alcodb.optimizer.feature_scan.domain.models.CachePassState
import com.alcodb.optimizer.feature_scan.domain.models.CacheProgress
import com.alcodb.optimizer.feature_scan.domain.models.CacheStopReason
import com.alcodb.optimizer.feature_scan.domain.models.CachedDay
import com.alcodb.optimizer.feature_scan.domain.models.CachedDocument
import com.alcodb.optimizer.feature_scan.domain.models.CachedRegistryUser
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupInfo
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupType
import com.alcodb.optimizer.feature_scan.domain.models.DeleteAllResult
import com.alcodb.optimizer.feature_scan.domain.models.ExpectedDay
import com.alcodb.optimizer.feature_scan.domain.models.ExpectedDrinkType
import com.alcodb.optimizer.feature_scan.domain.models.FoundCollection
import com.alcodb.optimizer.feature_scan.domain.models.InactiveUser
import com.alcodb.optimizer.feature_scan.domain.models.LogicalUser
import com.alcodb.optimizer.feature_scan.domain.models.LostDataSearchCriteria
import com.alcodb.optimizer.feature_scan.domain.models.LostDataSearchResult
import com.alcodb.optimizer.feature_scan.domain.models.LowActivityPeriod
import com.alcodb.optimizer.feature_scan.domain.models.ManifestObject
import com.alcodb.optimizer.feature_scan.domain.models.OrphanedRegistryUser
import com.alcodb.optimizer.feature_scan.domain.models.PeakMonthCriteria
import com.alcodb.optimizer.feature_scan.domain.models.RegistryData
import com.alcodb.optimizer.feature_scan.domain.models.UserCalendarSummary
import com.alcodb.optimizer.feature_scan.domain.repository.ScanProgressState

// ---- JSON <-> Firestore maps ----

fun jsonObjectToMap(obj: JsonObject): Map<String, Any?> =
    obj.mapValues { (_, value) -> jsonToValue(value) }

fun mapToJsonObject(map: Map<String, Any?>): JsonObject =
    JsonObject(map.mapValues { (_, value) -> valueToJson(value) })

private fun jsonToValue(element: JsonElement): Any? = when (element) {
    is JsonNull -> null
    is JsonObject -> element.mapValues { (_, value) -> jsonToValue(value) }
    is JsonArray -> element.map(::jsonToValue)
    is JsonPrimitive -> when {
        element.isString -> element.content
        else -> element.booleanOrNull ?: element.longOrNull ?: element.doubleOrNull ?: element.content
    }
}

private fun valueToJson(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to valueToJson(v) })
    is Iterable<*> -> JsonArray(value.map(::valueToJson))
    is Array<*> -> JsonArray(value.map(::valueToJson))
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    else -> JsonPrimitive(value.toString())
}

// ---- Scan progress ----

fun ScanProgressState.toDto(): ScanProgressDto = ScanProgressDto(
    isScanning = isScanning,
    isPaused = isPaused,
    isManifestPhase = isManifestPhase,
    objectsFound = objectsFound,
    calendarsFound = calendarsFound,
    manifestCollectionsProcessed = manifestCollectionsProcessed,
    manifestCollectionsTotal = manifestCollectionsTotal,
    manifestCurrentPath = manifestCurrentPath,
    collectionsTotal = collectionsTotal,
    collectionsProcessed = collectionsProcessed,
    readsUsed = readsUsed,
    maxReads = maxReads,
    lastScanDate = lastScanDate,
    canScanToday = canScanToday,
    isComplete = isComplete,
    isRefreshMode = isRefreshMode,
)

fun CacheProgress.toDto(): CacheProgressDto = CacheProgressDto(
    documentsTotal = documentsTotal,
    documentsDone = documentsDone,
    documentsFailed = documentsFailed,
    calendarsTotal = calendarsTotal,
    calendarsDone = calendarsDone,
    usersCount = usersCount,
    dayRecordsCount = dayRecordsCount,
    objectsFound = objectsFound,
    collectionsTotal = collectionsTotal,
    collectionsDone = collectionsDone,
    readsUsed = readsUsed,
    maxReads = maxReads,
    lastFullPassAt = lastFullPassAt,
    state = state.toDto(),
    stopReason = stopReason?.toDto(),
    isManifestPhase = isManifestPhase,
)

fun CachePassState.toDto(): CachePassStateDto = when (this) {
    CachePassState.Idle -> CachePassStateDto.Idle
    CachePassState.Manifest -> CachePassStateDto.Manifest
    CachePassState.Running -> CachePassStateDto.Running
    CachePassState.Paused -> CachePassStateDto.Paused
    CachePassState.Complete -> CachePassStateDto.Complete
    CachePassState.CompleteWithErrors -> CachePassStateDto.CompleteWithErrors
    CachePassState.Stopped -> CachePassStateDto.Stopped
}

fun CachePassStateDto.toModel(): CachePassState = when (this) {
    CachePassStateDto.Idle -> CachePassState.Idle
    CachePassStateDto.Manifest -> CachePassState.Manifest
    CachePassStateDto.Running -> CachePassState.Running
    CachePassStateDto.Paused -> CachePassState.Paused
    CachePassStateDto.Complete -> CachePassState.Complete
    CachePassStateDto.CompleteWithErrors -> CachePassState.CompleteWithErrors
    CachePassStateDto.Stopped -> CachePassState.Stopped
}

fun CacheStopReason.toDto(): CacheStopReasonDto = when (this) {
    CacheStopReason.DailyLimit -> CacheStopReasonDto.DailyLimit
    CacheStopReason.SuspectedLimit -> CacheStopReasonDto.SuspectedLimit
    CacheStopReason.PermissionDenied -> CacheStopReasonDto.PermissionDenied
    CacheStopReason.ServiceUnavailable -> CacheStopReasonDto.ServiceUnavailable
    CacheStopReason.UserStopped -> CacheStopReasonDto.UserStopped
}

fun CacheStopReasonDto.toModel(): CacheStopReason = when (this) {
    CacheStopReasonDto.DailyLimit -> CacheStopReason.DailyLimit
    CacheStopReasonDto.SuspectedLimit -> CacheStopReason.SuspectedLimit
    CacheStopReasonDto.PermissionDenied -> CacheStopReason.PermissionDenied
    CacheStopReasonDto.ServiceUnavailable -> CacheStopReason.ServiceUnavailable
    CacheStopReasonDto.UserStopped -> CacheStopReason.UserStopped
}

// ---- Users / deletion ----

fun RegistryData.toDto(): RegistryDataDto = RegistryDataDto(
    nickname = nickname,
    email = email,
    locale = locale,
    token = token,
    donations = donations,
)

fun RegistryDataDto.toModel(): RegistryData = RegistryData(
    nickname = nickname,
    email = email,
    locale = locale,
    token = token,
    donations = donations,
)

fun InactiveUser.toDto(): InactiveUserDto = InactiveUserDto(
    id = id,
    isAnonymous = isAnonymous,
    lastDrinkDate = lastDrinkDate,
    allDates = allDates,
    totalDays = totalDays,
    drinkDays = drinkDays,
    registryData = registryData?.toDto(),
)

fun InactiveUserDto.toModel(): InactiveUser = InactiveUser(
    id = id,
    isAnonymous = isAnonymous,
    lastDrinkDate = lastDrinkDate,
    allDates = allDates,
    totalDays = totalDays,
    drinkDays = drinkDays,
    registryData = registryData?.toModel(),
)

fun DeleteAllResult.toDto(): DeleteAllResultDto =
    DeleteAllResultDto(
        deleted = deleted,
        total = total,
        failedUsers = failedUsers.map { it.toDto() },
        stopped = stopped,
    )

// ---- User backups ----

fun BackupEntry.toDto(): BackupEntryDto = BackupEntryDto(
    fileName = fileName,
    deletedAt = deletedAt,
    user = user.toDto(),
    snapshot = snapshot?.toDto(),
)

fun BackupSnapshot.toDto(): BackupSnapshotDto = BackupSnapshotDto(
    user = user.toDto(),
    uid = uid,
    email = email,
    isAnonymous = isAnonymous,
    days = days.map { BackupDayDto(it.key, it.date, it.drinkType, it.drinkingPlace) },
    documents = documents.map { BackupDocumentDto(it.path, it.payload) },
)

fun BackupEntryDto.toModel(): BackupEntry = BackupEntry(
    fileName = fileName,
    deletedAt = deletedAt,
    user = user.toModel(),
    snapshot = snapshot?.toModel(),
)

fun BackupSnapshotDto.toModel(): BackupSnapshot = BackupSnapshot(
    user = user.toModel(),
    uid = uid,
    email = email,
    isAnonymous = isAnonymous,
    days = days.map { BackupDay(it.key, it.date, it.drinkType, it.drinkingPlace) },
    documents = documents.map { BackupDocument(it.path, it.payload) },
)

// ---- Registry cleanup ----

fun OrphanedRegistryUser.toDto(): OrphanedRegistryUserDto = OrphanedRegistryUserDto(email)

fun OrphanedRegistryUserDto.toModel(): OrphanedRegistryUser = OrphanedRegistryUser(email)

// ---- Lost data search ----

fun LostDataSearchCriteria.toDto(): LostDataSearchCriteriaDto = LostDataSearchCriteriaDto(
    startDate = startDate,
    startExact = startExact,
    startMonthTolerance = startMonthTolerance,
    endDate = endDate,
    endExact = endExact,
    endMonthTolerance = endMonthTolerance,
    expectedDays = expectedDays.map { ExpectedDayDto(it.date, it.exact, it.dayTolerance, it.drinkType.toDto()) },
    collectionFilter = collectionFilter,
    peakMonth = peakMonth?.let {
        PeakMonthCriteriaDto(it.month, it.minDrinkDays, it.maxDrinkDays, it.minConsecutiveDays)
    },
    lowActivityPeriod = lowActivityPeriod?.let {
        LowActivityPeriodDto(it.fromMonth, it.toMonth, it.maxDrinkDaysPerMonth)
    },
)

fun ExpectedDrinkType.toDto(): ExpectedDrinkTypeDto = when (this) {
    ExpectedDrinkType.Any -> ExpectedDrinkTypeDto.Any
    ExpectedDrinkType.Full -> ExpectedDrinkTypeDto.Full
    ExpectedDrinkType.Half -> ExpectedDrinkTypeDto.Half
}

fun ExpectedDrinkTypeDto.toModel(): ExpectedDrinkType = when (this) {
    ExpectedDrinkTypeDto.Any -> ExpectedDrinkType.Any
    ExpectedDrinkTypeDto.Full -> ExpectedDrinkType.Full
    ExpectedDrinkTypeDto.Half -> ExpectedDrinkType.Half
}

fun LostDataSearchCriteriaDto.toModel(): LostDataSearchCriteria = LostDataSearchCriteria(
    startDate = startDate,
    startExact = startExact,
    startMonthTolerance = startMonthTolerance,
    endDate = endDate,
    endExact = endExact,
    endMonthTolerance = endMonthTolerance,
    expectedDays = expectedDays.map { ExpectedDay(it.date, it.exact, it.dayTolerance, it.drinkType.toModel()) },
    collectionFilter = collectionFilter,
    peakMonth = peakMonth?.let {
        PeakMonthCriteria(it.month, it.minDrinkDays, it.maxDrinkDays, it.minConsecutiveDays)
    },
    lowActivityPeriod = lowActivityPeriod?.let {
        LowActivityPeriod(it.fromMonth, it.toMonth, it.maxDrinkDaysPerMonth)
    },
)

fun LostDataSearchResult.toDto(): LostDataSearchResultDto = LostDataSearchResultDto(
    collections = collections.map { it.toDto() },
    checkedCollections = checkedCollections,
    totalCollections = totalCollections,
    stoppedByLimit = stoppedByLimit,
    cachePartial = cachePartial,
    cacheCoveragePercent = cacheCoveragePercent,
)

fun FoundCollection.toDto(): FoundCollectionDto = FoundCollectionDto(
    id = id,
    totalDays = totalDays,
    drinkDays = drinkDays,
    firstDate = firstDate,
    lastDate = lastDate,
    matchedExpectedDays = matchedExpectedDays,
    peakDrinkDays = peakDrinkDays,
    maxConsecutiveDays = maxConsecutiveDays,
)

// ---- Cache ----

fun CachePassRecord.toDto(): CachePassRecordDto = CachePassRecordDto(
    status = status,
    manifestAt = manifestAt,
    finishedAt = finishedAt,
    readsUsed = readsUsed,
    readsDay = readsDay,
    readsToday = readsToday,
    stopReason = stopReason,
    maxReads = maxReads,
)

fun CacheCounts.toDto(): CacheCountsDto = CacheCountsDto(
    documentsTotal = documentsTotal,
    documentsDone = documentsDone,
    documentsFailed = documentsFailed,
    calendarsTotal = calendarsTotal,
    calendarsDone = calendarsDone,
    objectsTotal = objectsTotal,
    collectionsTotal = collectionsTotal,
    collectionsDone = collectionsDone,
)

fun ManifestObject.toDto(): ManifestObjectDto = ManifestObjectDto(
    path = path,
    parentPath = parentPath,
    name = name,
    kind = kind,
    priority = priority,
)

fun ManifestObjectDto.toModel(): ManifestObject = ManifestObject(
    path = path,
    parentPath = parentPath,
    name = name,
    kind = kind,
    priority = priority,
)

fun CachedDocument.toDto(): CachedDocumentDto = CachedDocumentDto(
    path = path,
    payload = payload,
    payloadSkipped = payloadSkipped,
)

fun CachedDay.toDto(): CachedDayDto = CachedDayDto(
    documentPath = documentPath,
    logicalUserId = logicalUserId,
    dayKey = dayKey,
    epochDay = epochDay,
    drinkType = drinkType,
    drinkingPlace = drinkingPlace,
    sourcePriority = sourcePriority,
)

fun LogicalUser.toDto(): LogicalUserDto = LogicalUserDto(
    id = id,
    uid = uid,
    email = email,
    isAnonymous = isAnonymous,
    hasLegacy = hasLegacy,
    hasNew = hasNew,
)

fun CachedRegistryUser.toDto(): CachedRegistryUserDto = CachedRegistryUserDto(
    email = email,
    uid = uid,
    nickname = nickname,
    locale = locale,
    token = token,
    donations = donations,
)

fun CachedRegistryUserDto.toModel(): CachedRegistryUser = CachedRegistryUser(
    email = email,
    uid = uid,
    nickname = nickname,
    locale = locale,
    token = token,
    donations = donations,
)

fun UserCalendarSummary.toDto(): UserCalendarSummaryDto = UserCalendarSummaryDto(
    userId = userId,
    totalDays = totalDays,
    drinkDays = drinkDays,
    lastDrinkDay = lastDrinkDay,
)

// ---- Local database backups ----

fun DatabaseBackupInfo.toDto(): DatabaseBackupInfoDto = DatabaseBackupInfoDto(
    exists = exists,
    createdAt = createdAt,
    recordCount = recordCount,
)

fun DatabaseBackupTypeDto.toModel(): DatabaseBackupType = when (this) {
    DatabaseBackupTypeDto.Automatic -> DatabaseBackupType.Automatic
    DatabaseBackupTypeDto.Manual -> DatabaseBackupType.Manual
}


// ---- Web: DTO -> Model для ответов сервера ----

fun ScanProgressDto.toModel(): ScanProgressState = ScanProgressState(
    isScanning = isScanning,
    isPaused = isPaused,
    isManifestPhase = isManifestPhase,
    objectsFound = objectsFound,
    calendarsFound = calendarsFound,
    manifestCollectionsProcessed = manifestCollectionsProcessed,
    manifestCollectionsTotal = manifestCollectionsTotal,
    manifestCurrentPath = manifestCurrentPath,
    collectionsTotal = collectionsTotal,
    collectionsProcessed = collectionsProcessed,
    readsUsed = readsUsed,
    maxReads = maxReads,
    lastScanDate = lastScanDate,
    canScanToday = canScanToday,
    isComplete = isComplete,
    isRefreshMode = isRefreshMode,
)

fun CacheProgressDto.toModel(): CacheProgress = CacheProgress(
    documentsTotal = documentsTotal,
    documentsDone = documentsDone,
    documentsFailed = documentsFailed,
    calendarsTotal = calendarsTotal,
    calendarsDone = calendarsDone,
    usersCount = usersCount,
    dayRecordsCount = dayRecordsCount,
    objectsFound = objectsFound,
    collectionsTotal = collectionsTotal,
    collectionsDone = collectionsDone,
    readsUsed = readsUsed,
    maxReads = maxReads,
    lastFullPassAt = lastFullPassAt,
    state = state.toModel(),
    stopReason = stopReason?.toModel(),
    isManifestPhase = isManifestPhase,
)

fun CachePassRecordDto.toModel(): CachePassRecord = CachePassRecord(
    status = status,
    manifestAt = manifestAt,
    finishedAt = finishedAt,
    readsUsed = readsUsed,
    readsDay = readsDay,
    readsToday = readsToday,
    stopReason = stopReason,
    maxReads = maxReads,
)

fun CacheCountsDto.toModel(): CacheCounts = CacheCounts(
    documentsTotal = documentsTotal,
    documentsDone = documentsDone,
    documentsFailed = documentsFailed,
    calendarsTotal = calendarsTotal,
    calendarsDone = calendarsDone,
    objectsTotal = objectsTotal,
    collectionsTotal = collectionsTotal,
    collectionsDone = collectionsDone,
)

fun CachedDocumentDto.toModel(): CachedDocument = CachedDocument(
    path = path,
    payload = payload,
    payloadSkipped = payloadSkipped,
)

fun CachedDayDto.toModel(): CachedDay = CachedDay(
    documentPath = documentPath,
    logicalUserId = logicalUserId,
    dayKey = dayKey,
    epochDay = epochDay,
    drinkType = drinkType,
    drinkingPlace = drinkingPlace,
    sourcePriority = sourcePriority,
)

fun LogicalUserDto.toModel(): LogicalUser = LogicalUser(
    id = id,
    uid = uid,
    email = email,
    isAnonymous = isAnonymous,
    hasLegacy = hasLegacy,
    hasNew = hasNew,
)

fun UserCalendarSummaryDto.toModel(): UserCalendarSummary = UserCalendarSummary(
    userId = userId,
    totalDays = totalDays,
    drinkDays = drinkDays,
    lastDrinkDay = lastDrinkDay,
)

fun DatabaseBackupInfoDto.toModel(): DatabaseBackupInfo = DatabaseBackupInfo(
    exists = exists,
    createdAt = createdAt,
    recordCount = recordCount,
)

fun DatabaseBackupType.toDto(): DatabaseBackupTypeDto = when (this) {
    DatabaseBackupType.Automatic -> DatabaseBackupTypeDto.Automatic
    DatabaseBackupType.Manual -> DatabaseBackupTypeDto.Manual
}


fun DeleteAllResultDto.toModel(): DeleteAllResult = DeleteAllResult(
    deleted = deleted,
    total = total,
    failedUsers = failedUsers.map { it.toModel() },
    stopped = stopped,
)


fun LostDataSearchResultDto.toModel(): LostDataSearchResult = LostDataSearchResult(
    collections = collections.map { it.toModel() },
    checkedCollections = checkedCollections,
    totalCollections = totalCollections,
    stoppedByLimit = stoppedByLimit,
    cachePartial = cachePartial,
    cacheCoveragePercent = cacheCoveragePercent,
)

fun FoundCollectionDto.toModel(): FoundCollection = FoundCollection(
    id = id,
    totalDays = totalDays,
    drinkDays = drinkDays,
    firstDate = firstDate,
    lastDate = lastDate,
    matchedExpectedDays = matchedExpectedDays,
    peakDrinkDays = peakDrinkDays,
    maxConsecutiveDays = maxConsecutiveDays,
)
