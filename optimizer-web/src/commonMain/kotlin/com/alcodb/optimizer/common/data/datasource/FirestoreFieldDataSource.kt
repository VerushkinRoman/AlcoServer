package com.alcodb.optimizer.common.data.datasource

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error

interface FirestoreFieldDataSource {
    suspend fun deleteField(path: String, field: String): EmptyResult<Error>
}
