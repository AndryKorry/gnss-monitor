package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.AnomalyType
import com.example.gnssmonitor.domain.model.FixSnapshot
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SpoofingDetectionResult
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.model.SpoofingTrigger
import com.example.gnssmonitor.domain.util.haversineMeters
import java.util.Locale
import kotlin.math.abs

class SpoofingDetector(
    private val clock: () -> Long = System::currentTimeMillis
) {

    private var previousGpsFix: FixSnapshot? = null
    private var previousVisibleSatCount: Int? = null
    private var previousRegisteredCellId: String? = null
    private var lastCellFix: FixSnapshot? = null

    private var lastSpeedJumpTrigger: SpoofingTrigger? = null
    private var lastSatFlushTrigger: SpoofingTrigger? = null
    private var lastCellJumpTrigger: SpoofingTrigger? = null

    fun evaluate(
        telemetry: LocationTelemetryState,
        updateGps: Boolean = true,
        updateGnss: Boolean = true,
        updateCell: Boolean = true
    ): SpoofingDetectionResult {
        val triggers = mutableListOf<SpoofingTrigger>()
        val nowMs = clock()

        val gpsFix = telemetry.gpsFix
        val fusedFix = telemetry.fusedFix
        val gnss = telemetry.gnss
        val cell = telemetry.cellular.registeredCell
        val prevGpsFix = previousGpsFix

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
                val distanceMeters = haversineMeters(
                    fusedFix.latitude, fusedFix.longitude,
                    gpsFix.latitude, gpsFix.longitude
                )
                if (distanceMeters > 200.0) {
                    triggers.add(
                        SpoofingTrigger(
                            type = AnomalyType.PROVIDER_DISCREPANCY,
                            titleResId = R.string.trig_provider_discrepancy_title,
                            descriptionResId = R.string.trig_provider_discrepancy_desc,
                            severity = if (distanceMeters > 500.0) {
                                SpoofingRiskLevel.HIGH_RISK
                            } else {
                                SpoofingRiskLevel.SUSPICIOUS
                            },
                            detailMessage = String.format(Locale.US, "%.0f m", distanceMeters)
                        )
                    )
                }
            }
        }

        // 3. Kinematic Jumps (Impossible speed between consecutive GPS fixes)
        if (updateGps) {
            var speedTrigger: SpoofingTrigger? = null
            if (prevGpsFix != null && gpsFix != null) {
                val dtSec = (gpsFix.timestampMs - prevGpsFix.timestampMs) / 1000f
                if (dtSec in 0.5f..30f) {
                    val distMeters = haversineMeters(
                        prevGpsFix.latitude, prevGpsFix.longitude,
                        gpsFix.latitude, gpsFix.longitude
                    )
                    val speedMps = distMeters / dtSec
                    // > 100 m/s (360 km/h) without large accuracy uncertainty
                    if (speedMps > 100.0 && gpsFix.accuracyMeters < 30f && prevGpsFix.accuracyMeters < 30f) {
                        speedTrigger = SpoofingTrigger(
                            type = AnomalyType.SPEED_JUMP,
                            titleResId = R.string.trig_speed_jump_title,
                            descriptionResId = R.string.trig_speed_jump_desc,
                            severity = SpoofingRiskLevel.HIGH_RISK,
                            detailMessage = String.format(
                                Locale.US,
                                "%.0f m/s (%.0f km/h)",
                                speedMps,
                                speedMps * 3.6
                            )
                        )
                    }
                }
            }
            lastSpeedJumpTrigger = speedTrigger
            if (gpsFix != null) {
                previousGpsFix = gpsFix
            }
        }
        lastSpeedJumpTrigger?.let { triggers.add(it) }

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
            val clockDiffSec = abs(nowMs - gpsFix.timestampMs) / 1000f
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
                            detailMessage = String.format(
                                Locale.US,
                                "C/N0 range: %.1f dB-Hz",
                                maxCn0 - minCn0
                            )
                        )
                    )
                }
            }
        }

        // 7. Sudden Satellite Constellation Flush
        if (updateGnss) {
            var flushTrigger: SpoofingTrigger? = null
            previousVisibleSatCount?.let { prevCount ->
                if (prevCount >= 8 && gnss.visibleSatellites == 0) {
                    flushTrigger = SpoofingTrigger(
                        type = AnomalyType.SAT_CONSTELLATION_FLUSH,
                        titleResId = R.string.trig_sat_flush_title,
                        descriptionResId = R.string.trig_sat_flush_desc,
                        severity = SpoofingRiskLevel.SUSPICIOUS
                    )
                }
            }
            lastSatFlushTrigger = flushTrigger
            previousVisibleSatCount = gnss.visibleSatellites
        }
        lastSatFlushTrigger?.let { triggers.add(it) }

        // 8. Cell ID Jump Without Movement
        if (updateCell && cell?.cellId != null) {
            val prevCell = previousRegisteredCellId
            if (prevCell != null && cell.cellId != prevCell) {
                var cellTrigger: SpoofingTrigger? = null
                val referenceFix = lastCellFix ?: prevGpsFix
                if (referenceFix != null && gpsFix != null) {
                    val movedMeters = haversineMeters(
                        referenceFix.latitude, referenceFix.longitude,
                        gpsFix.latitude, gpsFix.longitude
                    )
                    if (movedMeters < 50.0) {
                        cellTrigger = SpoofingTrigger(
                            type = AnomalyType.CELL_ID_JUMP,
                            titleResId = R.string.trig_cell_id_jump_title,
                            descriptionResId = R.string.trig_cell_id_jump_desc,
                            severity = SpoofingRiskLevel.SUSPICIOUS,
                            detailMessage = "Cell ID: $prevCell ➔ ${cell.cellId}"
                        )
                    }
                }
                lastCellJumpTrigger = cellTrigger
                previousRegisteredCellId = cell.cellId
                lastCellFix = gpsFix
            } else if (prevCell == null) {
                previousRegisteredCellId = cell.cellId
                lastCellFix = gpsFix
            } else if (lastCellFix == null && gpsFix != null) {
                lastCellFix = gpsFix
            }
        }
        lastCellJumpTrigger?.let { triggers.add(it) }

        // Determine Overall Risk Level
        val riskLevel = when {
            triggers.any { it.severity == SpoofingRiskLevel.HIGH_RISK } -> SpoofingRiskLevel.HIGH_RISK
            triggers.any { it.severity == SpoofingRiskLevel.SUSPICIOUS } -> SpoofingRiskLevel.SUSPICIOUS
            else -> SpoofingRiskLevel.NORMAL
        }

        return SpoofingDetectionResult(
            riskLevel = riskLevel,
            activeTriggers = triggers,
            timestampMs = nowMs
        )
    }

    fun reset() {
        previousGpsFix = null
        previousVisibleSatCount = null
        previousRegisteredCellId = null
        lastCellFix = null
        lastSpeedJumpTrigger = null
        lastSatFlushTrigger = null
        lastCellJumpTrigger = null
    }
}
