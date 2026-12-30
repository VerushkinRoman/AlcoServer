package ru.alcoserver.optimizer.feature_scan.data.repository

/**
 * Правила отбора путей для манифеста кэша.
 *
 * В манифест входят только данные, нужные для оффлайн-поиска и копирования
 * календарей:
 * - легаси-коллекции пользователей (почта или uid) и их документ `Dates`;
 * - календари новой схемы `users/{uid}/data/Dates` и `anonymous_user/{uid}/data/Dates`;
 * - документы `email_index/{email}`.
 *
 * Остальные коллекции и документы считаются мёртвыми и в проходы не входят.
 */
internal object ManifestPaths {
    const val COLLECTION_USERS = "users"
    const val COLLECTION_ANONYMOUS = "anonymous_user"
    const val COLLECTION_EMAIL_INDEX = "email_index"
    const val SUBCOLLECTION_DATA = "data"
    const val DOCUMENT_DATES = "Dates"

    private val FIREBASE_UID = Regex("^[A-Za-z0-9]{28}$")

    fun isWantedRoot(name: String): Boolean =
        name == COLLECTION_USERS ||
            name == COLLECTION_ANONYMOUS ||
            name == COLLECTION_EMAIL_INDEX ||
            isLegacyCollection(name)

    fun isWantedPath(path: String): Boolean {
        val segments = path.split('/')
        return when (segments.size) {
            1 -> isWantedRoot(segments[0])
            2 -> segments[0] == COLLECTION_EMAIL_INDEX ||
                (segments[1] == DOCUMENT_DATES && isLegacyCollection(segments[0]))
            3 -> isUserRoot(segments[0]) && segments[2] == SUBCOLLECTION_DATA
            4 -> isUserRoot(segments[0]) &&
                segments[2] == SUBCOLLECTION_DATA &&
                segments[3] == DOCUMENT_DATES
            else -> false
        }
    }

    private fun isUserRoot(name: String): Boolean =
        name == COLLECTION_USERS || name == COLLECTION_ANONYMOUS

    private fun isLegacyCollection(name: String): Boolean =
        name.contains('@') || FIREBASE_UID.matches(name)
}
