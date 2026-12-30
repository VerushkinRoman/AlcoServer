package com.alcodb.optimizer.common.data.datasource

import com.alcodb.optimizer.common.domain.utils.EmptyResult
import com.alcodb.optimizer.common.domain.utils.Error

/**
 * Полный контракт удалённого хранилища. В веб-интерфейсе все вызовы идут
 * через серверный REST API `REST API сервера`.
 */
interface FirestoreDataSource :
    FirestoreDocumentDataSource,
    FirestoreFieldDataSource,
    FirebaseAuthDataSource,
    RegistryDataSource {
    suspend fun initialize(): EmptyResult<Error>
    fun isInitialized(): Boolean
    fun getReadCount(): Long
    fun resetReadCount()
}
