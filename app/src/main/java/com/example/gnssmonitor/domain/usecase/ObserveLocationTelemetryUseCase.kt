package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.repository.LocationTelemetryRepository
import kotlinx.coroutines.flow.StateFlow

class ObserveLocationTelemetryUseCase(
    private val repository: LocationTelemetryRepository
) {
    val state: StateFlow<LocationTelemetryState> = repository.telemetryState

    fun hasPermission(): Boolean = repository.hasFineLocationPermission()

    fun isGpsEnabled(): Boolean = repository.isGpsProviderEnabled()

    fun refreshStatus() = repository.refreshStatus()

    fun start(intervalMs: Long = 1000L, minDistanceMeters: Float = 0f) {
        repository.startUpdates(intervalMs, minDistanceMeters)
    }

    fun stop() {
        repository.stopUpdates()
    }
}