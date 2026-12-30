package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.domain.utils.getOrNull
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSource
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedDay
import ru.alcoserver.optimizer.feature_scan.domain.models.CachedRegistryUser
import ru.alcoserver.optimizer.feature_scan.domain.models.LogicalUser
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * Роль проекций: разбирает payload документа и раскладывает его в дни, реестр
 * и логических пользователей. Ошибка разбора одного документа не прерывает проход.
 */
internal class CacheProjection(
    private val cache: ScanCacheDataSource,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun project(path: String, payload: String): EmptyResult<Error> {
        val segments = path.split('/')
        return when {
            isNewDates(segments) -> projectNewDates(
                path = path,
                uid = segments[1],
                isAnonymous = segments[0] == COLLECTION_ANONYMOUS,
                payload = payload,
            )

            isLegacyDates(segments) -> projectLegacyDates(
                path = path,
                root = segments[0],
                payload = payload,
            )

            path == REGISTRY_PATH -> projectRegistry(payload)

            isEmailIndex(segments) -> projectEmailIndex(
                email = segments[1],
                payload = payload,
            )

            segments.size == 2 && segments[0] == COLLECTION_USERS -> {
                registerUser(id = segments[1], uid = segments[1], email = null, isAnonymous = false, hasNew = true)
                EmptySuccessResult
            }

            segments.size == 2 && segments[0] == COLLECTION_ANONYMOUS -> {
                registerUser(
                    id = segments[1],
                    uid = segments[1],
                    email = null,
                    isAnonymous = true,
                    hasNew = true,
                )
                EmptySuccessResult
            }

            isLegacyDocument(segments) -> {
                registerUser(
                    id = segments[0].lowercase(),
                    uid = null,
                    email = segments[0].lowercase(),
                    isAnonymous = false,
                    hasLegacy = true,
                )
                EmptySuccessResult
            }

            else -> EmptySuccessResult
        }
    }

    private suspend fun projectNewDates(
        path: String,
        uid: String,
        isAnonymous: Boolean,
        payload: String,
    ): EmptyResult<Error> {
        registerUser(
            id = uid,
            uid = uid,
            email = null,
            isAnonymous = isAnonymous,
            hasNew = true,
        )
        return projectDays(path = path, logicalUserId = uid, priority = PRIORITY_NEW, payload = payload)
    }

    private suspend fun projectLegacyDates(
        path: String,
        root: String,
        payload: String,
    ): EmptyResult<Error> {
        val isEmail = root.contains('@')
        val userId = if (isEmail) root.lowercase() else root
        registerUser(
            id = userId,
            uid = if (isEmail) null else root,
            email = if (isEmail) root.lowercase() else null,
            isAnonymous = !isEmail,
            hasLegacy = true,
        )
        return projectDays(
            path = path,
            logicalUserId = userId,
            priority = if (isEmail) PRIORITY_LEGACY else PRIORITY_RAW_GUEST,
            payload = payload,
        )
    }

    private suspend fun projectDays(
        path: String,
        logicalUserId: String,
        priority: Int,
        payload: String,
    ): EmptyResult<Error> {
        // Повторное чтение не должно оставлять дни, которых больше нет в документе.
        cache.deleteDaysForDocument(path)
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            ?: return EmptySuccessResult
        var failure: Error? = null
        for ((key, value) in root) {
            val day = value as? JsonObject ?: continue
            val epochDay = (day["date"] as? JsonPrimitive)?.longOrNull
                ?: runCatching { LocalDate.parse(key).toEpochDays() }.getOrNull()
                ?: continue
            val drinkType = (day["drinkType"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            val drinkingPlace = (day["drinkingPlace"] as? JsonPrimitive)
                ?.contentOrNull
                ?.takeIf(String::isNotBlank)
            val result = cache.upsertDay(
                CachedDay(
                    documentPath = path,
                    logicalUserId = logicalUserId,
                    dayKey = key,
                    epochDay = epochDay,
                    drinkType = drinkType,
                    drinkingPlace = drinkingPlace,
                    sourcePriority = priority,
                ),
            )
            if (result is Result.Error) failure = result.error
        }
        return failure?.let { Result.Error(it) } ?: EmptySuccessResult
    }

    private suspend fun projectRegistry(payload: String): EmptyResult<Error> {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            ?: return EmptySuccessResult
        var failure: Error? = null
        for ((email, value) in root) {
            val entry = value as? JsonObject ?: continue
            val result = cache.upsertRegistryUser(
                CachedRegistryUser(
                    email = email.lowercase(),
                    uid = entry.string("uid"),
                    nickname = entry.string("nickname").orEmpty(),
                    locale = entry.string("locale").orEmpty(),
                    token = entry.string("token").orEmpty(),
                    donations = (entry["donations"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
                ),
            )
            if (result is Result.Error) failure = result.error
            registerUser(
                id = email.lowercase(),
                uid = entry.string("uid"),
                email = email.lowercase(),
                isAnonymous = false,
                hasLegacy = true,
            )
        }
        return failure?.let { Result.Error(it) } ?: EmptySuccessResult
    }

    private suspend fun projectEmailIndex(email: String, payload: String): EmptyResult<Error> {
        val root = runCatching { json.parseToJsonElement(payload) }.getOrNull()
            ?: return EmptySuccessResult
        val uid = (root as? JsonObject)?.string("uid")
            ?: (root as? JsonPrimitive)?.contentOrNull
            ?: return EmptySuccessResult
        if (uid.isBlank()) return EmptySuccessResult
        val normalizedEmail = email.lowercase()
        cache.setRegistryUid(email = normalizedEmail, uid = uid)
        registerUser(
            id = normalizedEmail,
            uid = uid,
            email = normalizedEmail,
            isAnonymous = false,
        )
        return EmptySuccessResult
    }

    private suspend fun registerUser(
        id: String,
        uid: String?,
        email: String?,
        isAnonymous: Boolean,
        hasLegacy: Boolean = false,
        hasNew: Boolean = false,
    ) {
        if (id.isBlank()) return
        val normalizedEmail = email?.lowercase()?.takeIf(String::isNotBlank)
        val existing = cache.logicalUsers().getOrNull().orEmpty()
        val matches = existing.filter { matchesIdentity(it, id, uid, normalizedEmail) }
        val primary = matches.firstOrNull { normalizedEmail != null && it.email == normalizedEmail }
            ?: matches.firstOrNull { uid != null && it.uid == uid }
            ?: matches.firstOrNull { it.id == id }
            ?: matches.firstOrNull()
        val targetId = normalizedEmail ?: primary?.email ?: uid ?: primary?.id ?: id
        val targetUid = uid ?: matches.firstNotNullOfOrNull { it.uid }
        val targetEmail = normalizedEmail ?: matches.firstNotNullOfOrNull { it.email }
        val mergedLegacy = hasLegacy || matches.any { it.hasLegacy }
        val mergedNew = hasNew || matches.any { it.hasNew }
        val mergedAnon = when {
            targetEmail != null -> false
            matches.isNotEmpty() -> matches.all { it.isAnonymous }
            else -> isAnonymous
        }
        for (duplicate in matches.filter { it.id != targetId }) {
            moveDays(from = duplicate.id, to = targetId)
            cache.deleteLogicalUser(duplicate.id)
        }
        cache.upsertLogicalUser(
            LogicalUser(
                id = targetId,
                uid = targetUid,
                email = targetEmail,
                isAnonymous = mergedAnon,
                hasLegacy = mergedLegacy,
                hasNew = mergedNew,
            ),
        )
    }

    private fun matchesIdentity(user: LogicalUser, id: String, uid: String?, email: String?): Boolean =
        (uid != null && user.uid == uid) ||
            (email != null && (user.email == email || user.id == email)) ||
            user.id == id

    private suspend fun moveDays(from: String, to: String) {
        val days = cache.daysForUser(from).getOrNull().orEmpty()
        for (day in days) {
            cache.upsertDay(day.copy(logicalUserId = to))
        }
        cache.deleteDaysForUser(from)
    }

    private fun isNewDates(segments: List<String>): Boolean =
        segments.size == 4 &&
            (segments[0] == COLLECTION_USERS || segments[0] == COLLECTION_ANONYMOUS) &&
            segments[2] == SUBCOLLECTION_DATA &&
            segments[3] == DOCUMENT_DATES

    private fun isLegacyDates(segments: List<String>): Boolean =
        segments.size == 2 && segments[1] == DOCUMENT_DATES

    private fun isEmailIndex(segments: List<String>): Boolean =
        segments.size == 2 && segments[0] == COLLECTION_EMAIL_INDEX

    private fun isLegacyDocument(segments: List<String>): Boolean =
        segments.size == 2 && segments[0].contains('@')

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)

    private companion object {
        const val COLLECTION_USERS = "users"
        const val COLLECTION_ANONYMOUS = "anonymous_user"
        const val COLLECTION_EMAIL_INDEX = "email_index"
        const val SUBCOLLECTION_DATA = "data"
        const val DOCUMENT_DATES = "Dates"
        const val REGISTRY_PATH = "Collection_of_all_users/Users"
        const val PRIORITY_LEGACY = 0
        const val PRIORITY_RAW_GUEST = 1
        const val PRIORITY_NEW = 2
    }

    suspend fun saveRegistryUser(user: CachedRegistryUser): EmptyResult<Error> =
        cache.upsertRegistryUser(user)
}
