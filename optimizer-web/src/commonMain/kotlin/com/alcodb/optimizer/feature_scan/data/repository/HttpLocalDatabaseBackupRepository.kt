package com.alcodb.optimizer.feature_scan.data.repository

import com.alcodb.optimizer.common.core.platform.downloadUrl
import com.alcodb.optimizer.common.data.network.ApiClient
import com.alcodb.optimizer.common.data.network.getResult
import com.alcodb.optimizer.common.data.network.postEmptyBody
import com.alcodb.optimizer.common.data.network.postResult
import com.alcodb.optimizer.common.data.network.uploadBackupFile
import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.EmptySuccessResult
import com.alcodb.optimizer.common.domain.utils.Error
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.common.domain.utils.map
import com.alcodb.optimizer.feature_scan.data.network.toDto
import com.alcodb.optimizer.feature_scan.data.network.toModel
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupInfo
import com.alcodb.optimizer.feature_scan.domain.models.DatabaseBackupType
import com.alcodb.optimizer.feature_scan.domain.repository.LocalDatabaseBackupRepository
import ru.alcoserver.optimizer.api.BoolResponse
import ru.alcoserver.optimizer.api.DatabaseBackupInfoResponse
import ru.alcoserver.optimizer.api.MessageResponse
import ru.alcoserver.optimizer.api.RestoreBackupRequest

internal class HttpLocalDatabaseBackupRepository(
    private val api: ApiClient,
) : LocalDatabaseBackupRepository {

    override suspend fun getManualBackupInfo(): Result<DatabaseBackupInfo, Error> =
        api.getResult<DatabaseBackupInfoResponse>("/admin/api/database/manual-backup-info")
            .map { it.info.toModel() }

    override suspend fun getAutomaticBackupInfo(): Result<DatabaseBackupInfo, Error> =
        api.getResult<DatabaseBackupInfoResponse>("/admin/api/database/auto-backup-info")
            .map { it.info.toModel() }

    override suspend fun createManualBackup(): Result<DatabaseBackupInfo, Error> =
        api.postResult<MessageResponse, DatabaseBackupInfoResponse>(
            "/admin/api/database/manual-backup",
            MessageResponse(),
        ).map { it.info.toModel() }

    override suspend fun ensureAutomaticBackup(): Result<DatabaseBackupInfo, Error> =
        api.postResult<MessageResponse, DatabaseBackupInfoResponse>(
            "/admin/api/database/ensure-auto-backup",
            MessageResponse(),
        ).map { it.info.toModel() }

    override suspend fun isAutomaticBackupDue(): Result<Boolean, Error> =
        api.getResult<BoolResponse>("/admin/api/database/auto-backup-due").map { it.value }

    override suspend fun restoreBackup(type: DatabaseBackupType, syncToFirebase: Boolean): EmptyResult<Error> =
        api.postEmptyBody("/admin/api/database/restore", RestoreBackupRequest(type.toDto(), syncToFirebase))

    override suspend fun saveBackupToDownloads(): EmptyResult<Error> {
        downloadUrl(api.url("/admin/api/database/backup/download"))
        return EmptySuccessResult
    }

    override suspend fun validateBackupFile(file: BackupFile): EmptyResult<Error> =
        api.uploadBackupFile("/admin/api/database/validate-upload", file)

    override suspend fun restoreBackupFromFile(file: BackupFile, syncToFirebase: Boolean): EmptyResult<Error> =
        api.uploadBackupFile(
            path = "/admin/api/database/restore-upload",
            file = file,
            query = "?syncToFirebase=$syncToFirebase",
        )
}
