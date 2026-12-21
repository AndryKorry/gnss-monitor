package com.example.gnssmonitor

import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SatelliteSampleEntity
import com.example.gnssmonitor.data.local.SessionDao
import com.example.gnssmonitor.data.local.SessionEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.GnssSession
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.repository.LocationTelemetryRepository
import com.example.gnssmonitor.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class FakeLocationTelemetryRepository(
    initialState: LocationTelemetryState = LocationTelemetryState(),
    var finePermissionGranted: Boolean = true,
    var gpsProviderEnabled: Boolean = true
) : LocationTelemetryRepository {

    val mutableState = MutableStateFlow(initialState)
    override val telemetryState: StateFlow<LocationTelemetryState> = mutableState.asStateFlow()

    var refreshCount = 0
    var startCount = 0
    var stopCount = 0
    var lastStartIntervalMs: Long? = null
    var lastStartMinDistance: Float? = null

    override fun hasFineLocationPermission(): Boolean = finePermissionGranted

    override fun isGpsProviderEnabled(): Boolean = gpsProviderEnabled

    override fun refreshStatus() {
        refreshCount++
    }

    override fun startUpdates(intervalMs: Long, minDistanceMeters: Float) {
        startCount++
        lastStartIntervalMs = intervalMs
        lastStartMinDistance = minDistanceMeters
    }

    override fun stopUpdates() {
        stopCount++
    }
}

class FakeSessionRepository : SessionRepository {

    val sessionsFlow = MutableStateFlow<List<GnssSession>>(emptyList())
    val samplesBySession = mutableMapOf<String, MutableStateFlow<List<SatelliteSamplePoint>>>()
    val cellularBySession = mutableMapOf<String, MutableStateFlow<List<CellularSampleEntity>>>()
    val spoofingBySession = mutableMapOf<String, MutableStateFlow<List<SpoofingEventEntity>>>()

    val startedSessions = mutableListOf<Pair<String, Long>>()
    val stoppedSessions = mutableListOf<Pair<String, Long>>()
    val recordedSamples = mutableListOf<Pair<String, LocationTelemetryState>>()
    var cleanupCalls = 0
    var throwOnObserveSamples: Throwable? = null

    override fun observeSessions(): Flow<List<GnssSession>> = sessionsFlow

    override fun observeSessionSamples(sessionId: String): Flow<List<SatelliteSamplePoint>> {
        val err = throwOnObserveSamples
        if (err != null) return flow { throw err }
        return samplesBySession.getOrPut(sessionId) { MutableStateFlow(emptyList()) }
    }

    override fun observeSessionCellularSamples(sessionId: String): Flow<List<CellularSampleEntity>> =
        cellularBySession.getOrPut(sessionId) { MutableStateFlow(emptyList()) }

    override fun observeSessionSpoofingEvents(sessionId: String): Flow<List<SpoofingEventEntity>> =
        spoofingBySession.getOrPut(sessionId) { MutableStateFlow(emptyList()) }

    override suspend fun startSession(sessionId: String, startedAtMs: Long) {
        startedSessions.add(sessionId to startedAtMs)
        sessionsFlow.value = sessionsFlow.value + GnssSession(
            sessionId = sessionId,
            startedAtMs = startedAtMs,
            endedAtMs = null,
            isActive = true
        )
    }

    override suspend fun stopSession(sessionId: String, endedAtMs: Long) {
        stoppedSessions.add(sessionId to endedAtMs)
        sessionsFlow.value = sessionsFlow.value.map {
            if (it.sessionId == sessionId) it.copy(endedAtMs = endedAtMs, isActive = false) else it
        }
    }

    override suspend fun cleanupHungSessions() {
        cleanupCalls++
    }

    override suspend fun recordTelemetrySample(sessionId: String, telemetry: LocationTelemetryState) {
        recordedSamples.add(sessionId to telemetry)
    }
}

class FakeSessionDao : SessionDao {

    val sessions = MutableStateFlow<List<SessionEntity>>(emptyList())
    val satelliteSamples = MutableStateFlow<List<SatelliteSampleEntity>>(emptyList())
    val cellularSamples = MutableStateFlow<List<CellularSampleEntity>>(emptyList())
    val spoofingEvents = MutableStateFlow<List<SpoofingEventEntity>>(emptyList())

    var closeHungCalls = 0
    var insertCellularBatchCalls = 0

    override suspend fun insertSession(session: SessionEntity) {
        sessions.value = sessions.value.filterNot { it.sessionId == session.sessionId } + session
    }

    override suspend fun markSessionStopped(sessionId: String, endedAtMs: Long) {
        sessions.value = sessions.value.map {
            if (it.sessionId == sessionId) it.copy(endedAtMs = endedAtMs, isActive = false) else it
        }
    }

    override suspend fun closeHungSessions() {
        closeHungCalls++
        sessions.value = sessions.value.map { session ->
            if (session.isActive) {
                val maxSampleTs = satelliteSamples.value
                    .filter { it.sessionId == session.sessionId }
                    .maxOfOrNull { it.timestampMs }
                session.copy(
                    isActive = false,
                    endedAtMs = session.endedAtMs ?: maxSampleTs ?: session.startedAtMs
                )
            } else {
                session
            }
        }
    }

    override suspend fun insertSatelliteSamples(samples: List<SatelliteSampleEntity>) {
        satelliteSamples.value = satelliteSamples.value + samples
    }

    override suspend fun insertCellularSamples(samples: List<CellularSampleEntity>) {
        insertCellularBatchCalls++
        cellularSamples.value = cellularSamples.value + samples
    }

    override suspend fun insertSpoofingEvent(event: SpoofingEventEntity) {
        spoofingEvents.value = spoofingEvents.value + event
    }

    override fun observeSessionsWithCount(): Flow<List<GnssSession>> =
        sessions.map { list ->
            list.sortedByDescending { it.startedAtMs }.map { s ->
                val count = satelliteSamples.value
                    .filter { it.sessionId == s.sessionId }
                    .map { it.timestampMs }
                    .distinct()
                    .size
                val events = spoofingEvents.value.filter { it.sessionId == s.sessionId }
                val highest = when {
                    events.any { it.riskLevel == "HIGH_RISK" } -> "HIGH_RISK"
                    events.any { it.riskLevel == "SUSPICIOUS" } -> "SUSPICIOUS"
                    else -> "NORMAL"
                }
                GnssSession(
                    sessionId = s.sessionId,
                    startedAtMs = s.startedAtMs,
                    endedAtMs = s.endedAtMs,
                    isActive = s.isActive,
                    sampleCount = count,
                    highestRiskLevel = highest,
                    anomalyEventCount = events.size
                )
            }
        }

    override fun observeSamplesForSession(sessionId: String): Flow<List<SatelliteSampleEntity>> =
        satelliteSamples.map { list -> list.filter { it.sessionId == sessionId } }

    override fun observeCellularSamplesForSession(sessionId: String): Flow<List<CellularSampleEntity>> =
        cellularSamples.map { list -> list.filter { it.sessionId == sessionId } }

    override fun observeSpoofingEventsForSession(sessionId: String): Flow<List<SpoofingEventEntity>> =
        spoofingEvents.map { list -> list.filter { it.sessionId == sessionId } }
}
