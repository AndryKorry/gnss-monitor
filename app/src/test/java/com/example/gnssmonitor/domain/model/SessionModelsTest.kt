package com.example.gnssmonitor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionModelsTest {

    private fun sample(tsMs: Long, cn0: Float) = SatelliteSamplePoint(
        sessionId = "s1",
        timestampMs = tsMs,
        constellationType = 1,
        svid = 1,
        cn0DbHz = cn0,
        elevationDeg = 45f,
        azimuthDeg = 180f,
        usedInFix = true
    )

    @Test
    fun testConstellationShortCodes() {
        assertEquals("G", constellationShortCode(1))
        assertEquals("S", constellationShortCode(2))
        assertEquals("E", constellationShortCode(3))
        assertEquals("R", constellationShortCode(4))
        assertEquals("C", constellationShortCode(5))
        assertEquals("J", constellationShortCode(6))
        assertEquals("I", constellationShortCode(7))
        assertEquals("?", constellationShortCode(99))
    }

    @Test
    fun testSatelliteDisplayKey() {
        assertEquals("G12 (1575.4)", satelliteDisplayKey(1, 12, 1575.42f))
        assertEquals("E5", satelliteDisplayKey(3, 5, null))
        assertEquals("R8", satelliteDisplayKey(4, 8, 0f))
    }

    @Test
    fun testNormalSeriesHasNoRisk() {
        val series = listOf(
            sample(1_000L, 35f),
            sample(2_000L, 36f),
            sample(3_000L, 34f)
        )
        assertNull(getSatelliteRiskReason(series, emptySet()))
        assertFalse(isSatelliteSeriesAtRisk(series, emptySet()))
    }

    @Test
    fun testAnomalyOutside60sWindowDoesNotFlagSatellite() {
        val series = listOf(
            sample(100_000L, 35f),
            sample(101_000L, 36f)
        )
        val distantAnomaly = setOf(200_000L) // 99s away (> 60s)
        assertNull(getSatelliteRiskReason(series, distantAnomaly))
        assertFalse(isSatelliteSeriesAtRisk(series, distantAnomaly))
    }

    @Test
    fun testAnomalyInside60sWindowFlagsAnomalyEvent() {
        val series = listOf(
            sample(100_000L, 35f),
            sample(101_000L, 36f)
        )
        val nearbyAnomaly = setOf(150_000L) // 49s away (<= 60s)
        assertEquals(SatelliteRiskReason.ANOMALY_EVENT, getSatelliteRiskReason(series, nearbyAnomaly))
        assertTrue(isSatelliteSeriesAtRisk(series, nearbyAnomaly))
    }

    @Test
    fun testCn0JumpWithin15sFlagsVariation() {
        val series = listOf(
            sample(1_000L, 35f),
            sample(10_000L, 41f) // +6 dB-Hz in 9s
        )
        assertEquals(SatelliteRiskReason.CN0_VARIATION, getSatelliteRiskReason(series, emptySet()))
    }

    @Test
    fun testCn0JumpOutside15sDoesNotFlagVariation() {
        val series = listOf(
            sample(1_000L, 35f),
            sample(20_000L, 42f) // +7 dB-Hz in 19s (> 15s)
        )
        assertNull(getSatelliteRiskReason(series, emptySet()))
    }

    @Test
    fun testLowCn0FlagsLowSignal() {
        val series = listOf(
            sample(1_000L, 24.5f),
            sample(2_000L, 24.0f)
        )
        assertEquals(SatelliteRiskReason.LOW_CN0, getSatelliteRiskReason(series, emptySet()))
    }

    @Test
    fun testAnomalyWithJumpOrLowSignalFlagsHighRisk() {
        val jumpSeries = listOf(
            sample(10_000L, 35f),
            sample(12_000L, 42f)
        )
        assertEquals(
            SatelliteRiskReason.HIGH_RISK_ANOMALY_AND_SIGNAL,
            getSatelliteRiskReason(jumpSeries, setOf(11_000L))
        )

        val lowSeries = listOf(sample(10_000L, 20f))
        assertEquals(
            SatelliteRiskReason.HIGH_RISK_ANOMALY_AND_SIGNAL,
            getSatelliteRiskReason(lowSeries, setOf(10_000L))
        )
    }
}
