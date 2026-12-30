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
        val escapedPath = backupFile.absolutePath.replace("'", "''")
        // Переносим данные через ATTACH: файл базы остаётся открытым, поэтому
        // на Windows не возникает блокировки удаления/переименования файла.
        driver.execute(null, "PRAGMA wal_checkpoint(FULL)", 0)
        for (table in tables) {
            driver.execute(null, "DELETE FROM $table", 0)
        }
        driver.execute(null, "ATTACH DATABASE '$escapedPath' AS backup_db", 0)
        for (table in tables) {
            driver.execute(null, "INSERT INTO $table SELECT * FROM backup_db.$table", 0)
        }
        driver.execute(null, "DETACH DATABASE backup_db", 0)
        true
    }
} catch (_: Exception) {
    try { driver.execute(null, "DETACH DATABASE backup_db", 0) } catch (_: Exception) { }
    false
}
