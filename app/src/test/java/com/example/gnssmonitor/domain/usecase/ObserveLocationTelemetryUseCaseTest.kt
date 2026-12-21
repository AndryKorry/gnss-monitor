package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.FakeLocationTelemetryRepository
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObserveLocationTelemetryUseCaseTest {

    @Test
    fun testDelegatesAllCallsAndState() {
        val initial = LocationTelemetryState(hasFinePermission = true, isGpsEnabled = false)
        val repo = FakeLocationTelemetryRepository(
            initialState = initial,
            finePermissionGranted = true,
            gpsProviderEnabled = false
        )
        val useCase = ObserveLocationTelemetryUseCase(repo)

        assertEquals(initial, useCase.state.value)
        assertTrue(useCase.hasPermission())
        assertFalse(useCase.isGpsEnabled())

        useCase.refreshStatus()
        assertEquals(1, repo.refreshCount)

        useCase.start(intervalMs = 500L, minDistanceMeters = 2f)
        assertEquals(1, repo.startCount)
        assertEquals(500L, repo.lastStartIntervalMs)
        assertEquals(2f, repo.lastStartMinDistance)

        useCase.stop()
        assertEquals(1, repo.stopCount)
    }
}
