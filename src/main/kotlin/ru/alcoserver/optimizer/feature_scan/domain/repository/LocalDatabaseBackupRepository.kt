package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.DatabaseBackupInfo
import ru.alcoserver.optimizer.feature_scan.domain.models.DatabaseBackupType
import java.io.File

interface LocalDatabaseBackupRepository {
    suspend fun getManualBackupInfo(): Result<DatabaseBackupInfo, Error>
    suspend fun getAutomaticBackupInfo(): Result<DatabaseBackupInfo, Error>
    suspend fun createManualBackup(): Result<DatabaseBackupInfo, Error>
    suspend fun ensureAutomaticBackup(): Result<DatabaseBackupInfo, Error>
    suspend fun isAutomaticBackupDue(): Result<Boolean, Error>
    suspend fun restoreBackup(type: DatabaseBackupType, syncToFirebase: Boolean): EmptyResult<Error>
    suspend fun saveBackupToDownloads(): EmptyResult<Error>
    suspend fun validateBackupFile(file: File): EmptyResult<Error>
    suspend fun restoreBackupFromFile(file: File, syncToFirebase: Boolean): EmptyResult<Error>
}
