package ru.alcoserver.optimizer.common.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result

interface LocalStorageDataSource {
    fun getLastScanDate(): Result<Long, Error>
    fun setLastScanDate(date: Long): EmptyResult<Error>
    fun getReadsUsedToday(): Result<Int, Error>
    fun setReadsUsedToday(count: Int): EmptyResult<Error>
    fun clearProgress(): EmptyResult<Error>
}
