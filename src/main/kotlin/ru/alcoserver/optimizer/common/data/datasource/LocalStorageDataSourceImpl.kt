package ru.alcoserver.optimizer.common.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.DataError
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result

class LocalStorageDataSourceImpl(
    private val settings: OptimizerSettings,
) : LocalStorageDataSource {
    override fun getLastScanDate(): Result<Long, Error> = read {
        settings.getLong(LAST_SCAN_DATE_KEY, 0L)
    }

    override fun setLastScanDate(date: Long): EmptyResult<Error> = write {
        settings[LAST_SCAN_DATE_KEY] = date
    }

    override fun getReadsUsedToday(): Result<Int, Error> = read {
        settings.getInt(READS_USED_KEY, 0)
    }

    override fun setReadsUsedToday(count: Int): EmptyResult<Error> = write {
        settings[READS_USED_KEY] = count
    }

    override fun clearProgress(): EmptyResult<Error> = write {
        settings.remove(LAST_SCAN_DATE_KEY)
        settings.remove(READS_USED_KEY)
    }

    private fun <T> read(block: () -> T): Result<T, Error> = try {
        Result.Success(block())
    } catch (_: Exception) {
        Result.Error(DataError.ReadError)
    }

    private fun write(block: () -> Unit): EmptyResult<Error> = try {
        block()
        EmptySuccessResult
    } catch (_: Exception) {
        Result.Error(DataError.WriteError)
    }

    companion object {
        private const val LAST_SCAN_DATE_KEY = "last_scan_date"
        private const val READS_USED_KEY = "reads_used_today"
    }
}
