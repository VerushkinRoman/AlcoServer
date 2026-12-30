package ru.alcoserver.optimizer.feature_scan.data.repository

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import ru.alcoserver.optimizer.common.core.platform.PlatformConfiguration
import ru.alcoserver.optimizer.common.data.database.restoreDatabaseFromFile
import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.utils.getDownloadsDir
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.feature_scan.domain.models.DatabaseBackupInfo
import ru.alcoserver.optimizer.feature_scan.domain.models.DatabaseBackupType
import ru.alcoserver.optimizer.feature_scan.domain.repository.LocalDatabaseBackupRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import ru.alcoserver.optimizer.common.data.datasource.OptimizerSettings
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import java.sql.DriverManager
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import kotlin.time.Clock

internal class DatabaseBackupService(
    private val driver: SqlDriver,
    private val settings: OptimizerSettings,
    private val configuration: PlatformConfiguration,
    private val cache: ScanCacheRepository,
    private val dispatchers: Dispatchers,
    private val firestore: FirestoreDocumentDataSource? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : LocalDatabaseBackupRepository {
    private val json = Json { ignoreUnknownKeys = true }
    override suspend fun getManualBackupInfo(): Result<DatabaseBackupInfo, Error> =
        withContext(dispatchers.io) {
            try {
                Result.Success(manualInfo())
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToBackupDatabase)
            }
        }

    override suspend fun getAutomaticBackupInfo(): Result<DatabaseBackupInfo, Error> =
        withContext(dispatchers.io) {
            try {
                Result.Success(automaticInfo())
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToBackupDatabase)
            }
        }

    override suspend fun createManualBackup(): Result<DatabaseBackupInfo, Error> =
        withContext(dispatchers.io) {
            try {
                val createdAt = now()
                val records = cache.dayRecordCount().getOrNull() ?: 0
                val file = File(backupDir(), MANUAL_BACKUP_NAME)
                if (!createBackupFile(file)) return@withContext Result.Error(ScanError.FailedToBackupDatabase)
                settings[MANUAL_BACKUP_AT_KEY] = createdAt
                settings[MANUAL_BACKUP_RECORDS_KEY] = records
                Result.Success(
                    DatabaseBackupInfo(
                        exists = true,
                        createdAt = createdAt,
                        recordCount = records,
                    ),
                )
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToBackupDatabase)
            }
        }

    override suspend fun ensureAutomaticBackup(): Result<DatabaseBackupInfo, Error> =
        withContext(dispatchers.io) {
            try {
                val file = File(backupDir(), AUTO_BACKUP_NAME)
                val nowMs = now()
                val lastAt = settings.getLong(AUTO_BACKUP_AT_KEY, 0L)
                val elapsed = nowMs - lastAt
                if (file.exists() && file.length() > 0L && lastAt > 0L && elapsed in 0 until AUTO_BACKUP_INTERVAL_MS) {
                    return@withContext Result.Success(
                        DatabaseBackupInfo(
                            exists = true,
                            createdAt = lastAt,
                            recordCount = cache.dayRecordCount().getOrNull() ?: 0,
                        ),
                    )
                }
                val records = cache.dayRecordCount().getOrNull() ?: 0
                if (!createBackupFile(file)) return@withContext Result.Error(ScanError.FailedToBackupDatabase)
                settings[AUTO_BACKUP_AT_KEY] = nowMs
                settings[AUTO_BACKUP_RECORDS_KEY] = records
                Result.Success(
                    DatabaseBackupInfo(
                        exists = true,
                        createdAt = nowMs,
                        recordCount = records,
                    ),
                )
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToBackupDatabase)
            }
        }

    override suspend fun saveBackupToDownloads(): EmptyResult<Error> =
        withContext(dispatchers.io) {
            try {
                val dir = File(getDownloadsDir())
                if (!dir.exists() && !dir.mkdirs()) {
                    return@withContext Result.Error(ScanError.FailedToBackupDatabase)
                }
                val destination = File(dir, "optimizer_backup_${now()}.db")
                if (!createBackupFile(destination)) {
                    return@withContext Result.Error(ScanError.FailedToBackupDatabase)
                }
                Result.Success(Unit)
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToBackupDatabase)
            }
        }

    override suspend fun validateBackupFile(file: File): EmptyResult<Error> =
        withContext(dispatchers.io) {
            try {
                if (!file.exists() || file.length() <= 0L) {
                    return@withContext Result.Error(ScanError.FailedToRestoreDatabase)
                }
                val header = ByteArray(16)
                file.inputStream().use { stream ->
                    if (stream.read(header) != 16) {
                        return@withContext Result.Error(ScanError.FailedToRestoreDatabase)
                    }
                }
                if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") {
                    return@withContext Result.Error(ScanError.FailedToRestoreDatabase)
                }
                DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT 1 FROM cached_day LIMIT 1").use { cursor ->
                            while (cursor.next()) { }
                        }
                    }
                }
                Result.Success(Unit)
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToRestoreDatabase)
            }
        }

    override suspend fun restoreBackupFromFile(file: File, syncToFirebase: Boolean): EmptyResult<Error> =
        withContext(dispatchers.io) {
            try {
                val databaseFile = File(configuration.databasePath)
                if (!restoreDatabaseFromFile(driver, file, databaseFile, restoredTables)) {
                    return@withContext Result.Error(ScanError.FailedToRestoreDatabase)
                }
                if (syncToFirebase) {
                    val synced = syncDatesToFirebase()
                    if (synced is Result.Error) {
                        return@withContext Result.Error(ScanError.FailedToSyncRestoredDatabase)
                    }
                }
                Result.Success(Unit)
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToRestoreDatabase)
            }
        }

    override suspend fun isAutomaticBackupDue(): Result<Boolean, Error> =
        withContext(dispatchers.io) {
            try {
                val file = File(backupDir(), AUTO_BACKUP_NAME)
                val lastAt = settings.getLong(AUTO_BACKUP_AT_KEY, 0L)
                val elapsed = now() - lastAt
                val fresh = file.exists() && file.length() > 0L &&
                    lastAt > 0L && elapsed in 0 until AUTO_BACKUP_INTERVAL_MS
                Result.Success(!fresh)
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToBackupDatabase)
            }
        }

    override suspend fun restoreBackup(type: DatabaseBackupType, syncToFirebase: Boolean): EmptyResult<Error> =
        withContext(dispatchers.io) {
            try {
                val name = if (type == DatabaseBackupType.Automatic) AUTO_BACKUP_NAME else MANUAL_BACKUP_NAME
                val file = File(backupDir(), name)
                val databaseFile = File(configuration.databasePath)
                if (!restoreDatabaseFromFile(driver, file, databaseFile, restoredTables)) {
                    return@withContext Result.Error(ScanError.FailedToRestoreDatabase)
                }
                if (syncToFirebase) {
                    val synced = syncDatesToFirebase()
                    if (synced is Result.Error) {
                        return@withContext Result.Error(ScanError.FailedToSyncRestoredDatabase)
                    }
                }
                Result.Success(Unit)
            } catch (_: Exception) {
                Result.Error(ScanError.FailedToRestoreDatabase)
            }
        }

    private suspend fun syncDatesToFirebase(): EmptyResult<Error> {
        val remote = firestore ?: return Result.Error(ScanError.FailedToSyncRestoredDatabase)
        if (!remote.isInitialized()) return Result.Error(ScanError.FailedToSyncRestoredDatabase)
        for ((path, payload) in datesDocuments()) {
            val collection = path.substringBeforeLast('/', "")
            val document = path.substringAfterLast('/')
            if (collection.isBlank()) continue
            val data = parseDatesPayload(payload) ?: continue
            val saved = remote.setDocumentMerge(collection, document, data)
            if (saved is Result.Error) return Result.Error(ScanError.FailedToSyncRestoredDatabase)
        }
        return Result.Success(Unit)
    }

    private fun datesDocuments(): List<Pair<String, String>> {
        val documents = mutableListOf<Pair<String, String>>()
        driver.executeQuery(
            identifier = null,
            sql = "SELECT path, payload FROM cached_document WHERE path LIKE '%/Dates'",
            mapper = { cursor ->
                while (cursor.next().value) {
                    val path = cursor.getString(0)
                    val payload = cursor.getString(1)
                    if (path != null && payload != null) documents += path to payload
                }
                QueryResult.Unit
            },
            parameters = 0,
        )
        return documents
    }

    private fun parseDatesPayload(payload: String): Map<String, Any?>? = runCatching {
        val root = json.parseToJsonElement(payload).jsonObject
        root.mapValues { (_, value) -> jsonToValue(value) }
    }.getOrNull()

    private fun jsonToValue(element: JsonElement): Any? = when (element) {
        is JsonObject -> element.mapValues { (_, value) -> jsonToValue(value) }
        is JsonArray -> element.map(::jsonToValue)
        is JsonPrimitive -> when {
            element is JsonNull -> null
            element.isString -> element.content
            else -> element.booleanOrNull ?: element.longOrNull ?: element.doubleOrNull ?: element.content
        }
    }

    private fun automaticInfo(): DatabaseBackupInfo {
        val file = File(backupDir(), AUTO_BACKUP_NAME)
        if (!file.exists() || file.length() <= 0L) return DatabaseBackupInfo()
        val savedAt = settings.getLong(AUTO_BACKUP_AT_KEY, 0L)
        return DatabaseBackupInfo(
            exists = true,
            createdAt = if (savedAt > 0L) savedAt else file.lastModified(),
            recordCount = settings.getInt(AUTO_BACKUP_RECORDS_KEY, 0),
        )
    }

    private fun manualInfo(): DatabaseBackupInfo {
        val file = File(backupDir(), MANUAL_BACKUP_NAME)
        if (!file.exists() || file.length() <= 0L) return DatabaseBackupInfo()
        val savedAt = settings.getLong(MANUAL_BACKUP_AT_KEY, 0L)
        return DatabaseBackupInfo(
            exists = true,
            createdAt = if (savedAt > 0L) savedAt else file.lastModified(),
            recordCount = settings.getInt(MANUAL_BACKUP_RECORDS_KEY, 0),
        )
    }

    private fun backupDir(): File {
        val configured = configuration.databaseBackupDir.takeIf { it.isNotBlank() }?.let(::File)
        return configured ?: File(configuration.databasePath).parentFile ?: File(".")
    }

    private fun createBackupFile(destination: File): Boolean {
        val dir = destination.parentFile ?: return false
        if (!dir.exists() && !dir.mkdirs()) return false
        val temp = File(dir, "${destination.name}.tmp")
        if (temp.exists() && !temp.delete()) return false
        val copied = tryVacuumInto(temp) || copyDatabaseFile(temp)
        if (!copied || !temp.exists() || temp.length() <= 0L) {
            temp.delete()
            return false
        }
        if (destination.exists() && !destination.delete()) {
            temp.delete()
            return false
        }
        if (!temp.renameTo(destination)) {
            temp.copyTo(destination, overwrite = true)
            temp.delete()
        }
        return destination.exists() && destination.length() > 0L
    }

    private fun tryVacuumInto(destination: File): Boolean {
        val path = destination.absolutePath.replace("'", "''")
        return try {
            driver.execute(null, "VACUUM INTO '$path'", 0)
            destination.exists() && destination.length() > 0L
        } catch (_: Exception) {
            destination.delete()
            false
        }
    }

    private fun copyDatabaseFile(destination: File): Boolean {
        val source = File(configuration.databasePath)
        if (!source.exists()) return false
        return try {
            try {
                driver.execute(null, "PRAGMA wal_checkpoint(FULL)", 0)
            } catch (_: Exception) {
            }
            source.copyTo(destination, overwrite = true)
            destination.exists() && destination.length() > 0L
        } catch (_: Exception) {
            destination.delete()
            false
        }
    }

    private companion object {
        const val AUTO_BACKUP_NAME = "optimizer.db.auto.bak"
        const val MANUAL_BACKUP_NAME = "optimizer.db.manual.bak"
        const val AUTO_BACKUP_AT_KEY = "database_auto_backup_at"
        const val AUTO_BACKUP_RECORDS_KEY = "database_auto_backup_records"
        const val MANUAL_BACKUP_AT_KEY = "database_manual_backup_at"
        const val MANUAL_BACKUP_RECORDS_KEY = "database_manual_backup_records"
        const val AUTO_BACKUP_INTERVAL_MS = 60L * 60L * 1000L
        val restoredTables = listOf(
            "cached_day",
            "cached_document",
            "cached_registry_user",
            "logical_user",
            "scan_object",
            "scan_pass",
        )
    }
}
