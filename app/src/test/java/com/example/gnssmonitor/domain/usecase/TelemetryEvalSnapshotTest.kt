package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.TelemetryEvalSnapshot
import com.example.gnssmonitor.domain.model.toJsonL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        val now = 1_000_000L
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
                gpsLon = 30.521,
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
                gpsLon = 30.521,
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
        assertEquals(0.0, snapshot.dtS, 0.001)
        assertEquals(listOf("GALILEO", "GPS"), snapshot.constellations)
        assertEquals(40.0, snapshot.cn0DbhzMean!!, 0.01)
        assertEquals(45.0, snapshot.cn0DbhzMax!!, 0.01)
        assertEquals(listOf(1176.45, 1575.42), snapshot.carrierFrequenciesMhz)
        assertTrue(snapshot.fusedVsGpsDiffM!! > 100.0)
        assertNull(snapshot.positionJumpM)
        assertEquals("LTE (4G)", snapshot.cellRadioType)
        assertEquals(-85, snapshot.cellRsrpDbm)
        assertEquals(15, snapshot.cellSinrDb)
        assertFalse(snapshot.cellChanged)
        assertEquals("SUSPICIOUS", snapshot.localRiskLevel)
        assertEquals(listOf("MOCK_LOCATION", "SPEED_JUMP"), snapshot.localAnomalyFlags)

        val jsonl = snapshots.toJsonL()
        assertFalse(jsonl.contains("50.45"))
        assertFalse(jsonl.contains("30.52"))
        assertFalse(jsonl.contains("123456"))
        assertFalse(jsonl.contains("255"))
        assertFalse(jsonl.contains("session_123"))

        assertTrue(jsonl.contains("\"schema_version\":\"1.0\""))
        assertTrue(jsonl.contains("\"cn0_dbhz_mean\":40.0"))
    }

    @Test
    fun testHighRiskBeatsSuspiciousAndNormalInSameWindow() {
        val now = 1_000_000L
        val samples = listOf(
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = now,
                constellationType = 1,
                svid = 1,
                cn0DbHz = 30f,
                elevationDeg = 40f,
                azimuthDeg = 180f,
                usedInFix = true
            )
        )
        val spoofing = listOf(
            SpoofingEventEntity(sessionId = "s1", timestampMs = now, riskLevel = "NORMAL", triggeredTypes = ""),
            SpoofingEventEntity(sessionId = "s1", timestampMs = now + 100, riskLevel = "HIGH_RISK", triggeredTypes = "MOCK_LOCATION"),
            SpoofingEventEntity(sessionId = "s1", timestampMs = now + 200, riskLevel = "SUSPICIOUS", triggeredTypes = "TIMESTAMP_ANOMALY")
        )

        val snapshots = useCase("s1", samples, emptyList(), spoofing)
        assertEquals("HIGH_RISK", snapshots.single().localRiskLevel)
        assertEquals(listOf("MOCK_LOCATION", "TIMESTAMP_ANOMALY"), snapshots.single().localAnomalyFlags)
    }

    @Test
    fun testMultiWindowDtPositionJumpCellChangedAndInvalidCn0() {
        val base = 10_000L
        val samples = listOf(
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = base,
                constellationType = 2,
                svid = 1,
                cn0DbHz = 0f,
                elevationDeg = 10f,
                azimuthDeg = 20f,
                usedInFix = false,
                gpsLat = 50.4500,
                gpsLon = 30.5200
            ),
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = base + 2_000L,
                constellationType = 4,
                svid = 2,
                cn0DbHz = 32f,
                elevationDeg = 20f,
                azimuthDeg = 30f,
                usedInFix = true,
                gpsLat = 50.4509,
                gpsLon = 30.5200
            ),
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = base + 2_100L,
                constellationType = 5,
                svid = 3,
                cn0DbHz = 36f,
                elevationDeg = 20f,
                azimuthDeg = 30f,
                usedInFix = true
            ),
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = base + 2_200L,
                constellationType = 6,
                svid = 4,
                cn0DbHz = 34f,
                elevationDeg = 20f,
                azimuthDeg = 30f,
                usedInFix = true
            ),
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = base + 2_300L,
                constellationType = 7,
                svid = 5,
                cn0DbHz = 30f,
                elevationDeg = 20f,
                azimuthDeg = 30f,
                usedInFix = true
            ),
            SatelliteSamplePoint(
                sessionId = "s1",
                timestampMs = base + 2_400L,
                constellationType = 99,
                svid = 6,
                cn0DbHz = 30f,
                elevationDeg = 20f,
                azimuthDeg = 30f,
                usedInFix = true
            )
        )
        val cells = listOf(
            CellularSampleEntity(
                sessionId = "s1", timestampMs = base, cellType = "GSM (2G)", isRegistered = true,
                mcc = "255", mnc = "01", cellId = null, areaCode = null, pci = "11", arfcn = null,
                dbm = -90, rsrp = null, rsrq = null, rssnr = null, timingAdvance = null
            ),
            CellularSampleEntity(
                sessionId = "s1", timestampMs = base + 2_000L, cellType = "LTE (4G)", isRegistered = true,
                mcc = "255", mnc = "01", cellId = "22", areaCode = null, pci = null, arfcn = null,
                dbm = -80, rsrp = -82, rsrq = -8, rssnr = 12, timingAdvance = 1
            )
        )

        val snapshots = useCase("s1", samples, cells, emptyList())
        assertEquals(2, snapshots.size)

        val w0 = snapshots[0]
        assertNull(w0.cn0DbhzMean)
        assertNull(w0.cn0DbhzMax)
        assertEquals(listOf("SBAS"), w0.constellations)
        assertEquals(-90, w0.cellRsrpDbm) // fallback to dbm
        assertFalse(w0.cellChanged)

        val w1 = snapshots[1]
        assertEquals(2.0, w1.dtS, 0.001)
        assertTrue(w1.positionJumpM!! in 95.0..105.0)
        assertTrue(w1.cellChanged)
        assertEquals(listOf("BEIDOU", "GLONASS", "NAVIC", "OTHER", "QZSS"), w1.constellations)
    }

    @Test
    fun testJsonEscapingAndMultiLineJsonL() {
        val snap = TelemetryEvalSnapshot(
            sessionId = "anon_1",
            windowIndex = 0,
            dtS = 0.0,
            constellations = listOf("GPS"),
            satellitesVisible = 4,
            satellitesUsedInFix = 4,
            cn0DbhzMean = 30.0,
            cn0DbhzMax = 35.0,
            carrierFrequenciesMhz = listOf(1575.42),
            fusedVsGpsDiffM = null,
            positionJumpM = null,
            cellRadioType = null,
            cellRsrpDbm = null,
            cellSinrDb = null,
            cellChanged = false,
            localRiskLevel = "NORMAL",
            localAnomalyFlags = emptyList(),
            notes = "line1\n\"quoted\"\\slash\tend"
        )
        val json = snap.toJsonString()
        assertTrue(json.contains("\"notes\":\"line1\\n\\\"quoted\\\"\\\\slash\\tend\""))
        assertTrue(json.contains("\"fused_vs_gps_diff_m\":null"))
        assertTrue(json.contains("\"cell_changed\":false"))

        val jsonl = listOf(snap, snap.copy(windowIndex = 1)).toJsonL()
        assertEquals(2, jsonl.lines().size)
    }
}
