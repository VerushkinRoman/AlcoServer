package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import kotlinx.coroutines.withContext

/**
 * Поиск и удаление auth-пользователей без коллекции в базе.
 */
internal class AuthCleanupService(
    private val scanDataSource: ScanDataSource,
    private val dispatchers: Dispatchers,
    private val collections: CollectionsProvider,
) {
    suspend fun findOrphanedAuthUsers(): Result<List<String>, Error> = withContext(dispatchers.io) {
        try {
            AppLog.log("[AuthCheck] Reading collections...")
            val allCollections = when (val fetched = collections.getCollections()) {
                is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                is Result.Success -> fetched.data
            }
            val collectionIds = allCollections.toSet()
            AppLog.log("[AuthCheck] Total collections: ${allCollections.size}")

            AppLog.log("[AuthCheck] Listing Firebase Auth users...")
            val authRecords = when (val fetched = scanDataSource.listAllAuthUserRecords()) {
                is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                is Result.Success -> fetched.data
            }
            AppLog.log("[AuthCheck] Auth users: ${authRecords.size}")

            val newScheme = when (val loaded = scanDataSource.readNewSchemeIdentifiers()) {
                is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                is Result.Success -> loaded.data
            }
            val legacyIds = collectionIds.map { it.lowercase() }.toSet()
            val orphaned = mutableListOf<String>()
            for (record in authRecords) {
                val email = record.email
                if (email != null) {
                    val normalized = email.lowercase()
                    val uid = scanDataSource.getRegistryUserData(email).getOrNull()
                        ?.get("uid") as? String
                    if (normalized !in legacyIds &&
                        normalized !in newScheme.emails &&
                        (uid == null || uid !in newScheme.uids)
                    ) {
                        orphaned += email
                    }
                } else {
                    if (record.uid !in newScheme.uids) {
                        orphaned += record.uid
                    }
                }
            }
            AppLog.log("[AuthCheck] Auth users without collection: ${orphaned.size}")
            Result.Success(orphaned)
        } catch (e: Throwable) {
            AppLog.log("[AuthCheck] Error: ${e.message}")
            AppLog.log(e.stackTraceToString())
            Result.Error(ScanError.FailedToReadDatabase)
        }
    }

    suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> =
        withContext(dispatchers.io) {
            if (!isOrphaned(email)) {
                AppLog.log("[AuthCheck] $email no longer orphaned, skipped")
                return@withContext Result.Error(ScanError.UserNoLongerOrphaned)
            }
            when (val result = scanDataSource.deleteAuthUserByEmail(email)) {
                is Result.Error -> {
                    AppLog.log("[AuthCheck] Failed to delete $email: ${result.error}")
                    Result.Error(ScanError.FailedToDeleteUser)
                }
                is Result.Success -> {
                    AppLog.log("[AuthCheck] Deleted auth user: $email")
                    EmptySuccessResult
                }
            }
        }

    suspend fun deleteAuthUserByIdentifier(id: String): EmptyResult<Error> =
        withContext(dispatchers.io) {
            if (!isOrphaned(id)) {
                AppLog.log("[AuthCheck] $id no longer orphaned, skipped")
                return@withContext Result.Error(ScanError.UserNoLongerOrphaned)
            }
            val result = if (id.contains('@')) {
                scanDataSource.deleteAuthUserByEmail(id)
            } else {
                scanDataSource.deleteAuthUser(id)
            }
            when (result) {
                is Result.Error -> {
                    AppLog.log("[AuthCheck] Failed to delete $id: ${result.error}")
                    Result.Error(ScanError.FailedToDeleteUser)
                }
                is Result.Success -> {
                    AppLog.log("[AuthCheck] Deleted auth user: $id")
                    EmptySuccessResult
                }
            }
        }

    private suspend fun isOrphaned(id: String): Boolean {
        val newScheme = scanDataSource.readNewSchemeIdentifiers().getOrNull() ?: return false
        val collections = collections.getCollections().getOrNull() ?: return false
        val legacyIds = collections.map { it.lowercase() }.toSet()
        return if (id.contains('@')) {
            val normalized = id.lowercase()
            if (normalized in legacyIds) return false
            if (normalized in newScheme.emails) return false
            val uid = scanDataSource.getRegistryUserData(id).getOrNull()
                ?.get("uid") as? String
            if (uid != null && uid in newScheme.uids) return false
            true
        } else {
            id !in newScheme.uids
        }
    }
}