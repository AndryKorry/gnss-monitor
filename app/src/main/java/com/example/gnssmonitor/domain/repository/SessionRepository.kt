package com.example.gnssmonitor.domain.repository

import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.GnssSession
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import kotlinx.coroutines.flow.Flow

interface SessionRepository {
    fun observeSessions(): Flow<List<GnssSession>>
    fun observeSessionSamples(sessionId: String): Flow<List<SatelliteSamplePoint>>
    fun observeSessionCellularSamples(sessionId: String): Flow<List<CellularSampleEntity>>
    fun observeSessionSpoofingEvents(sessionId: String): Flow<List<SpoofingEventEntity>>
    suspend fun startSession(sessionId: String, startedAtMs: Long)
    suspend fun stopSession(sessionId: String, endedAtMs: Long)
    suspend fun cleanupHungSessions()
    suspend fun recordTelemetrySample(sessionId: String, telemetry: LocationTelemetryState)
}