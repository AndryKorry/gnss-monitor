package com.example.gnssmonitor.domain.usecase

import android.location.Location
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.AnomalyType
import com.example.gnssmonitor.domain.model.FixSnapshot
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SpoofingDetectionResult
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.model.SpoofingTrigger
import java.util.Locale
import kotlin.math.abs

class SpoofingDetector {

    private var previousGpsFix: FixSnapshot? = null
    private var previousVisibleSatCount: Int? = null
    private var previousRegisteredCellId: String? = null

    fun evaluate(telemetry: LocationTelemetryState): SpoofingDetectionResult {
        val triggers = mutableListOf<SpoofingTrigger>()

        val gpsFix = telemetry.gpsFix
        val fusedFix = telemetry.fusedFix
        val gnss = telemetry.gnss
        val cell = telemetry.cellular.registeredCell

        // 1. Mock / Simulated Coordinates Check
        if (gpsFix?.isMock == true || fusedFix?.isMock == true) {
            triggers.add(
                SpoofingTrigger(
                    type = AnomalyType.MOCK_LOCATION,
                    titleResId = R.string.trig_mock_location_title,
                    descriptionResId = R.string.trig_mock_location_desc,
                    severity = SpoofingRiskLevel.HIGH_RISK
                )
            )
        }

        // 2. Fused vs GPS Provider Discrepancy
        if (fusedFix != null && gpsFix != null) {
            if (fusedFix.accuracyMeters < 50f && gpsFix.accuracyMeters < 50f) {
                val results = FloatArray(1)
                Location.distanceBetween(
                    fusedFix.latitude, fusedFix.longitude,
                    gpsFix.latitude, gpsFix.longitude,
                    results
                )
                val distanceMeters = results[0]
                if (distanceMeters > 200f) {
                    triggers.add(
                        SpoofingTrigger(
                            type = AnomalyType.PROVIDER_DISCREPANCY,
                            titleResId = R.string.trig_provider_discrepancy_title,
                            descriptionResId = R.string.trig_provider_discrepancy_desc,
                            severity = if (distanceMeters > 500f) SpoofingRiskLevel.HIGH_RISK else SpoofingRiskLevel.SUSPICIOUS,
                            detailMessage = String.format(Locale.US, "%.0f m", distanceMeters)
                        )
                    )
                }
            }
        }

        // 3. Kinematic Jumps (Impossible speed between consecutive fixes)
        previousGpsFix?.let { prev ->
            if (gpsFix != null) {
                val dtSec = (gpsFix.timestampMs - prev.timestampMs) / 1000f
                if (dtSec in 0.5f..30f) {
                    val results = FloatArray(1)
                    Location.distanceBetween(
                        prev.latitude, prev.longitude,
                        gpsFix.latitude, gpsFix.longitude,
                        results
                    )
                    val distMeters = results[0]
                    val speedMps = distMeters / dtSec
                    // > 100 m/s (360 km/h) without large accuracy uncertainty
                    if (speedMps > 100f && gpsFix.accuracyMeters < 30f && prev.accuracyMeters < 30f) {
                        triggers.add(
                            SpoofingTrigger(
                                type = AnomalyType.SPEED_JUMP,
                                titleResId = R.string.trig_speed_jump_title,
                                descriptionResId = R.string.trig_speed_jump_desc,
                                severity = SpoofingRiskLevel.HIGH_RISK,
                                detailMessage = String.format(Locale.US, "%.0f m/s (%.0f km/h)", speedMps, speedMps * 3.6f)
                            )
                        )
                    }
                }
            }
        }
        if (gpsFix != null) {
            previousGpsFix = gpsFix
        }

        // 4. Ideal Fix without Visible/Used GNSS Satellites
        val activeFix = gpsFix ?: fusedFix
        if (activeFix != null && activeFix.accuracyMeters < 15f) {
            if (gnss.visibleSatellites == 0 || gnss.usedInFixSatellites == 0) {
                triggers.add(
                    SpoofingTrigger(
                        type = AnomalyType.NO_GNSS_FOR_FIX,
                        titleResId = R.string.trig_no_gnss_for_fix_title,
                        descriptionResId = R.string.trig_no_gnss_for_fix_desc,
                        severity = SpoofingRiskLevel.HIGH_RISK
                    )
                )
            }
        }

        // 5. Timestamp Anomaly
        if (gpsFix != null) {
            val clockDiffSec = abs(System.currentTimeMillis() - gpsFix.timestampMs) / 1000f
            if (clockDiffSec > 10f) {
                triggers.add(
                    SpoofingTrigger(
                        type = AnomalyType.TIMESTAMP_ANOMALY,
                        titleResId = R.string.trig_timestamp_anomaly_title,
                        descriptionResId = R.string.trig_timestamp_anomaly_desc,
                        severity = SpoofingRiskLevel.SUSPICIOUS,
                        detailMessage = String.format(Locale.US, "Δt = %.0f s", clockDiffSec)
                    )
                )
            }
        }

        // 6. Flat C/N0 Distribution (Signal generator signature)
        val sats = gnss.satellites
        if (sats.size >= 4) {
            val cn0List = sats.map { it.cn0DbHz }.filter { it > 10f }
            if (cn0List.size >= 4) {
                val minCn0 = cn0List.minOrNull() ?: 0f
                val maxCn0 = cn0List.maxOrNull() ?: 0f
                if ((maxCn0 - minCn0) < 1.0f && maxCn0 > 20f) {
                    triggers.add(
                        SpoofingTrigger(
                            type = AnomalyType.FLAT_CN0_DISTRIBUTION,
                            titleResId = R.string.trig_flat_cn0_title,
                            descriptionResId = R.string.trig_flat_cn0_desc,
                            severity = SpoofingRiskLevel.HIGH_RISK,
                            detailMessage = String.format(Locale.US, "C/N0 range: %.1f dB-Hz", maxCn0 - minCn0)
                        )
                    )
                }
            }
        }

        // 7. Sudden Satellite Constellation Flush
        previousVisibleSatCount?.let { prevCount ->
            if (prevCount >= 8 && gnss.visibleSatellites == 0) {
                triggers.add(
                    SpoofingTrigger(
                        type = AnomalyType.SAT_CONSTELLATION_FLUSH,
                        titleResId = R.string.trig_sat_flush_title,
                        descriptionResId = R.string.trig_sat_flush_desc,
                        severity = SpoofingRiskLevel.SUSPICIOUS
                    )
                )
            }
        }
        previousVisibleSatCount = gnss.visibleSatellites

        // 8. Cell ID Jump Without Movement
        if (cell?.cellId != null) {
            previousRegisteredCellId?.let { prevCell ->
                if (cell.cellId != prevCell) {
                    // Cell changed: check if GPS moved < 50m
                    previousGpsFix?.let { prevLoc ->
                        if (gpsFix != null) {
                            val results = FloatArray(1)
                            Location.distanceBetween(
                                prevLoc.latitude, prevLoc.longitude,
                                gpsFix.latitude, gpsFix.longitude,
                                results
                            )
                            if (results[0] < 50f) {
                                triggers.add(
                                    SpoofingTrigger(
                                        type = AnomalyType.CELL_ID_JUMP,
                                        titleResId = R.string.trig_cell_id_jump_title,
                                        descriptionResId = R.string.trig_cell_id_jump_desc,
                                        severity = SpoofingRiskLevel.SUSPICIOUS,
                                        detailMessage = "Cell ID: $prevCell ➔ ${cell.cellId}"
                                    )
                                )
                            }
                        }
                    }
                }
            }
            previousRegisteredCellId = cell.cellId
        }

        // Determine Overall Risk Level
        val riskLevel = when {
            triggers.any { it.severity == SpoofingRiskLevel.HIGH_RISK } -> SpoofingRiskLevel.HIGH_RISK
            triggers.any { it.severity == SpoofingRiskLevel.SUSPICIOUS } -> SpoofingRiskLevel.SUSPICIOUS
            else -> SpoofingRiskLevel.NORMAL
        }

        return SpoofingDetectionResult(
            riskLevel = riskLevel,
            activeTriggers = triggers,
            timestampMs = System.currentTimeMillis()
        )
    }

    fun reset() {
        previousGpsFix = null
        previousVisibleSatCount = null
        previousRegisteredCellId = null
    }
}