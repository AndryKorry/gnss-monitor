package com.example.gnssmonitor.presentation.telemetry

import com.example.gnssmonitor.FakeLocationTelemetryRepository
import com.example.gnssmonitor.FakeSessionRepository
import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.usecase.ExportSessionEvalJsonlUseCase
import com.example.gnssmonitor.domain.usecase.ObserveLocationTelemetryUseCase
import com.example.gnssmonitor.domain.usecase.SessionUseCases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TelemetryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private var fakeNowMs = 1_700_000_000_000L
    private lateinit var locationRepo: FakeLocationTelemetryRepository
    private lateinit var sessionRepo: FakeSessionRepository
    private lateinit var viewModel: TelemetryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeNowMs = 1_700_000_000_000L
        locationRepo = FakeLocationTelemetryRepository(finePermissionGranted = true)
        sessionRepo = FakeSessionRepository()
        viewModel = TelemetryViewModel(
            observeLocationTelemetryUseCase = ObserveLocationTelemetryUseCase(locationRepo),
            sessionUseCases = SessionUseCases(sessionRepo),
            exportSessionEvalJsonlUseCase = ExportSessionEvalJsonlUseCase(
                sessionRepository = sessionRepo,
                ioDispatcher = testDispatcher
            ),
            clock = { fakeNowMs }
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitCallsCleanupHungSessions() = runTest(testDispatcher) {
        runCurrent()
        assertEquals(1, sessionRepo.cleanupCalls)
    }

    @Test
    fun testOnScreenStartDoesNotStartUpdatesWithoutActiveSession() = runTest(testDispatcher) {
        runCurrent()
        viewModel.onScreenStart()
        assertEquals(1, locationRepo.refreshCount)
        assertEquals(0, locationRepo.startCount)
    }

    @Test
    fun testToggleSessionRequiresPermission() = runTest(testDispatcher) {
        locationRepo.finePermissionGranted = false
        viewModel.toggleSession()
        runCurrent()

        assertNull(viewModel.historyState.value.activeSessionId)
        assertTrue(sessionRepo.startedSessions.isEmpty())
        assertEquals(0, locationRepo.startCount)
    }

    @Test
    fun testToggleSessionStartRecordAndStopFlow() = runTest(testDispatcher) {
        // Start session
        viewModel.toggleSession()
        runCurrent()

        val activeId = viewModel.historyState.value.activeSessionId
        assertNotNull(activeId)
        assertEquals(1, locationRepo.startCount)
        assertFalse(viewModel.historyState.value.canStopSession)

        // Emit telemetry while active -> should be recorded
        locationRepo.mutableState.value = LocationTelemetryState(hasFinePermission = true, isGpsEnabled = true)
        runCurrent()
        assertTrue(sessionRepo.recordedSamples.any { it.first == activeId })

        // Try stopping before 30s -> ignored
        viewModel.toggleSession()
        runCurrent()
        assertEquals(activeId, viewModel.historyState.value.activeSessionId)
        assertTrue(sessionRepo.stoppedSessions.isEmpty())

        // onScreenStart with active session restarts updates; onScreenStop does not stop updates
        viewModel.onScreenStart()
        assertEquals(2, locationRepo.startCount)
        viewModel.onScreenStop()
        assertEquals(0, locationRepo.stopCount)

        // Advance both fake wall clock and coroutine timer past 30s
        fakeNowMs += 31_000L
        advanceTimeBy(2.seconds)
        runCurrent()
        assertTrue(viewModel.historyState.value.canStopSession)
        assertEquals(0, viewModel.historyState.value.remainingSecondsToStop)

        // Stop session
        viewModel.toggleSession()
        runCurrent()
        assertNull(viewModel.historyState.value.activeSessionId)
        assertEquals(1, sessionRepo.stoppedSessions.size)
        assertEquals(1, locationRepo.stopCount)

        // onScreenStop with no active session stops updates
        viewModel.onScreenStop()
        assertEquals(2, locationRepo.stopCount)
    }

    @Test
    fun testSelectSessionLoadsAnomaliesSortsRiskySatellitesAndCollapses() = runTest(testDispatcher) {
        val sid = "SES-1"
        sessionRepo.startSession(sid, 1_000L)
        sessionRepo.samplesBySession[sid] = MutableStateFlow(
            listOf(
                // Normal satellite G1
                SatelliteSamplePoint(sessionId = sid, timestampMs = 10_000L, constellationType = 1, svid = 1, cn0DbHz = 35f, elevationDeg = 45f, azimuthDeg = 90f, usedInFix = true),
                SatelliteSamplePoint(sessionId = sid, timestampMs = 11_000L, constellationType = 1, svid = 1, cn0DbHz = 35f, elevationDeg = 45f, azimuthDeg = 90f, usedInFix = true),
                // Risky satellite E5 (low C/N0 + near anomaly)
                SatelliteSamplePoint(sessionId = sid, timestampMs = 10_000L, constellationType = 3, svid = 5, cn0DbHz = 20f, elevationDeg = 30f, azimuthDeg = 180f, usedInFix = false)
            )
        )
        sessionRepo.spoofingBySession[sid] = MutableStateFlow(
            listOf(
                SpoofingEventEntity(sessionId = sid, timestampMs = 10_500L, riskLevel = "HIGH_RISK", triggeredTypes = "MOCK_LOCATION")
            )
        )
        sessionRepo.cellularBySession[sid] = MutableStateFlow(
            listOf(
                CellularSampleEntity(
                    sessionId = sid, timestampMs = 10_000L, cellType = "LTE (4G)", isRegistered = true,
                    mcc = "255", mnc = "01", cellId = "555", areaCode = "10", pci = "2", arfcn = "100",
                    dbm = -80, rsrp = -82, rsrq = -8, rssnr = 15, timingAdvance = 1
                )
            )
        )
        runCurrent()

        viewModel.selectSession(sid)
        runCurrent()

        val state = viewModel.historyState.value
        assertEquals(sid, state.selectedSessionId)
        assertEquals(SpoofingRiskLevel.HIGH_RISK, state.sessionAnomalySummary.highestRiskLevel)
        assertEquals(1, state.sessionAnomalySummary.anomalyEventCount)
        assertEquals(setOf(10_500L), state.anomalyTimestampsMs)
        assertEquals(listOf("E5", "G1"), state.availableSatelliteKeys) // risky E5 sorted first
        assertEquals("E5", state.selectedSatelliteKey)
        assertEquals(1, state.sessionCellularSamples.size)

        // Select G1
        viewModel.selectSatellite("G1")
        assertEquals("G1", viewModel.historyState.value.selectedSatelliteKey)
        assertEquals(2, viewModel.historyState.value.satelliteSeries.size)

        // Tapping same session collapses it
        viewModel.selectSession(sid)
        runCurrent()
        assertNull(viewModel.historyState.value.selectedSessionId)
        assertTrue(viewModel.historyState.value.allSessionSamples.isEmpty())
    }

    @Test
    fun testOnPermissionResultStartsUpdatesOnlyIfSessionActive() = runTest(testDispatcher) {
        runCurrent()
        viewModel.onPermissionResult(true)
        assertEquals(1, locationRepo.refreshCount)
        assertEquals(0, locationRepo.startCount)

        viewModel.toggleSession()
        runCurrent()
        assertEquals(1, locationRepo.startCount)

        viewModel.onPermissionResult(true)
        assertEquals(2, locationRepo.startCount)

        // Cleanly stop session so elapsedTimerJob terminates
        fakeNowMs += 31_000L
        advanceTimeBy(2.seconds)
        runCurrent()
        viewModel.toggleSession()
        runCurrent()
    }

    @Test
    fun testExportSessionJsonlSuccessAndFailureAndClear() = runTest(testDispatcher) {
        val sid = "SES-EXP"
        sessionRepo.samplesBySession[sid] = MutableStateFlow(
            listOf(
                SatelliteSamplePoint(sessionId = sid, timestampMs = 1_000L, constellationType = 1, svid = 1, cn0DbHz = 35f, elevationDeg = 40f, azimuthDeg = 90f, usedInFix = true)
            )
        )

        var pickedFileName: String? = null
        viewModel.exportSessionJsonl(sid) { pickedFileName = it }
        runCurrent()
        assertEquals("gnss_eval_session_$sid.jsonl", pickedFileName)

        // Failure case
        sessionRepo.throwOnObserveSamples = IllegalStateException("Boom")
        viewModel.exportSessionJsonl(sid) { }
        runCurrent()
        assertTrue(viewModel.historyState.value.exportResult?.isFailure == true)

        viewModel.clearExportResult()
        assertNull(viewModel.historyState.value.exportResult)
    }
}
