package ru.alcoserver.optimizer.feature_scan.domain.models

data class DatabaseBackupInfo(
    val exists: Boolean = false,
    val createdAt: Long = 0L,
    val recordCount: Int = 0,
)
