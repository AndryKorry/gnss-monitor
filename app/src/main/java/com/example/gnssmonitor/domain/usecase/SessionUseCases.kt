package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.GnssSession
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class SessionUseCases(
    private val repository: SessionRepository
) {
    fun observeSessions(): Flow<List<GnssSession>> = repository.observeSessions()

    fun observeSessionSamples(sessionId: String): Flow<List<SatelliteSamplePoint>> =
        repository.observeSessionSamples(sessionId)

    fun observeSessionCellularSamples(sessionId: String): Flow<List<CellularSampleEntity>> =
        repository.observeSessionCellularSamples(sessionId)

    fun observeSessionSpoofingEvents(sessionId: String): Flow<List<SpoofingEventEntity>> =
        repository.observeSessionSpoofingEvents(sessionId)

    suspend fun startNewSession(nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(nowMs))
        val shortUuid = UUID.randomUUID().toString().take(6)
        val sessionId = "SES-$stamp-$shortUuid"
        repository.startSession(sessionId = sessionId, startedAtMs = nowMs)
        return sessionId
    }

    suspend fun stopSession(sessionId: String, nowMs: Long = System.currentTimeMillis()) {
        repository.stopSession(sessionId = sessionId, endedAtMs = nowMs)
    }

    suspend fun cleanupHungSessions() {
        repository.cleanupHungSessions()
    }

    suspend fun recordSample(sessionId: String, telemetry: LocationTelemetryState) {
        repository.recordTelemetrySample(sessionId = sessionId, telemetry = telemetry)
    }
}