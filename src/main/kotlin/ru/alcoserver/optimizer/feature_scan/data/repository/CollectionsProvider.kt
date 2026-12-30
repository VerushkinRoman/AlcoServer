package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.data.datasource.ServiceCollections
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource

/**
 * Отдаёт список пользовательских коллекций из Firestore.
 */
internal class CollectionsProvider(
    private val scanDataSource: ScanDataSource,
) {
    suspend fun getCollections(): Result<List<String>, Error> =
        when (val fresh = scanDataSource.getAllCollections()) {
            is Result.Error -> fresh
            is Result.Success -> Result.Success(
                fresh.data.filterNot(ServiceCollections::isService).sorted(),
            )
        }
}
