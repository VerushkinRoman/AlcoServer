package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.OrphanedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.repository.CacheProjectionRepository
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Поиск и удаление записей реестра без пользовательской коллекции.
 */
internal class RegistryCleanupService(
    private val scanDataSource: ScanDataSource,
    private val cache: CacheProjectionRepository,
    private val dispatchers: Dispatchers,
    private val collections: CollectionsProvider,
    private val backups: BackupService,
    private val json: Json,
) {
    suspend fun findOrphanedRegistryUsers(): Result<Pair<Int, List<OrphanedRegistryUser>>, Error> =
        withContext(dispatchers.io) {
            try {
                AppLog.log("[Actualize] Reading collections...")
                val allCollections = when (val fetched = collections.getCollections()) {
                    is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                    is Result.Success -> fetched.data
                }
                val collectionIds = allCollections.toSet()
                AppLog.log("[Actualize] Total collections: ${allCollections.size}")

                AppLog.log("[Actualize] Reading registry users...")
                val registryIds = when (val fetched = scanDataSource.getRegistryUserIds()) {
                    is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                    is Result.Success -> fetched.data
                }
                AppLog.log("[Actualize] Registry users: ${registryIds.size}")

                val newScheme = when (val loaded = scanDataSource.readNewSchemeIdentifiers()) {
                    is Result.Error -> return@withContext Result.Error(ScanError.FailedToReadDatabase)
                    is Result.Success -> loaded.data
                }
                val legacyIds = collectionIds.map { it.lowercase() }.toSet()
                val uidsByEmail = cache.logicalUsers().getOrNull().orEmpty()
                    .mapNotNull { user -> user.email?.let { it.lowercase() to user.uid } }
                    .toMap()
                val orphaned = registryIds.filter { email ->
                    val normalized = email.lowercase()
                    val uid = uidsByEmail[normalized] ?: cache.registryUser(normalized).getOrNull()?.uid
                    normalized !in legacyIds &&
                        normalized !in newScheme.emails &&
                        (uid == null || uid !in newScheme.uids)
                }
                AppLog.log("[Actualize] Orphaned (in registry, no collection): ${orphaned.size}")

                Result.Success(
                    registryIds.size to orphaned.map { OrphanedRegistryUser(email = it) },
                )
            } catch (e: Exception) {
                AppLog.log("[Actualize] Error: ${e.message}")
                Result.Error(ScanError.FailedToReadDatabase)
            }
        }

    suspend fun removeRegistryUser(email: String): EmptyResult<Error> = withContext(dispatchers.io) {
        when (val result = scanDataSource.removeUserFromGlobalRegistry(email)) {
            is Result.Error -> {
                AppLog.log("[Actualize] Failed to remove $email: ${result.error}")
                Result.Error(ScanError.FailedToDeleteUser)
            }
            is Result.Success -> {
                when (val cached = cache.deleteRegistryUser(email)) {
                    is Result.Error -> cached
                    is Result.Success -> {
                        AppLog.log("[Actualize] Removed from registry: $email")
                        EmptySuccessResult
                    }
                }
            }
        }
    }

    suspend fun removeAllOrphanedRegistryUsers(
        users: List<OrphanedRegistryUser>,
    ): EmptyResult<Error> = withContext(dispatchers.io) {
        try {
            if (users.isEmpty()) return@withContext EmptySuccessResult

            backups.write("registry_orphaned", json.encodeToString(users))

            var failure: Error? = null
            for (user in users) {
                when (val removed = scanDataSource.removeUserFromGlobalRegistry(user.email)) {
                    is Result.Error -> {
                        if (failure == null) failure = removed.error
                        AppLog.log("[Actualize] Failed to remove ${user.email}: ${removed.error}")
                    }
                    is Result.Success -> {
                        when (val cached = cache.deleteRegistryUser(user.email)) {
                            is Result.Error -> if (failure == null) failure = cached.error
                            is Result.Success -> Unit
                        }
                    }
                }
            }
            if (failure != null) return@withContext Result.Error(failure)
            AppLog.log("[Actualize] Removed ${users.size} orphaned registry users")
            EmptySuccessResult
        } catch (e: Exception) {
            AppLog.log("[Actualize] removeAllOrphanedRegistryUsers ERROR: ${e.message}")
            Result.Error(ScanError.FailedToDeleteUser)
        }
    }
}
