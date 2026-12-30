package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.FirestoreDocumentDataSource
import ru.alcoserver.optimizer.common.data.datasource.FirestoreFieldDataSource
import ru.alcoserver.optimizer.common.data.models.DataDayData
import ru.alcoserver.optimizer.common.data.datasource.ServiceCollections
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.common.utils.getBackupDir
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.DeleteAllResult
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import ru.alcoserver.optimizer.feature_scan.domain.repository.CacheMirrorRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.CacheProjectionRepository
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import kotlinx.coroutines.delay
import kotlin.concurrent.Volatile
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.time.Clock

/**
 * Удаление коллекций, auth-записей и записей реестра с бэкапом.
 * Сначала выполняются все удалённые шаги, затем — write-through кэша.
 */
internal class UserDeletionService(
    private val scanDataSource: ScanDataSource,
    private val firestore: FirestoreDocumentDataSource,
    private val firestoreFields: FirestoreFieldDataSource,
    private val cache: CacheProjectionRepository,
    private val cacheMirror: CacheMirrorRepository,
    private val dispatchers: Dispatchers,
    private val state: ScanStateStore,
    private val backups: BackupService,
    private val json: Json,
) {
    private val detector = InactiveUserDetector()

    @Volatile
    private var stopRequested = false

    @Volatile
    private var paused = false

    fun pauseDeletion() {
        paused = true
    }

    fun resumeDeletion() {
        paused = false
    }

    fun stopDeletion() {
        stopRequested = true
        paused = false
    }

    suspend fun deleteAllInactiveUsers(): Result<DeleteAllResult, Error> =
        withContext(dispatchers.io) {
            stopRequested = false
            paused = false
            try {
                val users = state.inactiveUsers.filterNot { ServiceCollections.isService(it.id) }
                if (users.isEmpty()) {
                    return@withContext Result.Success(
                        DeleteAllResult(deleted = 0, total = 0, failedUsers = emptyList()),
                    )
                }

                val total = users.size
                state.deletionProgress = 0 to total
                state.appendDeletionLog("[Delete] Start: $total users")
                var deleted = 0
                var stopped = false
                val deletedIds = mutableSetOf<String>()
                val skippedIds = mutableSetOf<String>()
                val failedUsers = mutableListOf<InactiveUser>()

                                    for ((index, user) in users.withIndex()) {
                        if (stopRequested) {
                            stopped = true
                            state.appendDeletionLog("[Delete] Stopped by user")
                            break
                        }
                        val freshUser = refreshUserFromFirestore(user)
                        if (freshUser == null) {
                            skippedIds += user.id
                            state.appendDeletionLog(
                                "[Delete] ${user.id}: no longer inactive after fresh Firestore read, skipped",
                            )
                            state.deletionProgress = (index + 1) to total
                            delay(100)
                            continue
                        }
                        val targetUser = freshUser
                        if (stopRequested) {
                        stopped = true
                        state.appendDeletionLog("[Delete] Stopped by user")
                        break
                    }
                    if (paused) {
                        state.appendDeletionLog("[Delete] Paused")
                        while (paused && !stopRequested) delay(200)
                        if (stopRequested) {
                            stopped = true
                            state.appendDeletionLog("[Delete] Stopped by user")
                            break
                        }
                        state.appendDeletionLog("[Delete] Resumed")
                    }
                    val backupFailed = if (!targetUser.isAnonymous) {
                        when (val backup = backups.writeUser(targetUser)) {
                            is Result.Error -> {
                                failedUsers += user
                                state.appendDeletionLog(
                                    "[Delete] Backup failed for ${user.id}: ${backup.error}",
                                )
                                true
                            }
                            is Result.Success -> false
                        }
                    } else {
                        false
                    }
                    if (!backupFailed) {
                        when (val deleteResult = deleteRemoteUser(targetUser.id, targetUser.isAnonymous)) {
                            is Result.Success -> {
                                deleted++
                                deletedIds += user.id
                                state.appendDeletionLog("[Delete] Deleted ${user.id}")
                            }
                            is Result.Error -> {
                                failedUsers += user
                                state.appendDeletionLog(
                                    "[Delete] Failed to delete ${user.id}: ${deleteResult.error}",
                                )
                            }
                        }
                    }
                    state.deletionProgress = (index + 1) to total
                    delay(100)
                }

                val remainingUsers = state.inactiveUsers.filterNot { it.id in deletedIds || it.id in skippedIds }
                state.inactiveUsers = remainingUsers
                state.deletionProgress = 0 to 0
                state.appendDeletionLog(
                    "[Delete] Done: deleted=$deleted, failed=${failedUsers.size}, stopped=$stopped",
                )

                Result.Success(
                    DeleteAllResult(
                        deleted = deleted,
                        total = total,
                        failedUsers = failedUsers,
                        stopped = stopped,
                    ),
                )
            } catch (e: Exception) {
                state.appendDeletionLog("[Delete] deleteAllInactiveUsers ERROR: ${e.message}")
                AppLog.log(e.stackTraceToString())
                state.deletionProgress = 0 to 0
                Result.Error(ScanError.FailedToDeleteUser)
            }
        }

    suspend fun exportFailedUsers(users: List<InactiveUser>): Result<String, Error> =
        withContext(dispatchers.io) {
            try {
                val directory = File(getBackupDir()).apply { mkdirs() }
                val file = File(
                    directory,
                    "failed_users_${Clock.System.now().toEpochMilliseconds()}.csv",
                )
                file.writeText(buildFailedUsersCsv(users))
                state.appendDeletionLog("[Delete] Failed users exported: ${file.absolutePath}")
                Result.Success(file.absolutePath)
            } catch (e: Exception) {
                state.appendDeletionLog("[Delete] exportFailedUsers ERROR: ${e.message}")
                Result.Error(ScanError.FailedToExportUsers)
            }
        }

    suspend fun deleteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error> =
        withContext(dispatchers.io) {
            if (ServiceCollections.isService(userId)) {
                state.appendDeletionLog("[Delete] Refusing to delete service collection: $userId")
                return@withContext Result.Error(ScanError.FailedToDeleteUser)
            }
            try {
                val users = state.inactiveUsers
                val user = users.find { it.id == userId }
                if (user != null && !user.isAnonymous) {
                    val freshUser = refreshUserFromFirestore(user)
                    val backupUser = freshUser ?: user
                    val backup = backups.writeUser(backupUser)
                    if (backup is Result.Error) return@withContext backup
                }

                val deleteResult = deleteRemoteUser(userId, isAnonymous)
                if (deleteResult is Result.Error) {
                    state.appendDeletionLog("[Delete] Failed to delete $userId")
                    return@withContext Result.Error(ScanError.FailedToDeleteUser)
                }
                state.inactiveUsers = users.filter { it.id != userId }
                state.appendDeletionLog("[Delete] Deleted $userId")

                EmptySuccessResult
            } catch (e: Exception) {
                state.appendDeletionLog("[Delete] deleteUser($userId) ERROR: ${e.message}")
                AppLog.log(e.stackTraceToString())
                Result.Error(ScanError.FailedToDeleteUser)
            }
        }

    private suspend fun refreshUserFromFirestore(user: InactiveUser): InactiveUser? {
        val logical = cache.logicalUsers().getOrNull()
            ?.firstOrNull { it.id == user.id || it.uid == user.id || it.email == user.id }
        val uid = logical?.uid ?: if (user.isAnonymous) user.id else null
        val email = logical?.email ?: user.registryData?.email ?: user.id.takeIf { '@' in it }

        val roots = buildList {
            if (!uid.isNullOrBlank()) add(if (user.isAnonymous) "anonymous_user/$uid" else "users/$uid")
            if (!email.isNullOrBlank()) add(email)
            if (!uid.isNullOrBlank()) {
                add("Avatars/$uid")
                add("AvatarLarge/$uid")
            }
            if (!email.isNullOrBlank()) add("email_index/$email")
        }
        for (root in roots) {
            if (root.contains('/')) refreshDocumentTree(root) else refreshCollection(root)
        }

        val datePaths = buildList {
            if (!uid.isNullOrBlank()) {
                add("${if (user.isAnonymous) "anonymous_user" else "users"}/$uid/data/Dates")
            }
            if (!email.isNullOrBlank()) add("$email/Dates")
        }
        val dates = mutableMapOf<String, DataDayData>()
        for (path in datePaths) {
            parseDates(firestore.getDocumentByPath(path).getOrNull()).forEach { (key, value) ->
                dates.putIfAbsent(key, value)
            }
        }
        return detector.detect(collectionId = user.id, dates = dates, isAnonymous = user.isAnonymous)
    }

    private suspend fun refreshDocumentTree(path: String) {
        val data = firestore.getDocumentByPath(path).getOrNull()
        if (data != null) {
            val json = data.toJsonText()
            cacheMirror.saveDocument(path, json, json.length)
            if (path.endsWith("/Dates")) cache.projectDocument(path, json)
        }
        val subcollections = firestore.listSubcollections(path).getOrNull().orEmpty()
        for (subcollection in subcollections) {
            val documents = firestore.listDocumentsByPath(subcollection).getOrNull().orEmpty()
            for (document in documents) {
                refreshDocumentTree("$subcollection/$document")
            }
        }
    }

    private suspend fun refreshCollection(collection: String) {
        val documents = firestore.listDocumentsByPath(collection).getOrNull().orEmpty()
        for (document in documents) {
            refreshDocumentTree("$collection/$document")
        }
    }

    private fun parseDates(data: Map<String, Any>?): Map<String, DataDayData> {
        val result = mutableMapOf<String, DataDayData>()
        if (data == null) return result
        for ((key, value) in data) {
            val map = value as? Map<*, *> ?: continue
            val date = (map["date"] as? Number)?.toLong() ?: continue
            val drinkType = map["drinkType"] as? String
            result[key] = DataDayData(date = date, drinkType = drinkType)
        }
        return result
    }

    private suspend fun deleteRemoteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error> {
        fun fail(step: String, error: Error): EmptyResult<Error> {
            state.appendDeletionLog("[Delete] $userId: step '$step' failed: $error")
            return Result.Error(error)
        }
        val logical = cache.logicalUsers().getOrNull()
            ?.firstOrNull { it.id == userId || it.uid == userId || it.email == userId }
        val uid = logical?.uid ?: userId.takeIf { isAnonymous }
        val emails = linkedSetOf<String>()
        logical?.email?.takeIf { it.isNotBlank() }?.let(emails::add)
        if (!isAnonymous && userId.contains('@')) emails += userId
        if (uid != null) emails += avatarVersionEmails(uid)

        if (uid != null && isAllowedServiceDocument("${if (isAnonymous) "anonymous_user" else "users"}/$uid")) {
            val userPath = "${if (isAnonymous) "anonymous_user" else "users"}/$uid"
            val result = firestore.deleteDocumentSubtree(userPath)
            if (result is Result.Error) return fail("subtree $userPath", result.error)
        }
        if (uid != null && isAllowedServiceDocument("Avatars/$uid")) {
            val result = firestore.deleteDocumentSubtree("Avatars/$uid")
            if (result is Result.Error) return fail("subtree Avatars/$uid", result.error)
        }
        if (uid != null && isAllowedServiceDocument("AvatarLarge/$uid")) {
            val result = firestore.deleteDocumentSubtree("AvatarLarge/$uid")
            if (result is Result.Error) return fail("subtree AvatarLarge/$uid", result.error)
        }
        if (uid != null && isAllowedServiceDocument(AVATAR_VERSIONS_PATH)) {
            val result = firestoreFields.deleteField(AVATAR_VERSIONS_PATH, uid)
            if (result is Result.Error) return fail("field $AVATAR_VERSIONS_PATH.$uid", result.error)
        }

        for (email in emails) {
            if (isAllowedServiceDocument("email_index/$email")) {
                val result = firestore.deleteDocumentSubtree("email_index/$email")
                if (result is Result.Error) return fail("subtree email_index/$email", result.error)
            }
            val collectionResult = scanDataSource.deleteUserCollection(email)
            if (collectionResult is Result.Error) {
                return fail("collection $email", collectionResult.error)
            }
            val registryResult = scanDataSource.removeUserFromGlobalRegistry(email)
            if (registryResult is Result.Error) {
                return fail("registry $email", registryResult.error)
            }
            val authResult = scanDataSource.deleteAuthUserByEmail(email)
            if (authResult is Result.Error) return fail("auth $email", authResult.error)
        }

        if (isAnonymous && uid != null) {
            val result = scanDataSource.deleteAuthUser(uid)
            if (result is Result.Error) return fail("auth uid $uid", result.error)
        } else if (emails.isEmpty() && uid != null) {
            val result = scanDataSource.deleteAuthUser(uid)
            if (result is Result.Error) return fail("auth uid $uid", result.error)
        }

        val cacheResult = cache.deleteUserData(
            userId = logical?.id ?: userId,
            email = emails.firstOrNull(),
            uid = uid,
        )
        if (cacheResult is Result.Error) return fail("cache", cacheResult.error)
        if (uid != null) {
            cacheMirror.deleteDocumentSubtree("Avatars/$uid")
            cacheMirror.deleteDocumentSubtree("AvatarLarge/$uid")
        }
        for (email in emails) {
            cacheMirror.deleteDocumentByPath("email_index/$email")
        }
        return EmptySuccessResult
    }

    private suspend fun avatarVersionEmails(uid: String): Set<String> {
        val payload = cacheMirror.document(AVATAR_VERSIONS_PATH).getOrNull()?.payload ?: return emptySet()
        return runCatching {
            val root = json.parseToJsonElement(payload) as? JsonObject ?: return emptySet()
            collectEmails(root[uid])
        }.getOrDefault(emptySet())
    }

    private fun collectEmails(element: JsonElement?): Set<String> = when (element) {
        null, is JsonNull -> emptySet()
        is JsonPrimitive -> setOfNotNull(
            element.content.takeIf { element.isString && it.contains('@') && !it.contains(' ') },
        )
        is JsonArray -> element.flatMap(::collectEmails).toSet()
        is JsonObject -> element.values.flatMap(::collectEmails).toSet()
    }

    private fun isAllowedServiceDocument(path: String): Boolean {
        val parts = path.split('/')
        if (parts.size != 2 || parts[1].isBlank()) return false
        return parts[0] in ALLOWED_DOCUMENT_ROOTS
    }

    private companion object {
        const val AVATAR_VERSIONS_PATH = "Collection_of_all_users/AvatarVersions"
        val ALLOWED_DOCUMENT_ROOTS = setOf(
            "users",
            "anonymous_user",
            "email_index",
            "Avatars",
            "AvatarLarge",
            "Collection_of_all_users",
        )
    }
}

internal fun buildFailedUsersCsv(users: List<InactiveUser>): String = buildString {
    appendLine("user_id")
    users.forEach { user -> appendLine(csvCell(user.id)) }
}

private fun csvCell(value: String): String =
    if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"${value.replace("\"", "\"\"")}\""
    } else {
        value
    }
