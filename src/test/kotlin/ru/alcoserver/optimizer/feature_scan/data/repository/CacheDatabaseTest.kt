package ru.alcoserver.optimizer.feature_scan.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.db.OptimizerDatabase
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSourceImpl
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDocument
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.models.LogicalUser
import ru.alcoserver.optimizer.feature_scan.testing.TestDispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class CacheDatabaseTest {
    private fun database(): OptimizerDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        OptimizerDatabase.Schema.create(driver)
        return OptimizerDatabase(driver)
    }

    @Test
    fun projectionReadsNewLegacyAndRawSchemas() = runTest {
        val source = ScanCacheDataSourceImpl(database(), TestDispatchers())
        val projection = CacheProjection(source)

        projection.project(
            "users/u1/data/Dates",
            """{"2026-01-01":{"date":20454,"drinkType":"Full","drinkingPlace":"Bar"}}""",
        )
        projection.project("a@b.com/Dates", """{"2024-01-01":{"date":19723}}""")

        val newDays = source.daysForUser("u1")
        assertTrue(newDays is Result.Success)
        assertEquals("Full", newDays.data.single().drinkType)
        assertEquals("Bar", newDays.data.single().drinkingPlace)
        assertEquals(2, newDays.data.single().sourcePriority)

        val legacyDays = source.daysForUser("a@b.com")
        assertTrue(legacyDays is Result.Success)
        assertNull(legacyDays.data.single().drinkType)
        assertEquals(0, legacyDays.data.single().sourcePriority)
    }

    @Test
    fun emailIndexMergesLegacyAndNewUsersIntoOne() = runTest {
        val source = ScanCacheDataSourceImpl(database(), TestDispatchers())
        val projection = CacheProjection(source)

        projection.project(
            "users/u1/data/Dates",
            """{"2026-01-01":{"date":20454,"drinkType":"Full"}}""",
        )
        projection.project(
            "a@b.com/Dates",
            """{"2026-01-02":{"date":20455,"drinkType":"Half"}}""",
        )
        projection.project("email_index/a@b.com", """{"uid":"u1"}""")

        val users = (source.logicalUsers() as Result.Success).data
        assertEquals(1, users.size)
        val user = users.single()
        assertEquals("a@b.com", user.id)
        assertEquals("u1", user.uid)
        assertEquals("a@b.com", user.email)
        assertTrue(user.hasLegacy)
        assertTrue(user.hasNew)
        val days = (source.daysForUser("a@b.com") as Result.Success).data
        assertEquals(2, days.size)
        assertEquals(emptyList(), (source.daysForUser("u1") as Result.Success).data)
    }

    @Test
    fun deletingLegacyEmailSubtreeClearsLogicalUserAndRegistry() = runTest {
        val source = ScanCacheDataSourceImpl(database(), TestDispatchers())
        source.upsertLogicalUser(
            LogicalUser("a@b.com", null, "a@b.com", false, hasLegacy = true, hasNew = false),
        )
        source.upsertRegistryUser(CachedRegistryUser("a@b.com", null, "nick", "ru", "", 0.0))

        source.deleteDocumentSubtree("a@b.com")

        assertEquals(emptyList(), (source.logicalUsers() as Result.Success).data)
        assertNull((source.registryUser("a@b.com") as Result.Success).data)
    }

    @Test
    fun deletingEmailIndexClearsLogicalUserAndRegistry() = runTest {
        val source = ScanCacheDataSourceImpl(database(), TestDispatchers())
        source.upsertLogicalUser(
            LogicalUser("a@b.com", "u1", "a@b.com", false, hasLegacy = true, hasNew = true),
        )
        source.upsertRegistryUser(CachedRegistryUser("a@b.com", "u1", "nick", "ru", "", 0.0))

        source.deleteDocumentSubtree("email_index/a@b.com")

        assertEquals(emptyList(), (source.logicalUsers() as Result.Success).data)
        assertNull((source.registryUser("a@b.com") as Result.Success).data)
    }

    @Test
    fun resetClearsOnlyLocalCacheTables() = runTest {
        val source = ScanCacheDataSourceImpl(database(), TestDispatchers())
        source.upsertDocument(
            CachedDocument("users/u1/data/Dates", "{}", false),
            2,
        )
        CacheReset(source).reset()

        assertNull((source.document("users/u1/data/Dates") as Result.Success).data)
    }
}
