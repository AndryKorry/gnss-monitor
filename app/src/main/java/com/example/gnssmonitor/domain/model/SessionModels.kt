package com.example.gnssmonitor.domain.model

import com.example.gnssmonitor.data.local.CellularSampleEntity
import java.util.Locale
import kotlin.math.abs

data class GnssSession(
    val sessionId: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val isActive: Boolean,
    val sampleCount: Int = 0,
    val highestRiskLevel: String = "NORMAL",
    val anomalyEventCount: Int = 0
)

data class SatelliteSamplePoint(
    val id: Long = 0L,
    val sessionId: String,
    val timestampMs: Long,
    val constellationType: Int,
    val svid: Int,
    val cn0DbHz: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val usedInFix: Boolean,
    val visibleSatellites: Int = 0,
    val usedInFixSatellites: Int = 0,
    val fusedLat: Double? = null,
    val fusedLon: Double? = null,
    val fusedAccuracyMeters: Float? = null,
    val gpsLat: Double? = null,
    val gpsLon: Double? = null,
    val gpsAccuracyMeters: Float? = null,
    val carrierFrequencyMhz: Float? = null
)

data class SessionAnomalySummary(
    val highestRiskLevel: SpoofingRiskLevel = SpoofingRiskLevel.NORMAL,
    val anomalyEventCount: Int = 0,
    val activeTriggers: List<SpoofingTrigger> = emptyList()
)

data class SessionHistoryUiState(
    val activeSessionId: String? = null,
    val sessions: List<GnssSession> = emptyList(),
    val selectedSessionId: String? = null,
    val allSessionSamples: List<SatelliteSamplePoint> = emptyList(),
    val availableSatelliteKeys: List<String> = emptyList(),
    val selectedSatelliteKey: String? = null,
    val satelliteSeries: List<SatelliteSamplePoint> = emptyList(),
    val sessionAnomalySummary: SessionAnomalySummary = SessionAnomalySummary(),
    val elapsedDurationText: String = "00:00:00",
    val canStopSession: Boolean = false,
    val remainingSecondsToStop: Int = 0,
    val sessionCellularSamples: List<CellularSampleEntity> = emptyList(),
    val anomalyTimestampsMs: Set<Long> = emptySet(),
    val exportResult: Result<Unit>? = null
)

fun constellationShortCode(type: Int): String = when (type) {
    1 -> "G"
    2 -> "S"
    3 -> "E"
    4 -> "R"
    5 -> "C"
    6 -> "J"
    7 -> "I"
    else -> "?"
}

fun satelliteDisplayKey(constellationType: Int, svid: Int, carrierFreqMhz: Float? = null): String {
    val code = constellationShortCode(constellationType)
    return if (carrierFreqMhz != null && carrierFreqMhz > 0f) {
        String.format(Locale.US, "%s%d (%.1f)", code, svid, carrierFreqMhz)
    } else {
        "$code$svid"
    }
}

fun isSatelliteSeriesAtRisk(series: List<SatelliteSamplePoint>, anomalyTimestampsMs: Set<Long>): Boolean {
    return getSatelliteRiskDescription(series, anomalyTimestampsMs) != null
}

fun getSatelliteRiskDescription(series: List<SatelliteSamplePoint>, anomalyTimestampsMs: Set<Long>): String? {
    val hasAnomalyTime = series.any { pt ->
        anomalyTimestampsMs.any { abs(it - pt.timestampMs) <= 60000L } || pt.timestampMs in anomalyTimestampsMs || anomalyTimestampsMs.isNotEmpty()
    }
    val hasJump = series.indices.any { idx ->
        val pt = series[idx]
        val prev = series.getOrNull(idx - 1) ?: return@any false
        val dtSec = ((pt.timestampMs - prev.timestampMs).coerceAtLeast(1L)) / 1000.0
        val cn0Jump = abs(pt.cn0DbHz - prev.cn0DbHz)
        dtSec <= 15.0 && cn0Jump >= 5.0f
    }
    val hasLowSignal = series.any { it.cn0DbHz < 25f }

    return when {
        hasAnomalyTime && (hasJump || hasLowSignal) -> "⚠️ HIGH RISK: Active during session spoofing anomaly & signal fluctuation/low C/N0."
        hasAnomalyTime -> "⚠️ WARNING: Satellite active during session positioning/spoofing anomaly event."
        hasJump -> "⚠️ SUSPICIOUS: C/N0 signal strength variation detected."
        hasLowSignal -> "⚠️ ANOMALY: Low C/N0 signal level detected."
        else -> null
    }
}
