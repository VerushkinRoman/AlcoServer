package ru.alcoserver.optimizer.feature_scan.domain.models

import kotlinx.serialization.Serializable

@Serializable
data class BackupDay(
    val key: String,
    val date: Long,
    val drinkType: String? = null,
    val drinkingPlace: String? = null,
)

@Serializable
data class BackupDocument(
    val path: String,
    val payload: String? = null,
)

@Serializable
data class BackupSnapshot(
    val user: InactiveUser,
    val uid: String? = null,
    val email: String? = null,
    val isAnonymous: Boolean = false,
    val days: List<BackupDay> = emptyList(),
    val documents: List<BackupDocument> = emptyList(),
)

data class BackupEntry(
    val fileName: String,
    val deletedAt: Long,
    val user: InactiveUser,
    val snapshot: BackupSnapshot? = null,
)
