package ru.alcoserver.optimizer.feature_scan.data.repository

/**
 * Намерение пользователя относительно текущего прохода. Читается обоими
 * циклами (обход структуры и загрузка документов) перед каждой итерацией.
 */
internal enum class PassControlState {
    Running,
    StopRequested,
    PauseRequested,
}

internal class PassControl {
    @Volatile
    var state: PassControlState = PassControlState.Running
        private set

    fun requestStop() {
        state = PassControlState.StopRequested
    }

    fun requestPause() {
        state = PassControlState.PauseRequested
    }

    fun resume() {
        state = PassControlState.Running
    }
}
