package com.alcodb.optimizer.feature_scan.domain.repository

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupInfo
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupType

interface LocalDatabaseBackupRepository {
    suspend fun getManualBackupInfo(): Result<DatabaseBackupInfo, Error>
    suspend fun getAutomaticBackupInfo(): Result<DatabaseBackupInfo, Error>
    suspend fun createManualBackup(): Result<DatabaseBackupInfo, Error>
    suspend fun ensureAutomaticBackup(): Result<DatabaseBackupInfo, Error>
    suspend fun isAutomaticBackupDue(): Result<Boolean, Error>
    suspend fun restoreBackup(type: DatabaseBackupType, syncToFirebase: Boolean): EmptyResult<Error>
    suspend fun saveBackupToDownloads(): EmptyResult<Error>
    suspend fun validateBackupFile(file: BackupFile): EmptyResult<Error>
    suspend fun restoreBackupFromFile(file: BackupFile, syncToFirebase: Boolean): EmptyResult<Error>
}
