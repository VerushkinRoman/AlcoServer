package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.common.utils.getBackupDir
import ru.alcoserver.optimizer.common.utils.writeToFile
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.BackupDay
import ru.alcoserver.optimizer.feature_scan.domain.models.BackupDocument
import ru.alcoserver.optimizer.feature_scan.domain.models.BackupEntry
import ru.alcoserver.optimizer.feature_scan.domain.models.BackupSnapshot
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import ru.alcoserver.optimizer.feature_scan.domain.repository.CacheMirrorRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.CacheProjectionRepository
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import kotlin.time.Clock

/**
 * Файловые бэкапы: полный снимок из кэша перед удалением, чтение списка и восстановление.
 */
internal class BackupService(
    private val scanDataSource: ScanDataSource,
    private val firestore: FirestoreDocumentDataSource,
    private val cache: CacheMirrorRepository,
    private val projection: CacheProjectionRepository,
    private val dispatchers: Dispatchers,
    private val json: Json,
    private val backupDir: String = getBackupDir(),
) {
    fun write(prefix: String, payload: String) {
        val timestamp = Clock.System.now().toEpochMilliseconds()
        writeToFile("$backupDir/backup_${prefix}_$timestamp.json", payload)
    }

    suspend fun writeUser(user: InactiveUser): EmptyResult<Error> = try {
        val logical = projection.logicalUsers().getOrNull()
            ?.firstOrNull { it.id == user.id || it.uid == user.id || it.email == user.id }
        val uid = logical?.uid ?: if (user.isAnonymous) user.id else null
        val email = logical?.email ?: user.registryData?.email ?: user.id.takeIf { '@' in it }
        val days = projection.daysForUser(user.id).getOrNull().orEmpty().map { day ->
            BackupDay(
                key = day.dayKey,
                date = day.epochDay,
                drinkType = day.drinkType,
                drinkingPlace = day.drinkingPlace,
            )
        }
        val roots = buildList {
            if (!uid.isNullOrBlank()) {
                add(if (user.isAnonymous) "anonymous_user/$uid" else "users/$uid")
            }
            if (!email.isNullOrBlank()) add(email)
        }
        val documents = roots
            .flatMap { root -> cache.documentsUnder(root).getOrNull().orEmpty() }
            .distinctBy { it.path }
            .map { BackupDocument(path = it.path, payload = it.payload) }
        write(
            prefix = "user_${user.id}",
            payload = json.encodeToString(
                BackupSnapshot(
                    user = user,
                    uid = uid,
                    email = email,
                    isAnonymous = user.isAnonymous,
                    days = days,
                    documents = documents,
                ),
            ),
        )
        AppLog.log("[Backup] Snapshot for ${user.id}: ${days.size} days, ${documents.size} documents")
        EmptySuccessResult
    } catch (e: Exception) {
        AppLog.log("[Backup] writeUser ERROR for ${user.id}: ${e.message}")
        Result.Error(ScanError.FailedToDeleteUser)
    }

    suspend fun getBackupEntries(): Result<List<BackupEntry>, Error> = withContext(dispatchers.io) {
        val entries = mutableListOf<BackupEntry>()
        val dir = File(backupDir)
        if (!dir.exists()) return@withContext Result.Success(emptyList())

        val files = dir.listFiles { file ->
            file.extension == "json" && file.name.startsWith("backup_")
        } ?: emptyArray()

        for (file in files) {
            try {
                val content = file.readText()
                val timestamp = extractTimestampFromFileName(file.name)
                val snapshot = try {
                    json.decodeFromString<BackupSnapshot>(content)
                } catch (_: Exception) {
                    null
                }
                if (snapshot != null) {
                    entries.add(
                        BackupEntry(
                            fileName = file.name,
                            deletedAt = timestamp,
                            user = snapshot.user,
                            snapshot = snapshot,
                        ),
                    )
                    continue
                }
                val userList = try {
                    json.decodeFromString<List<InactiveUser>>(content)
                } catch (_: Exception) {
                    try {
                        listOf(json.decodeFromString<InactiveUser>(content))
                    } catch (_: Exception) {
                        emptyList()
                    }
                }

                for (user in userList) {
                    entries.add(
                        BackupEntry(
                            fileName = file.name,
                            deletedAt = timestamp,
                            user = user,
                        ),
                    )
                }
            } catch (_: Exception) {
            }
        }
        Result.Success(entries.sortedByDescending { it.deletedAt })
    }

    suspend fun restoreUser(entry: BackupEntry): EmptyResult<Error> = withContext(dispatchers.io) {
        try {
            val snapshot = entry.snapshot
            if (snapshot != null) restoreSnapshot(snapshot) else restoreLegacy(entry.user)
        } catch (e: Exception) {
            AppLog.log("[Restore] Failed to restore ${entry.user.id}: ${e.message}")
            Result.Error(ScanError.FailedToDeleteUser)
        }
    }

    private suspend fun restoreSnapshot(snapshot: BackupSnapshot): EmptyResult<Error> {
        val datesData = snapshot.days.associate { day ->
            day.key to buildMap<String, Any> {
                put("date", day.date)
                day.drinkType?.let { put("drinkType", it) }
                day.drinkingPlace?.let { put("drinkingPlace", it) }
            }
        }
        val targets = mutableListOf<Pair<String, String>>()
        if (!snapshot.uid.isNullOrBlank()) {
            val root = if (snapshot.isAnonymous) "anonymous_user" else "users"
            targets += "$root/${snapshot.uid}/data" to "Dates"
        } else {
            AppLog.log("[Restore] uid unknown for ${snapshot.user.id}, restoring legacy path only")
        }
        if (!snapshot.email.isNullOrBlank()) targets += snapshot.email to "Dates"
        if (targets.isEmpty()) {
            AppLog.log("[Restore] No target path for ${snapshot.user.id}")
            return Result.Error(ScanError.FailedToDeleteUser)
        }

        val datesPayload = buildDatesPayload(datesData)
        for ((collection, document) in targets) {
            val path = "$collection/$document"
            when (val result = firestore.setDocumentMerge(collection, document, datesData)) {
                is Result.Error -> return result
                is Result.Success -> saveCachedDates(path, datesPayload)
            }
        }

        val registryData = snapshot.user.registryData
        val registryEmail = snapshot.email ?: registryData?.email
        val uid = snapshot.uid
        if (registryData != null && registryEmail != null) {
            val registryMap = mapOf(
                "nickname" to registryData.nickname,
                "email" to registryData.email,
                "locale" to registryData.locale,
                "token" to registryData.token,
                "donations" to registryData.donations,
            )
            when (val result = scanDataSource.restoreUserRegistryData(registryEmail, registryMap)) {
                is Result.Error -> return result
                is Result.Success -> projection.saveRegistryUser(
                    CachedRegistryUser(
                        email = registryEmail,
                        uid = uid,
                        nickname = registryData.nickname,
                        locale = registryData.locale,
                        token = registryData.token,
                        donations = registryData.donations,
                    ),
                )
            }
        }

        if (!uid.isNullOrBlank() && !snapshot.email.isNullOrBlank()) {
            val indexPayload = buildJsonObject { put("uid", uid) }.toString()
            when (
                val result = firestore.setDocumentMerge(
                    "email_index",
                    snapshot.email,
                    mapOf("uid" to uid),
                )
            ) {
                is Result.Error -> return result
                is Result.Success -> {
                    cache.saveDocument("email_index/${snapshot.email}", indexPayload, indexPayload.length)
                    projection.projectDocument("email_index/${snapshot.email}", indexPayload)
                }
            }
        }

        if (snapshot.uid.isNullOrBlank()) {
            AppLog.log("[Restore] Warning: restored ${snapshot.user.id} without uid")
        }
        AppLog.log("[Restore] Restored snapshot for ${snapshot.user.id}: ${datesData.size} entries")
        return EmptySuccessResult
    }

    private suspend fun restoreLegacy(user: InactiveUser): EmptyResult<Error> {
        val datesData = user.allDates.mapValues { (_, epochDays) -> mapOf("date" to epochDays) }
        val datesResult = scanDataSource.restoreUserDates(user.id, datesData)
        if (datesResult is Result.Error) return Result.Error(ScanError.FailedToDeleteUser)
        val datesPayload = buildDatesPayload(datesData)
        saveCachedDates("${user.id}/Dates", datesPayload)
        AppLog.log("[Restore] Restored dates for ${user.id}: ${datesData.size} entries")

        val regData = user.registryData
        if (regData != null) {
            val registryMap = mapOf(
                "nickname" to regData.nickname,
                "email" to regData.email,
                "locale" to regData.locale,
                "token" to regData.token,
                "donations" to regData.donations,
            )
            val registryResult = scanDataSource.restoreUserRegistryData(regData.email, registryMap)
            if (registryResult is Result.Error) return Result.Error(ScanError.FailedToDeleteUser)
            projection.saveRegistryUser(
                CachedRegistryUser(
                    email = regData.email,
                    uid = null,
                    nickname = regData.nickname,
                    locale = regData.locale,
                    token = regData.token,
                    donations = regData.donations,
                ),
            )
            AppLog.log("[Restore] Restored registry data for ${regData.email}")
        }
        return EmptySuccessResult
    }

    private fun buildDatesPayload(datesData: Map<String, Map<String, Any>>): String =
        buildJsonObject {
            datesData.forEach { (key, fields) ->
                put(
                    key,
                    buildJsonObject {
                        fields.forEach { (field, value) ->
                            when (value) {
                                is Long -> put(field, value)
                                is Int -> put(field, value)
                                is String -> put(field, value)
                            }
                        }
                    },
                )
            }
        }.toString()

    private suspend fun saveCachedDates(path: String, payload: String) {
        cache.saveDocument(path, payload, payload.length)
        projection.projectDocument(path, payload)
    }

    private fun extractTimestampFromFileName(fileName: String): Long {
        val regex = Regex("""backup_.*?_(\d+)\.json""")
        return regex.find(fileName)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    }
}
