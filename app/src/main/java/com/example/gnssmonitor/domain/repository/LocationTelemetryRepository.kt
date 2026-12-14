package com.example.gnssmonitor.domain.repository

import com.example.gnssmonitor.domain.model.LocationTelemetryState
import kotlinx.coroutines.flow.StateFlow

interface LocationTelemetryRepository {
    val telemetryState: StateFlow<LocationTelemetryState>
    fun hasFineLocationPermission(): Boolean
    fun isGpsProviderEnabled(): Boolean
    fun refreshStatus()
    fun startUpdates(intervalMs: Long = 1000L, minDistanceMeters: Float = 0f)
    fun stopUpdates()
}