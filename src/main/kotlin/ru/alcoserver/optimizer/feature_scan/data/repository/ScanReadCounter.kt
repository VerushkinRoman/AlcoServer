package ru.alcoserver.optimizer.feature_scan.data.repository

/**
 * Общий счётчик чтений прохода: учитывает каждое обращение к удалённой базе
 * в фазе манифеста и в фазе загрузки и не даёт превысить дневной лимит.
 */
internal class ScanReadCounter(
    initialReads: Int,
    val maxReads: Int,
    private val onRead: suspend (Int) -> Unit = {},
) {
    var readsUsed: Int = initialReads
        private set

    val isExhausted: Boolean
        get() = readsUsed >= maxReads

    suspend fun tryConsume(): Boolean {
        if (isExhausted) return false
        readsUsed += 1
        onRead(readsUsed)
        return true
    }
}
