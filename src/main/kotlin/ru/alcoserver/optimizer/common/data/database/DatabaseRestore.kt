package ru.alcoserver.optimizer.common.data.database

import app.cash.sqldelight.db.SqlDriver
import java.io.File

internal fun restoreDatabaseFromFile(
    driver: SqlDriver,
    backupFile: File,
    databaseFile: File,
    tables: List<String>,
): Boolean = try {
    if (!backupFile.exists() || backupFile.length() <= 0L) {
        false
    } else {
        val temp = File(databaseFile.parentFile, "${databaseFile.name}.restore.tmp")
        if (temp.exists()) temp.delete()
        backupFile.copyTo(temp, overwrite = true)
        File("${databaseFile.absolutePath}-wal").delete()
        File("${databaseFile.absolutePath}-shm").delete()
        if (databaseFile.exists()) databaseFile.delete()
        if (!temp.renameTo(databaseFile)) {
            temp.copyTo(databaseFile, overwrite = true)
            temp.delete()
        }
        databaseFile.exists() && databaseFile.length() > 0L
    }
} catch (_: Exception) {
    false
}
