package ru.alcoserver.optimizer.common.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error

interface FirestoreFieldDataSource {
    suspend fun deleteField(path: String, field: String): EmptyResult<Error>
}
