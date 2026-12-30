package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.utils.AppLog
import ru.alcoserver.optimizer.feature_scan.domain.models.InactiveUser
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanProgressState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * Общее состояние сканирования: прогресс, найденные пользователи и прогресс удаления.
 * Роли читают и обновляют его через этот класс, а не через отдельные копии.
 */
internal class ScanStateStore {
    val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val _progress = MutableStateFlow(ScanProgressState())
    private val _inactiveUsers = MutableStateFlow<List<InactiveUser>>(emptyList())
    private val _deletionProgress = MutableStateFlow(0 to 0)
    private val _deletionLog = MutableStateFlow<List<String>>(emptyList())

    init {
        AppLog.addListener { line -> appendLine(line) }
    }

    val progressFlow = _progress.asStateFlow()
    val inactiveUsersFlow = _inactiveUsers.asStateFlow()
    val deletionProgressFlow = _deletionProgress.asStateFlow()
    val deletionLogFlow = _deletionLog.asStateFlow()

    var progress: ScanProgressState
        get() = _progress.value
        set(value) {
            _progress.value = value
        }

    var inactiveUsers: List<InactiveUser>
        get() = _inactiveUsers.value
        set(value) {
            _inactiveUsers.value = value
        }

    var deletionProgress: Pair<Int, Int>
        get() = _deletionProgress.value
        set(value) {
            _deletionProgress.value = value
        }

    fun appendDeletionLog(line: String) {
        AppLog.log(line)
    }

    private fun appendLine(line: String) {
        _deletionLog.value = (_deletionLog.value + line).takeLast(MAX_DELETION_LOG_LINES)
    }

    private companion object {
        const val MAX_DELETION_LOG_LINES = 500
    }
}
