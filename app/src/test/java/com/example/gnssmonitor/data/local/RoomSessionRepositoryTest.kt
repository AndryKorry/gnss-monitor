package com.example.gnssmonitor.data.local

import com.example.gnssmonitor.FakeSessionDao
import com.example.gnssmonitor.domain.model.AnomalyType
import com.example.gnssmonitor.domain.model.CellInfoSnapshot
import com.example.gnssmonitor.domain.model.CellularTelemetryState
import com.example.gnssmonitor.domain.model.FixSnapshot
import com.example.gnssmonitor.domain.model.GnssSnapshot
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteInfo
import com.example.gnssmonitor.domain.model.SpoofingDetectionResult
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.model.SpoofingTrigger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomSessionRepositoryTest {

    private fun cell(cellId: String, registered: Boolean = true) = CellInfoSnapshot(
        cellType = "LTE (4G)",
        isRegistered = registered,
        mcc = "255",
        mnc = "01",
        cellId = cellId,
        areaCode = "100",
        pci = "10",
        arfcn = "1250",
        dbm = -80,
        rsrp = -85,
        rsrq = -10,
        rssnr = 15,
        timingAdvance = 1
    )

    @Test
    fun testStartStopAndCleanupHungSessions() = runTest {
        val dao = FakeSessionDao()
        val repo = RoomSessionRepository(dao)

        repo.startSession("s1", 1_000L)
        val active = repo.observeSessions().first().single()
        assertTrue(active.isActive)
        assertEquals(1_000L, active.startedAtMs)

        repo.stopSession("s1", 5_000L)
        val stopped = repo.observeSessions().first().single()
        assertFalse(stopped.isActive)
        assertEquals(5_000L, stopped.endedAtMs)

        repo.startSession("hung", 10_000L)
        repo.cleanupHungSessions()
        assertEquals(1, dao.closeHungCalls)
        val cleaned = repo.observeSessions().first().first { it.sessionId == "hung" }
        assertFalse(cleaned.isActive)
        assertEquals(10_000L, cleaned.endedAtMs)
    }

    @Test
    fun testRecordTelemetryPersistsSatellitesBatchedUniqueCellsAndSpoofingEvent() = runTest {
        val dao = FakeSessionDao()
        val repo = RoomSessionRepository(dao)
        repo.startSession("s1", 1_000L)

        val fusedFix = FixSnapshot(50.45, 30.52, 4f, 0f, 0f, 100.0, 2_000L, "fused", false)
        val gpsFix = FixSnapshot(50.46, 30.53, 6f, 1f, 90f, 101.0, 3_000L, "gps", true)
        val sat = SatelliteInfo(1, 7, 38f, 45f, 120f, true, true, true, 1575.42f)
        val telemetry = LocationTelemetryState(
            hasFinePermission = true,
            isGpsEnabled = true,
            fusedFix = fusedFix,
            gpsFix = gpsFix,
            gnss = GnssSnapshot(
                visibleSatellites = 1,
                usedInFixSatellites = 1,
                satellites = listOf(sat)
            ),
            cellular = CellularTelemetryState(
                hasPermission = true,
                registeredCell = cell("100"),
                neighboringCells = listOf(cell("100"), cell("200", registered = false)),
                cells = emptyList() // verifies fallback to registered + neighboring
            ),
            spoofingResult = SpoofingDetectionResult(
                riskLevel = SpoofingRiskLevel.HIGH_RISK,
                activeTriggers = listOf(
                    SpoofingTrigger(AnomalyType.MOCK_LOCATION, 1, 2, SpoofingRiskLevel.HIGH_RISK, "mock")
                )
            )
        )

        repo.recordTelemetrySample("s1", telemetry)

        val samples = repo.observeSessionSamples("s1").first()
        assertEquals(1, samples.size)
        val s = samples.single()
        assertEquals(2_000L, s.timestampMs) // prefers fusedFix timestamp
        assertEquals(1575.42f, s.carrierFrequencyMhz)
        assertEquals(50.45, s.fusedLat!!, 0.0001)
        assertEquals(50.46, s.gpsLat!!, 0.0001)

        // Batch insert called exactly once with 2 deduplicated cells
        assertEquals(1, dao.insertCellularBatchCalls)
        val savedCells = repo.observeSessionCellularSamples("s1").first()
        assertEquals(2, savedCells.size)
        assertEquals(setOf("100", "200"), savedCells.map { it.cellId }.toSet())

        val events = repo.observeSessionSpoofingEvents("s1").first()
        assertEquals(1, events.size)
        assertEquals("HIGH_RISK", events.single().riskLevel)
        assertEquals("MOCK_LOCATION", events.single().triggeredTypes)
        assertEquals("mock", events.single().detailSummary)
    }

    @Test
    fun testRecordNormalTelemetryDoesNotInsertSpoofingOrEmptyCellBatch() = runTest {
        val dao = FakeSessionDao()
        val repo = RoomSessionRepository(dao)
        repo.startSession("s1", 1_000L)

        val gpsOnlyFix = FixSnapshot(50.45, 30.52, 5f, 0f, 0f, 100.0, 4_000L, "gps", false)
        val telemetry = LocationTelemetryState(
            hasFinePermission = true,
            isGpsEnabled = true,
            gpsFix = gpsOnlyFix,
            gnss = GnssSnapshot(
                visibleSatellites = 1,
                usedInFixSatellites = 1,
                satellites = listOf(SatelliteInfo(3, 5, 32f, 30f, 90f, true, true, true, null))
            ),
            cellular = CellularTelemetryState(),
            spoofingResult = SpoofingDetectionResult(riskLevel = SpoofingRiskLevel.NORMAL)
        )

        repo.recordTelemetrySample("s1", telemetry)

        val samples = repo.observeSessionSamples("s1").first()
        assertEquals(4_000L, samples.single().timestampMs) // falls back to gpsFix timestamp
        assertEquals(0, dao.insertCellularBatchCalls)
        assertTrue(repo.observeSessionSpoofingEvents("s1").first().isEmpty())
    }
}
