package ru.alcoserver.optimizer.feature_scan.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import ru.alcoserver.optimizer.common.core.platform.PlatformConfiguration
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.db.OptimizerDatabase
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay
import ru.alcoserver.optimizer.feature_scan.domain.models.DatabaseBackupType
import ru.alcoserver.optimizer.feature_scan.testing.TestDispatchers
import ru.alcoserver.optimizer.feature_scan.testing.TestScanCache
import ru.alcoserver.optimizer.common.data.datasource.OptimizerSettings
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class DatabaseBackupServiceTest {
    @Test
    fun manualAndAutomaticBackupsAreSeparateAndAutoIsThrottled() = runTest {
        val dir = File(System.getProperty("java.io.tmpdir"), "alcodb-db-backup-test-${System.nanoTime()}")
        dir.mkdirs()
        try {
            val databaseFile = File(dir, "optimizer.db")
            val driver = JdbcSqliteDriver("jdbc:sqlite:${databaseFile.absolutePath}")
            OptimizerDatabase.Schema.create(driver)
            val configuration = PlatformConfiguration(
                isDebug = true,
                firebaseConfigPath = "",
                databasePath = databaseFile.absolutePath,
                databaseBackupDir = dir.absolutePath,
            )
            val cache = TestScanCache().apply {
                days += CachedDay("users/u1/data/Dates", "u1", "2026-01-01", 20454, "Full", null, 2)
                days += CachedDay("users/u1/data/Dates", "u1", "2026-01-02", 20455, "Half", null, 2)
            }
            var now = 1_000_000L
            val settings = OptimizerSettings(File(dir, "settings.properties"))
            val backupKeys = listOf(
                "database_auto_backup_at",
                "database_manual_backup_at",
                "database_manual_backup_records",
            )
            backupKeys.forEach { settings.remove(it) }
            val service = DatabaseBackupService(
                driver = driver,
                settings = settings,
                configuration = configuration,
                cache = cache,
                dispatchers = TestDispatchers(),
                now = { now },
            )

            val manual = service.createManualBackup()
            assertTrue(manual is Result.Success)
            assertEquals(2, manual.data.recordCount)
            assertTrue(File(dir, "optimizer.db.manual.bak").exists())
            assertTrue(!File(dir, "optimizer.db.auto.bak").exists())

            assertTrue(service.isAutomaticBackupDue() is Result.Success)
            assertEquals(true, (service.isAutomaticBackupDue() as Result.Success).data)

            val firstAuto = service.ensureAutomaticBackup()
            assertTrue(firstAuto is Result.Success)
            assertEquals(now, firstAuto.data.createdAt)
            val autoFile = File(dir, "optimizer.db.auto.bak")
            assertTrue(autoFile.exists())
            val firstModified = autoFile.lastModified()

            assertEquals(false, (service.isAutomaticBackupDue() as Result.Success).data)
            now += 30 * 60 * 1000L
            assertEquals(false, (service.isAutomaticBackupDue() as Result.Success).data)
            val secondAuto = service.ensureAutomaticBackup()
            assertTrue(secondAuto is Result.Success)
            assertEquals(firstModified, autoFile.lastModified())

            now += 31 * 60 * 1000L
            assertEquals(true, (service.isAutomaticBackupDue() as Result.Success).data)
            val thirdAuto = service.ensureAutomaticBackup()
            assertTrue(thirdAuto is Result.Success)
            assertEquals(now, thirdAuto.data.createdAt)

            val manualInfo = service.getManualBackupInfo()
            assertTrue(manualInfo is Result.Success)
            assertTrue(manualInfo.data.exists)
            assertEquals(2, manualInfo.data.recordCount)
            backupKeys.forEach { settings.remove(it) }
            driver.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun restoreReplacesDatabaseWithBackup() = runTest {
        val dir = File(System.getProperty("java.io.tmpdir"), "alcodb-db-restore-test-${System.nanoTime()}")
        dir.mkdirs()
        try {
            val databaseFile = File(dir, "optimizer.db")
            val driver = JdbcSqliteDriver("jdbc:sqlite:${databaseFile.absolutePath}")
            OptimizerDatabase.Schema.create(driver)
            val database = OptimizerDatabase(driver)
            val configuration = PlatformConfiguration(
                isDebug = true,
                firebaseConfigPath = "",
                databasePath = databaseFile.absolutePath,
                databaseBackupDir = dir.absolutePath,
            )
            val settings = OptimizerSettings(File(dir, "settings.properties"))
            listOf(
                "database_auto_backup_at",
                "database_manual_backup_at",
                "database_manual_backup_records",
            ).forEach { settings.remove(it) }
            val service = DatabaseBackupService(
                driver = driver,
                settings = settings,
                configuration = configuration,
                cache = TestScanCache(),
                dispatchers = TestDispatchers(),
            )
            database.cachedDayQueries.insertDay(
                document_path = "users/u1/data/Dates",
                logical_user_id = "u1",
                day_key = "2026-01-01",
                epoch_day = 20454,
                drink_type = "Full",
                drinking_place = null,
                source_priority = 2,
            )
            val backup = service.createManualBackup()
            assertTrue(backup is Result.Success)
            database.cachedDayQueries.deleteAllDays()
            database.cachedDayQueries.insertDay(
                document_path = "users/u2/data/Dates",
                logical_user_id = "u2",
                day_key = "2026-02-01",
                epoch_day = 20485,
                drink_type = "Half",
                drinking_place = null,
                source_priority = 2,
            )
            assertEquals(1L, database.cachedDayQueries.countDays().executeAsOne())

            val restored = service.restoreBackup(DatabaseBackupType.Manual, syncToFirebase = false)
            assertTrue(restored is Result.Success)
            val rows = database.cachedDayQueries.daysForUser("u1").executeAsList()
            assertEquals(1, rows.size)
            assertEquals("2026-01-01", rows.first().day_key)
            assertEquals(0, database.cachedDayQueries.daysForUser("u2").executeAsList().size)
        } finally {
            dir.deleteRecursively()
        }
    }
}
