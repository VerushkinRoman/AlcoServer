package com.alcodb.optimizer.feature_scan.presentation

import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenState
import com.alcodb.optimizer.feature_scan.testing.TestScanRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun pauseEventCallsRepositoryAndSetsPausedState() = runTest(dispatcher) {
        val repository = TestScanRepository()
        val viewModel = ScanViewModel(repository) {}

        viewModel.obtainEvent(ScanScreenEvent.OnPauseScan)
        advanceUntilIdle()

        assertEquals(1, repository.pauseScanCalls)
        val state = viewModel.viewStates().value
        assertTrue(state.isPaused)
        assertFalse(state.isScanning)
    }

    @Test
    fun resumeEventRestartsScan() = runTest(dispatcher) {
        val repository = TestScanRepository()
        val viewModel = ScanViewModel(repository) {}

        viewModel.obtainEvent(ScanScreenEvent.OnResumeScan)
        advanceUntilIdle()

        assertEquals(1, repository.resumeScanCalls)
        assertEquals(1, repository.startScanCalls)
        assertFalse(viewModel.viewStates().value.isPaused)
    }

    @Test
    fun messagesAreLoggedAndDialogToggles() = runTest(dispatcher) {
        val viewModel = ScanViewModel(TestScanRepository()) {}

        viewModel.obtainEvent(ScanScreenEvent.OnMessageLogged("first"))
        viewModel.obtainEvent(ScanScreenEvent.OnMessageLogged("second"))
        viewModel.obtainEvent(ScanScreenEvent.OnSessionMessagesClick)
        assertEquals(listOf("first", "second"), viewModel.viewStates().value.sessionMessages)
        assertTrue(viewModel.viewStates().value.isSessionMessagesDialogVisible)

        viewModel.obtainEvent(ScanScreenEvent.OnSessionMessagesDismiss)
        assertFalse(viewModel.viewStates().value.isSessionMessagesDialogVisible)
    }

    @Test
    fun stopEventCallsRepositoryAndLeavesScanning() = runTest(dispatcher) {
        val repository = TestScanRepository()
        val viewModel = ScanViewModel(repository) {}

        viewModel.obtainEvent(ScanScreenEvent.OnStopScan)
        advanceUntilIdle()

        assertEquals(1, repository.stopScanCalls)
        val state: ScanScreenState = viewModel.viewStates().value
        assertFalse(state.isScanning)
        assertFalse(state.isPaused)
    }
}
