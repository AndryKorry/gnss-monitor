package com.example.gnssmonitor.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {

    @Test
    fun testSamePointReturnsZeroDistance() {
        val dist = haversineMeters(50.4501, 30.5234, 50.4501, 30.5234)
        assertEquals(0.0, dist, 0.001)
    }

    @Test
    fun testOneDegreeLatitudeApproximates111Km() {
        val dist = haversineMeters(50.0, 30.0, 51.0, 30.0)
        assertEquals(111_195.0, dist, 50.0)
    }

    @Test
    fun testShortDistanceAndSymmetry() {
        val d1 = haversineMeters(50.4500, 30.5200, 50.4509, 30.5200)
        val d2 = haversineMeters(50.4509, 30.5200, 50.4500, 30.5200)
        assertEquals(d1, d2, 0.001)
        assertTrue("Expected ~100m, got $d1", d1 in 95.0..105.0)
    }

    @Test
    fun testAntipodalPointsDoNotProduceNaN() {
        val dist = haversineMeters(0.0, 0.0, 0.0, 180.0)
        assertTrue(dist.isFinite())
        assertEquals(Math.PI * 6_371_000.0, dist, 1.0)
    }
}
