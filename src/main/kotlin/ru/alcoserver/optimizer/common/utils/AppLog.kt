package ru.alcoserver.optimizer.common.utils

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Единая точка вывода в терминал. Сообщения дублируются подписчикам
 * (например, журналу удаления), чтобы интерфейс видел тот же текст.
 */
object AppLog {
    private val listeners = MutableStateFlow<List<(String) -> Unit>>(emptyList())

    fun addListener(listener: (String) -> Unit) {
        listeners.value = listeners.value + listener
    }

    fun log(message: String) {
        println(message)
        listeners.value.forEach { listener -> listener(message) }
    }
}
