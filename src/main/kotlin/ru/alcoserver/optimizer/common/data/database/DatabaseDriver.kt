package ru.alcoserver.optimizer.common.data.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import ru.alcoserver.optimizer.db.OptimizerDatabase
import java.io.File

private const val DATABASE_NAME = "optimizer.db"

/**
 * Открывает SQLite-базу оптимизатора в каталоге данных сервера.
 * Если файла ещё нет — создаёт схему; если есть — применяет миграции.
 */
fun createDatabaseDriver(dataDir: File): SqlDriver {
    dataDir.mkdirs()
    val file = File(dataDir, DATABASE_NAME)
    file.parentFile?.mkdirs()
    val hasSchema = file.exists() && file.length() > 0L
    val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
    if (hasSchema) {
        driver.migrateIfNeeded()
    } else {
        OptimizerDatabase.Schema.create(driver)
    }
    driver.execute(null, "PRAGMA user_version = ${OptimizerDatabase.Schema.version}", 0)
    return driver
}

private fun SqlDriver.migrateIfNeeded() {
    val storedVersion = userVersion()
    val targetVersion = OptimizerDatabase.Schema.version
    if (storedVersion >= targetVersion) return
    // Базы, созданные до появления нумерации, считаются первой версией схемы.
    val fromVersion = if (storedVersion <= 0L) targetVersion - 1 else storedVersion
    OptimizerDatabase.Schema.migrate(this, fromVersion, targetVersion)
}

private fun SqlDriver.userVersion(): Long = executeQuery(
    identifier = null,
    sql = "PRAGMA user_version",
    mapper = { cursor ->
        QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L)
    },
    parameters = 0,
).value
