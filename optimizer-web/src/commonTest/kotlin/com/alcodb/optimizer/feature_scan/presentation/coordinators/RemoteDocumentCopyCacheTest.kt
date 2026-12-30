package com.alcodb.optimizer.feature_scan.presentation.coordinators

import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.testing.TestFirestore
import com.alcodb.optimizer.feature_scan.testing.TestScanCache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class RemoteDocumentCopyCacheTest {
    @Test
    fun copyUpdatesFirestoreAndLocalCache() = runTest {
        val firestore = TestFirestore().apply {
            payloads = mapOf(
                "a@b.com/Dates" to mapOf(
                    "2026-01-01" to mapOf("date" to 20454L, "drinkType" to "Full"),
                ),
            )
        }
        val cache = TestScanCache()
        val coordinator = RemoteDocumentCopyCoordinator(firestore, cache)

        val result = coordinator.copy("a@b.com", "Dates", "users/u1/data", "Dates")

        assertTrue(result is Result.Success)
        assertEquals(1, firestore.mergeCalls.size)
        val target = cache.documents["users/u1/data/Dates"]
        assertTrue(target != null)
        assertTrue(target.payload?.contains("\"drinkType\":\"Full\"") == true)
    }
}
