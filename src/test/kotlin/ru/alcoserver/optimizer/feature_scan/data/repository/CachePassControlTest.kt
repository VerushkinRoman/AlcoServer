package ru.alcoserver.optimizer.feature_scan.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.db.OptimizerDatabase
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSourceImpl
import ru.alcoserver.optimizer.feature_scan.data.datasource.recordValue
import ru.alcoserver.optimizer.feature_scan.domain.models.CachePassState
import ru.alcoserver.optimizer.feature_scan.domain.models.ManifestObject
import ru.alcoserver.optimizer.feature_scan.testing.TestDispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class CachePassControlTest {
    private fun cache(): ScanCacheDataSourceImpl {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        OptimizerDatabase.Schema.create(driver)
        return ScanCacheDataSourceImpl(OptimizerDatabase(driver), TestDispatchers())
    }

    @Test
    fun pausedRecordValueIsMapped() {
        assertEquals("paused", CachePassState.Paused.recordValue)
    }

    @Test
    fun progressUsesSavedReadLimit() = runTest {
        val cache = cache()
        cache.openPass(readsDay = 1L, readsToday = 0, maxReads = 40_000)
        val progress = (cache.readProgress() as Result.Success).data

        assertEquals(40_000, progress.maxReads)
    }

    @Test
    fun pauseKeepsQueueAndReads() = runTest {
        val cache = cache()
        cache.openPass(readsDay = 1L, readsToday = 7, maxReads = 1000)
        cache.insertManifestObject(document("users/u1/data/Dates"))

        cache.pausePass()
        val paused = (cache.readProgress() as Result.Success).data
        assertEquals(CachePassState.Paused, paused.state)
        assertTrue(paused.isPaused)
        assertEquals(7, paused.readsUsed)
        assertEquals(1, (cache.nextPending(limit = 5) as Result.Success).data.size)

        cache.resumePass()
        val resumed = (cache.readProgress() as Result.Success).data
        assertEquals(CachePassState.Running, resumed.state)
        assertFalse(resumed.isPaused)
    }

    @Test
    fun passGoesRunningPausedRunningCompleted() = runTest {
        val cache = cache()
        cache.openPass(readsDay = 1L, readsToday = 0, maxReads = 1000)
        assertEquals(CachePassState.Running, (cache.readProgress() as Result.Success).data.state)

        cache.pausePass()
        assertEquals(CachePassState.Paused, (cache.readProgress() as Result.Success).data.state)

        cache.resumePass()
        assertEquals(CachePassState.Running, (cache.readProgress() as Result.Success).data.state)

        cache.finishPass(CachePassState.Complete, stopReason = null, finishedAt = 42L)
        val completed = (cache.readProgress() as Result.Success).data
        assertEquals(CachePassState.Complete, completed.state)
        assertEquals(42L, completed.lastFullPassAt)
    }

    @Test
    fun migrationAddsMaxReadsColumn() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.execute(
            identifier = null,
            sql = "CREATE TABLE scan_pass (id INTEGER NOT NULL PRIMARY KEY, status TEXT NOT NULL, " +
                "started_at INTEGER NOT NULL, manifest_at INTEGER, finished_at INTEGER, " +
                "reads_used INTEGER NOT NULL DEFAULT 0, reads_day INTEGER NOT NULL, " +
                "reads_today INTEGER NOT NULL DEFAULT 0, stop_reason TEXT)",
            parameters = 0,
        )
        driver.execute(
            identifier = null,
            sql = "INSERT INTO scan_pass VALUES (1, 'running', 1, NULL, NULL, 3, 1, 3, NULL)",
            parameters = 0,
        )

        OptimizerDatabase.Schema.migrate(driver, 1L, OptimizerDatabase.Schema.version)

        val record = OptimizerDatabase(driver).scanPassQueries.currentPass().executeAsOne()
        assertEquals(0, record.max_reads)
        assertEquals(3, record.reads_used)
    }

    @Test
    fun purgeRemovesOnlyPhantomPaths() = runTest {
        val cache = cache()
        cache.insertManifestObject(collection("users/u1"))
        cache.insertManifestObject(collection("users/u1/settings"))
        cache.insertManifestObject(collection("users/u1/users/u1/settings"))
        cache.insertManifestObject(collection("users/u1/users/u1/data"))

        val removed = (ScanCacheRepositoryImpl(cache).purgePhantomObjects() as Result.Success).data

        assertEquals(2, removed)
        val paths = (cache.counts() as Result.Success).data
        assertEquals(2, paths.objectsTotal)
    }

    private suspend fun ScanCacheDataSourceImpl.readProgress() = CacheProgressReader(this).read()

    private fun collection(path: String) = ManifestObject(
        path = path,
        parentPath = path.substringBeforeLast('/', "").ifEmpty { null },
        name = path.substringAfterLast('/'),
        kind = "collection",
        priority = 10,
    )

    private fun document(path: String) = ManifestObject(
        path = path,
        parentPath = path.substringBeforeLast('/', "").ifEmpty { null },
        name = path.substringAfterLast('/'),
        kind = "document",
        priority = 0,
    )
}
