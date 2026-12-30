package ru.alcoserver.optimizer.feature_scan.domain.repository

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.models.BackupEntry

interface BackupRepository {
    suspend fun getBackupEntries(): Result<List<BackupEntry>, Error>
    suspend fun restoreUser(entry: BackupEntry): EmptyResult<Error>
}
