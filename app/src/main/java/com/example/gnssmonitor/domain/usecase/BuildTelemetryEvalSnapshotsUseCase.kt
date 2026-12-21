package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.data.local.CellularSampleEntity
import com.example.gnssmonitor.data.local.SpoofingEventEntity
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.TelemetryEvalSnapshot
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class BuildTelemetryEvalSnapshotsUseCase {

    operator fun invoke(
        sessionId: String,
        satelliteSamples: List<SatelliteSamplePoint>,
        cellularSamples: List<CellularSampleEntity>,
        spoofingEvents: List<SpoofingEventEntity>,
        windowMs: Long = 1000L
    ): List<TelemetryEvalSnapshot> {
        if (satelliteSamples.isEmpty()) return emptyList()

        val anonymizedSessionId = "anon_${abs(sessionId.hashCode())}"

        // Group satellite samples by time window bucket
        val sortedSamples = satelliteSamples.sortedBy { it.timestampMs }
        val startTimeMs = sortedSamples.first().timestampMs
        val buckets = sortedSamples.groupBy { (it.timestampMs / windowMs) * windowMs }
            .toSortedMap()

        val sortedCellular = cellularSamples.sortedBy { it.timestampMs }
        val sortedSpoofing = spoofingEvents.sortedBy { it.timestampMs }

        var windowIndex = 0
        var prevTimestampMs = startTimeMs
        var prevLat: Double? = null
        var prevLon: Double? = null
        var prevCellId: String? = null

        val snapshots = mutableListOf<TelemetryEvalSnapshot>()

        for ((bucketTimeMs, samplesInWindow) in buckets) {
            val dtS = if (windowIndex == 0) 0.0 else (bucketTimeMs - prevTimestampMs) / 1000.0

            // Constellations
            val constellations = samplesInWindow
                .map { constellationName(it.constellationType) }
                .distinct()
                .sorted()

            val satellitesVisible = samplesInWindow.maxOfOrNull { it.visibleSatellites } ?: samplesInWindow.size
            val satellitesUsedInFix = samplesInWindow.maxOfOrNull { it.usedInFixSatellites } ?: samplesInWindow.count { it.usedInFix }

            val validCn0 = samplesInWindow.map { it.cn0DbHz }.filter { it > 0f }
            val cn0Mean = if (validCn0.isNotEmpty()) {
                (Math.round(validCn0.average() * 100.0) / 100.0)
            } else {
                null
            }
            val cn0Max = if (validCn0.isNotEmpty()) {
                validCn0.maxOrNull()?.let { Math.round(it.toDouble() * 100.0) / 100.0 }
            } else {
                null
            }

            val frequencies = samplesInWindow.mapNotNull { it.carrierFrequencyMhz }
                .filter { it > 0f }
                .map { Math.round(it.toDouble() * 100.0) / 100.0 }
                .distinct()
                .sorted()

            // Fused vs GPS diff in this window
            val representativeSample = samplesInWindow.firstOrNull()
            val fusedLat = representativeSample?.fusedLat
            val fusedLon = representativeSample?.fusedLon
            val gpsLat = representativeSample?.gpsLat
            val gpsLon = representativeSample?.gpsLon

            val fusedVsGpsDiffM = if (fusedLat != null && fusedLon != null && gpsLat != null && gpsLon != null) {
                Math.round(haversineMeters(fusedLat, fusedLon, gpsLat, gpsLon) * 100.0) / 100.0
            } else {
                null
            }

            // Position jump compared to previous window using GPS or Fused
            val currentLat = gpsLat ?: fusedLat
            val currentLon = gpsLon ?: fusedLon
            val positionJumpM = if (currentLat != null && currentLon != null && prevLat != null && prevLon != null) {
                Math.round(haversineMeters(prevLat, prevLon, currentLat, currentLon) * 100.0) / 100.0
            } else {
                null
            }

            if (currentLat != null && currentLon != null) {
                prevLat = currentLat
                prevLon = currentLon
            }

            // Cellular matching the window
            val matchingCell = sortedCellular.lastOrNull { abs(it.timestampMs - bucketTimeMs) <= windowMs }
                ?: sortedCellular.lastOrNull { it.timestampMs <= bucketTimeMs }
                ?: sortedCellular.firstOrNull()

            val cellRadioType = matchingCell?.cellType
            val cellRsrpDbm = matchingCell?.rsrp ?: matchingCell?.dbm
            val cellSinrDb = matchingCell?.rssnr
            val currentCellId = matchingCell?.cellId ?: matchingCell?.pci?.toString()

            val cellChanged = prevCellId != null && currentCellId != null && prevCellId != currentCellId
            if (currentCellId != null) {
                prevCellId = currentCellId
            }

            // Spoofing events / anomalies in window
            val windowSpoofing = sortedSpoofing.filter { abs(it.timestampMs - bucketTimeMs) <= windowMs }
            val localRiskLevel = windowSpoofing.map { it.riskLevel }.maxOrNull() ?: "NORMAL"
            val localAnomalyFlags = windowSpoofing.flatMap { event ->
                event.triggeredTypes.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            }.distinct()

            snapshots.add(
                TelemetryEvalSnapshot(
                    schemaVersion = "1.0",
                    sessionId = anonymizedSessionId,
                    windowIndex = windowIndex,
                    dtS = dtS,
                    constellations = constellations,
                    satellitesVisible = satellitesVisible,
                    satellitesUsedInFix = satellitesUsedInFix,
                    cn0DbhzMean = cn0Mean,
                    cn0DbhzMax = cn0Max,
                    carrierFrequenciesMhz = frequencies,
                    fusedVsGpsDiffM = fusedVsGpsDiffM,
                    positionJumpM = positionJumpM,
                    cellRadioType = cellRadioType,
                    cellRsrpDbm = cellRsrpDbm,
                    cellSinrDb = cellSinrDb,
                    cellChanged = cellChanged,
                    localRiskLevel = localRiskLevel,
                    localAnomalyFlags = localAnomalyFlags,
                    agcDbDelta = null,
                    notes = ""
                )
            )

            prevTimestampMs = bucketTimeMs
            windowIndex++
        }

        return snapshots
    }

    private fun constellationName(type: Int): String = when (type) {
        1 -> "GPS"
        2 -> "SBAS"
        3 -> "GALILEO"
        4 -> "GLONASS"
        5 -> "BEIDOU"
        6 -> "QZSS"
        7 -> "NAVIC"
        else -> "OTHER"
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0 // Earth radius in meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * asin(sqrt(a))
        return r * c
    }
}
