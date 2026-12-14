package com.example.gnssmonitor.domain.model

data class FixSnapshot(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val altitudeMeters: Double,
    val timestampMs: Long,
    val provider: String,
    val isMock: Boolean
)

data class SatelliteInfo(
    val constellationType: Int,
    val svid: Int,
    val cn0DbHz: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val usedInFix: Boolean,
    val hasEphemeris: Boolean,
    val hasAlmanac: Boolean,
    val carrierFrequencyMhz: Float?
)

data class GnssSnapshot(
    val visibleSatellites: Int = 0,
    val usedInFixSatellites: Int = 0,
    val avgCn0DbHz: Float = 0f,
    val maxCn0DbHz: Float = 0f,
    val constellationCounts: Map<Int, Int> = emptyMap(),
    val satellites: List<SatelliteInfo> = emptyList()
)

data class LocationTelemetryState(
    val hasFinePermission: Boolean = false,
    val isGpsEnabled: Boolean = false,
    val gpsFix: FixSnapshot? = null,
    val fusedFix: FixSnapshot? = null,
    val gnss: GnssSnapshot = GnssSnapshot(),
    val cellular: CellularTelemetryState = CellularTelemetryState(),
    val spoofingResult: SpoofingDetectionResult = SpoofingDetectionResult(),
    val errorMessage: String? = null
)