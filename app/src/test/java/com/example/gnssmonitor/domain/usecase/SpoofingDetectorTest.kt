package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.domain.model.FixSnapshot
import com.example.gnssmonitor.domain.model.GnssSnapshot
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteInfo
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SpoofingDetectorTest {

    private lateinit var detector: SpoofingDetector

    @Before
    fun setUp() {
        detector = SpoofingDetector()
    }

    @Test
    fun testNormalTelemetryYieldsNormalRisk() {
        val state = LocationTelemetryState(
            hasFinePermission = true,
            isGpsEnabled = true,
            gpsFix = FixSnapshot(
                latitude = 50.4501,
                longitude = 30.5234,
                accuracyMeters = 5f,
                speedMps = 1f,
                bearingDeg = 0f,
                altitudeMeters = 100.0,
                timestampMs = System.currentTimeMillis(),
                provider = "gps",
                isMock = false
            ),
            gnss = GnssSnapshot(
                visibleSatellites = 12,
                usedInFixSatellites = 8,
                avgCn0DbHz = 35f,
                maxCn0DbHz = 45f,
                satellites = listOf(
                    SatelliteInfo(1, 1, 35f, 45.0f, 90.0f, true, true, true, 1575.42f),
                    SatelliteInfo(1, 2, 38f, 50.0f, 100.0f, true, true, true, 1575.42f),
                    SatelliteInfo(1, 3, 32f, 40.0f, 80.0f, true, true, true, 1575.42f),
                    SatelliteInfo(1, 4, 40f, 60.0f, 110.0f, true, true, true, 1575.42f)
                )
            )
        )

        val result = detector.evaluate(state)
        assertEquals(SpoofingRiskLevel.NORMAL, result.riskLevel)
    }

    @Test
    fun testMockLocationTriggersHighRisk() {
        val state = LocationTelemetryState(
            hasFinePermission = true,
            isGpsEnabled = true,
            gpsFix = FixSnapshot(
                latitude = 50.4501,
                longitude = 30.5234,
                accuracyMeters = 5f,
                speedMps = 1f,
                bearingDeg = 0f,
                altitudeMeters = 100.0,
                timestampMs = System.currentTimeMillis(),
                provider = "gps",
                isMock = true
            )
        )

        val result = detector.evaluate(state)
        assertEquals(SpoofingRiskLevel.HIGH_RISK, result.riskLevel)
        assert(result.activeTriggers.any { it.type.name == "MOCK_LOCATION" })
    }

    @Test
    fun testFlatCn0DistributionTriggersHighRisk() {
        val state = LocationTelemetryState(
            hasFinePermission = true,
            isGpsEnabled = true,
            gpsFix = FixSnapshot(
                latitude = 50.4501,
                longitude = 30.5234,
                accuracyMeters = 5f,
                speedMps = 1f,
                bearingDeg = 0f,
                altitudeMeters = 100.0,
                timestampMs = System.currentTimeMillis(),
                provider = "gps",
                isMock = false
            ),
            gnss = GnssSnapshot(
                visibleSatellites = 6,
                usedInFixSatellites = 6,
                satellites = listOf(
                    SatelliteInfo(1, 1, 35.0f, 45.0f, 90.0f, true, true, true, 1575.42f),
                    SatelliteInfo(1, 2, 35.2f, 50.0f, 100.0f, true, true, true, 1575.42f),
                    SatelliteInfo(1, 3, 35.1f, 40.0f, 80.0f, true, true, true, 1575.42f),
                    SatelliteInfo(1, 4, 35.0f, 60.0f, 110.0f, true, true, true, 1575.42f)
                )
            )
        )

        val result = detector.evaluate(state)
        assertEquals(SpoofingRiskLevel.HIGH_RISK, result.riskLevel)
        assert(result.activeTriggers.any { it.type.name == "FLAT_CN0_DISTRIBUTION" })
    }
}
