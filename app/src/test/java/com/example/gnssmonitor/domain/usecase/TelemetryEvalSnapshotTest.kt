package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.toJsonL
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TelemetryEvalSnapshotTest {

    private lateinit var useCase: BuildTelemetryEvalSnapshotsUseCase

    @Before
    fun setUp() {
        useCase = BuildTelemetryEvalSnapshotsUseCase()
    }

    @Test
    fun testEmptySessionReturnsEmptyList() {
        val result = useCase("session_123", emptyList(), emptyList(), emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun testAggregationAndAnonymization() {
        val now = 1000000L
        val samples = listOf(
            SatelliteSamplePoint(
                id = 1L,
                sessionId = "session_123",
                timestampMs = now,
                constellationType = 1, // GPS
                svid = 5,
                cn0DbHz = 35.0f,
                elevationDeg = 45.0f,
                azimuthDeg = 90.0f,
                usedInFix = true,
                visibleSatellites = 10,
                usedInFixSatellites = 8,
                fusedLat = 50.45,
                fusedLon = 30.52,
                gpsLat = 50.451,
                gpsLon = 50.451,
                carrierFrequencyMhz = 1575.42f
            ),
            SatelliteSamplePoint(
                id = 2L,
                sessionId = "session_123",
                timestampMs = now + 200,
                constellationType = 3, // Galileo
                svid = 12,
                cn0DbHz = 45.0f,
                elevationDeg = 30.0f,
                azimuthDeg = 120.0f,
                usedInFix = true,
                visibleSatellites = 10,
                usedInFixSatellites = 8,
                fusedLat = 50.45,
                fusedLon = 30.52,
                gpsLat = 50.451,
                gpsLon = 50.451,
                carrierFrequencyMhz = 1176.45f
            )
        )

        val cellular = listOf(
            CellularSampleEntity(
                id = 1L,
                sessionId = "session_123",
                timestampMs = now,
                cellType = "LTE (4G)",
                isRegistered = true,
                mcc = "255",
                mnc = "01",
                cellId = "123456",
                areaCode = "789",
                pci = "100",
                arfcn = "1250",
                dbm = -80,
                rsrp = -85,
                rsrq = -10,
                rssnr = 15,
                timingAdvance = 2
            )
        )

        val spoofing = listOf(
            SpoofingEventEntity(
                id = 1L,
                sessionId = "session_123",
                timestampMs = now,
                riskLevel = "SUSPICIOUS",
                triggeredTypes = "MOCK_LOCATION,SPEED_JUMP"
            )
        )

        val snapshots = useCase("session_123", samples, cellular, spoofing)
        assertEquals(1, snapshots.size)

        val snapshot = snapshots[0]
        assertEquals("1.0", snapshot.schemaVersion)
        assertTrue(snapshot.sessionId.startsWith("anon_"))
        assertEquals(0, snapshot.windowIndex)
        assertEquals(listOf("GALILEO", "GPS"), snapshot.constellations)
        assertEquals(40.0, snapshot.cn0DbhzMean!!, 0.01)
        assertEquals(45.0, snapshot.cn0DbhzMax!!, 0.01)
        assertEquals(listOf(1176.45, 1575.42), snapshot.carrierFrequenciesMhz)
        assertEquals("LTE (4G)", snapshot.cellRadioType)
        assertEquals(-85, snapshot.cellRsrpDbm)
        assertEquals(15, snapshot.cellSinrDb)
        assertEquals("SUSPICIOUS", snapshot.localRiskLevel)
        assertEquals(listOf("MOCK_LOCATION", "SPEED_JUMP"), snapshot.localAnomalyFlags)

        val jsonl = listOf(snapshot).toJsonL()
        assertFalse(jsonl.contains("50.45"))
        assertFalse(jsonl.contains("30.52"))
        assertFalse(jsonl.contains("123456"))
        assertFalse(jsonl.contains("255"))
        assertFalse(jsonl.contains("session_123"))

        assertTrue(jsonl.contains("schema_version"))
        assertTrue(jsonl.contains("session_id"))
        assertTrue(jsonl.contains("cn0_dbhz_mean"))
    }
}
