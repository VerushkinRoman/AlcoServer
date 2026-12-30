package com.alcodb.optimizer.common.domain.utils

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers as CoroutineDispatchers

interface Dispatchers {
    val main: CoroutineDispatcher
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val unconfined: CoroutineDispatcher
}

class DispatchersImpl : Dispatchers {
    override val main: CoroutineDispatcher = CoroutineDispatchers.Main
    override val io: CoroutineDispatcher = CoroutineDispatchers.Default
    override val default: CoroutineDispatcher = CoroutineDispatchers.Default
    override val unconfined: CoroutineDispatcher = CoroutineDispatchers.Unconfined
}
