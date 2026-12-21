package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.domain.model.AnomalyType
import com.example.gnssmonitor.domain.model.CellInfoSnapshot
import com.example.gnssmonitor.domain.model.CellularTelemetryState
import com.example.gnssmonitor.domain.model.FixSnapshot
import com.example.gnssmonitor.domain.model.GnssSnapshot
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteInfo
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SpoofingDetectorTest {

    private var fakeNowMs = 1_700_000_000_000L
    private lateinit var detector: SpoofingDetector

    @Before
    fun setUp() {
        fakeNowMs = 1_700_000_000_000L
        detector = SpoofingDetector(clock = { fakeNowMs })
    }

    private fun fix(
        lat: Double = 50.4501,
        lon: Double = 30.5234,
        accuracy: Float = 5f,
        tsMs: Long = fakeNowMs,
        provider: String = "gps",
        isMock: Boolean = false
    ) = FixSnapshot(
        latitude = lat,
        longitude = lon,
        accuracyMeters = accuracy,
        speedMps = 1f,
        bearingDeg = 0f,
        altitudeMeters = 100.0,
        timestampMs = tsMs,
        provider = provider,
        isMock = isMock
    )

    private fun normalGnss(visible: Int = 12, used: Int = 8) = GnssSnapshot(
        visibleSatellites = visible,
        usedInFixSatellites = used,
        avgCn0DbHz = 35f,
        maxCn0DbHz = 45f,
        satellites = listOf(
            SatelliteInfo(1, 1, 35f, 45f, 90f, true, true, true, 1575.42f),
            SatelliteInfo(1, 2, 38f, 50f, 100f, true, true, true, 1575.42f),
            SatelliteInfo(1, 3, 32f, 40f, 80f, true, true, true, 1575.42f),
            SatelliteInfo(1, 4, 40f, 60f, 110f, true, true, true, 1575.42f)
        )
    )

    private fun cell(cellId: String) = CellInfoSnapshot(
        cellType = "LTE (4G)",
        isRegistered = true,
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
    fun testNormalTelemetryYieldsNormalRisk() {
        val state = LocationTelemetryState(
            hasFinePermission = true,
            isGpsEnabled = true,
            gpsFix = fix(),
            fusedFix = fix(provider = "fused"),
            gnss = normalGnss(),
            cellular = CellularTelemetryState(hasPermission = true, registeredCell = cell("1001"))
        )

        val result = detector.evaluate(state)
        assertEquals(SpoofingRiskLevel.NORMAL, result.riskLevel)
        assertTrue(result.activeTriggers.isEmpty())
    }

    @Test
    fun testMockLocationOnGpsOrFusedTriggersHighRisk() {
        val gpsMock = detector.evaluate(LocationTelemetryState(gpsFix = fix(isMock = true), gnss = normalGnss()))
        assertEquals(SpoofingRiskLevel.HIGH_RISK, gpsMock.riskLevel)
        assertTrue(gpsMock.activeTriggers.any { it.type == AnomalyType.MOCK_LOCATION })

        detector.reset()
        val fusedMock = detector.evaluate(
            LocationTelemetryState(fusedFix = fix(provider = "fused", isMock = true), gnss = normalGnss())
        )
        assertEquals(SpoofingRiskLevel.HIGH_RISK, fusedMock.riskLevel)
        assertTrue(fusedMock.activeTriggers.any { it.type == AnomalyType.MOCK_LOCATION })
    }

    @Test
    fun testProviderDiscrepancyThresholds() {
        // ~300m apart -> SUSPICIOUS
        val suspicious = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(lat = 50.4500, lon = 30.5200, accuracy = 10f),
                fusedFix = fix(lat = 50.4527, lon = 30.5200, accuracy = 10f, provider = "fused"),
                gnss = normalGnss()
            )
        )
        val suspTrig = suspicious.activeTriggers.first { it.type == AnomalyType.PROVIDER_DISCREPANCY }
        assertEquals(SpoofingRiskLevel.SUSPICIOUS, suspTrig.severity)

        // ~700m apart -> HIGH_RISK
        val high = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(lat = 50.4500, lon = 30.5200, accuracy = 10f),
                fusedFix = fix(lat = 50.4563, lon = 30.5200, accuracy = 10f, provider = "fused"),
                gnss = normalGnss()
            )
        )
        val highTrig = high.activeTriggers.first { it.type == AnomalyType.PROVIDER_DISCREPANCY }
        assertEquals(SpoofingRiskLevel.HIGH_RISK, highTrig.severity)

        // Low accuracy (>= 50m) -> ignored
        val ignored = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(lat = 50.4500, lon = 30.5200, accuracy = 60f),
                fusedFix = fix(lat = 50.4563, lon = 30.5200, accuracy = 10f, provider = "fused"),
                gnss = normalGnss()
            )
        )
        assertFalse(ignored.activeTriggers.any { it.type == AnomalyType.PROVIDER_DISCREPANCY })
    }

    @Test
    fun testSpeedJumpTriggeredAndIgnoredCases() {
        detector.evaluate(LocationTelemetryState(gpsFix = fix(lat = 50.4500, lon = 30.5200, tsMs = fakeNowMs), gnss = normalGnss()))

        fakeNowMs += 2_000L
        // ~1.1 km in 2s (~555 m/s) -> HIGH_RISK
        val jump = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(lat = 50.4600, lon = 30.5200, tsMs = fakeNowMs), gnss = normalGnss())
        )
        assertTrue(jump.activeTriggers.any { it.type == AnomalyType.SPEED_JUMP && it.severity == SpoofingRiskLevel.HIGH_RISK })

        // Poor accuracy -> no SPEED_JUMP
        detector.reset()
        detector.evaluate(LocationTelemetryState(gpsFix = fix(lat = 50.4500, lon = 30.5200, accuracy = 35f, tsMs = fakeNowMs), gnss = normalGnss()))
        fakeNowMs += 2_000L
        val noJump = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(lat = 50.4600, lon = 30.5200, accuracy = 5f, tsMs = fakeNowMs), gnss = normalGnss())
        )
        assertFalse(noJump.activeTriggers.any { it.type == AnomalyType.SPEED_JUMP })

        // dt > 30s -> no SPEED_JUMP
        detector.reset()
        detector.evaluate(LocationTelemetryState(gpsFix = fix(lat = 50.4500, lon = 30.5200, tsMs = fakeNowMs), gnss = normalGnss()))
        fakeNowMs += 60_000L
        val staleGap = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(lat = 50.4600, lon = 30.5200, tsMs = fakeNowMs), gnss = normalGnss())
        )
        assertFalse(staleGap.activeTriggers.any { it.type == AnomalyType.SPEED_JUMP })
    }

    @Test
    fun testNoGnssForFixTrigger() {
        val triggered = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(accuracy = 5f),
                gnss = GnssSnapshot(visibleSatellites = 0, usedInFixSatellites = 0)
            )
        )
        assertTrue(triggered.activeTriggers.any { it.type == AnomalyType.NO_GNSS_FOR_FIX })

        val coarseOk = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(accuracy = 20f),
                gnss = GnssSnapshot(visibleSatellites = 0, usedInFixSatellites = 0)
            )
        )
        assertFalse(coarseOk.activeTriggers.any { it.type == AnomalyType.NO_GNSS_FOR_FIX })
    }

    @Test
    fun testTimestampAnomalyTrigger() {
        val oldFix = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(tsMs = fakeNowMs - 20_000L), gnss = normalGnss())
        )
        assertTrue(oldFix.activeTriggers.any { it.type == AnomalyType.TIMESTAMP_ANOMALY && it.severity == SpoofingRiskLevel.SUSPICIOUS })

        val recentFix = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(tsMs = fakeNowMs - 5_000L), gnss = normalGnss())
        )
        assertFalse(recentFix.activeTriggers.any { it.type == AnomalyType.TIMESTAMP_ANOMALY })
    }

    @Test
    fun testFlatCn0DistributionTriggersHighRisk() {
        val flat = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(),
                gnss = GnssSnapshot(
                    visibleSatellites = 4,
                    usedInFixSatellites = 4,
                    satellites = listOf(
                        SatelliteInfo(1, 1, 35.0f, 45f, 90f, true, true, true, 1575.42f),
                        SatelliteInfo(1, 2, 35.2f, 50f, 100f, true, true, true, 1575.42f),
                        SatelliteInfo(1, 3, 35.1f, 40f, 80f, true, true, true, 1575.42f),
                        SatelliteInfo(1, 4, 35.0f, 60f, 110f, true, true, true, 1575.42f)
                    )
                )
            )
        )
        assertEquals(SpoofingRiskLevel.HIGH_RISK, flat.riskLevel)
        assertTrue(flat.activeTriggers.any { it.type == AnomalyType.FLAT_CN0_DISTRIBUTION })

        // Only 3 satellites -> ignored
        val tooFew = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(),
                gnss = GnssSnapshot(
                    visibleSatellites = 3,
                    usedInFixSatellites = 3,
                    satellites = listOf(
                        SatelliteInfo(1, 1, 35.0f, 45f, 90f, true, true, true, 1575.42f),
                        SatelliteInfo(1, 2, 35.1f, 50f, 100f, true, true, true, 1575.42f),
                        SatelliteInfo(1, 3, 35.0f, 40f, 80f, true, true, true, 1575.42f)
                    )
                )
            )
        )
        assertFalse(tooFew.activeTriggers.any { it.type == AnomalyType.FLAT_CN0_DISTRIBUTION })
    }

    @Test
    fun testSatelliteConstellationFlushTrigger() {
        detector.evaluate(LocationTelemetryState(gnss = normalGnss(visible = 8, used = 6)))
        val flushed = detector.evaluate(LocationTelemetryState(gnss = GnssSnapshot(visibleSatellites = 0)))
        assertTrue(flushed.activeTriggers.any { it.type == AnomalyType.SAT_CONSTELLATION_FLUSH })

        // Below threshold (< 8) -> no trigger
        detector.reset()
        detector.evaluate(LocationTelemetryState(gnss = normalGnss(visible = 6, used = 4)))
        val notFlushed = detector.evaluate(LocationTelemetryState(gnss = GnssSnapshot(visibleSatellites = 0)))
        assertFalse(notFlushed.activeTriggers.any { it.type == AnomalyType.SAT_CONSTELLATION_FLUSH })
    }

    @Test
    fun testCellIdJumpTriggersWhenStationaryAndNotWhenMoved() {
        // Initial cell at A
        detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(lat = 50.4500, lon = 30.5200),
                gnss = normalGnss(),
                cellular = CellularTelemetryState(hasPermission = true, registeredCell = cell("A"))
            )
        )

        // Cell changes to B while stationary (< 50m) -> TRIGGER
        fakeNowMs += 1_000L
        val stationaryJump = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(lat = 50.4501, lon = 30.5200),
                gnss = normalGnss(),
                cellular = CellularTelemetryState(hasPermission = true, registeredCell = cell("B"))
            )
        )
        assertTrue(
            "Expected CELL_ID_JUMP when stationary",
            stationaryJump.activeTriggers.any { it.type == AnomalyType.CELL_ID_JUMP }
        )

        // Move > 200m and cell changes to C -> NO TRIGGER (regression test for previousGpsFix overwrite bug)
        fakeNowMs += 5_000L
        val movedSwitch = detector.evaluate(
            LocationTelemetryState(
                gpsFix = fix(lat = 50.4525, lon = 30.5200),
                gnss = normalGnss(),
                cellular = CellularTelemetryState(hasPermission = true, registeredCell = cell("C"))
            )
        )
        assertFalse(
            "Did not expect CELL_ID_JUMP after moving > 200m",
            movedSwitch.activeTriggers.any { it.type == AnomalyType.CELL_ID_JUMP }
        )
    }

    @Test
    fun testUnrelatedCallbackPreservesStatefulTriggersAndResetClearsThem() {
        detector.evaluate(LocationTelemetryState(gnss = normalGnss(visible = 10, used = 6)))
        val flushed = detector.evaluate(
            LocationTelemetryState(gnss = GnssSnapshot(visibleSatellites = 0)),
            updateGps = false,
            updateGnss = true,
            updateCell = false
        )
        assertTrue(flushed.activeTriggers.any { it.type == AnomalyType.SAT_CONSTELLATION_FLUSH })

        // GPS-only callback must not erase SAT_CONSTELLATION_FLUSH
        val afterGpsOnly = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(accuracy = 30f), gnss = GnssSnapshot(visibleSatellites = 0)),
            updateGps = true,
            updateGnss = false,
            updateCell = false
        )
        assertTrue(afterGpsOnly.activeTriggers.any { it.type == AnomalyType.SAT_CONSTELLATION_FLUSH })

        // reset() clears stateful triggers
        detector.reset()
        val afterReset = detector.evaluate(
            LocationTelemetryState(gpsFix = fix(accuracy = 30f), gnss = normalGnss())
        )
        assertEquals(SpoofingRiskLevel.NORMAL, afterReset.riskLevel)
        assertTrue(afterReset.activeTriggers.isEmpty())
    }
}
