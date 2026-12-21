package com.example.gnssmonitor.data.local

import com.example.gnssmonitor.domain.model.GnssSession
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSessionRepository(
    private val sessionDao: SessionDao
) : SessionRepository {

    override fun observeSessions(): Flow<List<GnssSession>> =
        sessionDao.observeSessionsWithCount()

    override fun observeSessionSamples(sessionId: String): Flow<List<SatelliteSamplePoint>> =
        sessionDao.observeSamplesForSession(sessionId).map { list ->
            list.map { entity ->
                SatelliteSamplePoint(
                    id = entity.id,
                    sessionId = entity.sessionId,
                    timestampMs = entity.timestampMs,
                    constellationType = entity.constellationType,
                    svid = entity.svid,
                    cn0DbHz = entity.cn0DbHz,
                    elevationDeg = entity.elevationDeg,
                    azimuthDeg = entity.azimuthDeg,
                    usedInFix = entity.usedInFix,
                    visibleSatellites = entity.visibleSatellites,
                    usedInFixSatellites = entity.usedInFixSatellites,
                    fusedLat = entity.fusedLat,
                    fusedLon = entity.fusedLon,
                    fusedAccuracyMeters = entity.fusedAccuracyMeters,
                    gpsLat = entity.gpsLat,
                    gpsLon = entity.gpsLon,
                    gpsAccuracyMeters = entity.gpsAccuracyMeters,
                    carrierFrequencyMhz = entity.carrierFrequencyMhz
                )
            }
        }

    override fun observeSessionSpoofingEvents(sessionId: String): Flow<List<SpoofingEventEntity>> =
        sessionDao.observeSpoofingEventsForSession(sessionId)

    override suspend fun startSession(sessionId: String, startedAtMs: Long) {
        sessionDao.insertSession(
            SessionEntity(
                sessionId = sessionId,
                startedAtMs = startedAtMs,
                endedAtMs = null,
                isActive = true
            )
        )
    }

    override suspend fun stopSession(sessionId: String, endedAtMs: Long) {
        sessionDao.markSessionStopped(sessionId = sessionId, endedAtMs = endedAtMs)
    }

    override suspend fun cleanupHungSessions() {
        sessionDao.closeHungSessions()
    }

    override suspend fun recordTelemetrySample(
        sessionId: String,
        telemetry: LocationTelemetryState
    ) {
        val sampleTime = telemetry.fusedFix?.timestampMs
            ?: telemetry.gpsFix?.timestampMs
            ?: System.currentTimeMillis()

        // 1. Record GNSS Satellites
        val satellites = telemetry.gnss.satellites
        if (satellites.isNotEmpty()) {
            val entities = satellites.map { sat ->
                SatelliteSampleEntity(
                    sessionId = sessionId,
                    timestampMs = sampleTime,
                    constellationType = sat.constellationType,
                    svid = sat.svid,
                    cn0DbHz = sat.cn0DbHz,
                    elevationDeg = sat.elevationDeg,
                    azimuthDeg = sat.azimuthDeg,
                    usedInFix = sat.usedInFix,
                    visibleSatellites = telemetry.gnss.visibleSatellites,
                    usedInFixSatellites = telemetry.gnss.usedInFixSatellites,
                    fusedLat = telemetry.fusedFix?.latitude,
                    fusedLon = telemetry.fusedFix?.longitude,
                    fusedAccuracyMeters = telemetry.fusedFix?.accuracyMeters,
                    gpsLat = telemetry.gpsFix?.latitude,
                    gpsLon = telemetry.gpsFix?.longitude,
                    gpsAccuracyMeters = telemetry.gpsFix?.accuracyMeters,
                    carrierFrequencyMhz = sat.carrierFrequencyMhz
                )
            }
            sessionDao.insertSatelliteSamples(entities)
        }

        // 2. Record Cellular Samples (all available/unique cells)
        val cells = telemetry.cellular.cells.ifEmpty {
            listOfNotNull(telemetry.cellular.registeredCell) + telemetry.cellular.neighboringCells
        }
        val uniqueCells = cells.distinctBy {
            listOf(it.cellType, it.mcc, it.mnc, it.cellId, it.areaCode, it.pci, it.arfcn)
        }
        if (uniqueCells.isNotEmpty()) {
            val cellEntities = uniqueCells.map { cell ->
                CellularSampleEntity(
                    sessionId = sessionId,
                    timestampMs = sampleTime,
                    cellType = cell.cellType,
                    isRegistered = cell.isRegistered,
                    mcc = cell.mcc,
                    mnc = cell.mnc,
                    cellId = cell.cellId,
                    areaCode = cell.areaCode,
                    pci = cell.pci,
                    arfcn = cell.arfcn,
                    dbm = cell.dbm,
                    rsrp = cell.rsrp,
                    rsrq = cell.rsrq,
                    rssnr = cell.rssnr,
                    timingAdvance = cell.timingAdvance
                )
            }
            sessionDao.insertCellularSamples(cellEntities)
        }

        // 3. Record Spoofing Anomaly Event if Risk is NOT NORMAL
        val spoofing = telemetry.spoofingResult
        if (spoofing.riskLevel != SpoofingRiskLevel.NORMAL && spoofing.activeTriggers.isNotEmpty()) {
            val triggeredNames = spoofing.activeTriggers.joinToString(",") { it.type.name }
            val eventEntity = SpoofingEventEntity(
                sessionId = sessionId,
                timestampMs = sampleTime,
                riskLevel = spoofing.riskLevel.name,
                triggeredTypes = triggeredNames,
                detailSummary = spoofing.activeTriggers.mapNotNull { it.detailMessage }.joinToString("; ")
            )
            sessionDao.insertSpoofingEvent(eventEntity)
        }
    }

    override fun observeSessionCellularSamples(sessionId: String): Flow<List<CellularSampleEntity>> =
        sessionDao.observeCellularSamplesForSession(sessionId)
}