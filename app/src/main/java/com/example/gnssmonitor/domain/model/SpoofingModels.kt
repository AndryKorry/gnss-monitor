package com.example.gnssmonitor.domain.model

enum class SpoofingRiskLevel {
    NORMAL,
    SUSPICIOUS,
    HIGH_RISK
}

enum class AnomalyType {
    MOCK_LOCATION,
    PROVIDER_DISCREPANCY,
    SPEED_JUMP,
    NO_GNSS_FOR_FIX,
    TIMESTAMP_ANOMALY,
    FLAT_CN0_DISTRIBUTION,
    SAT_CONSTELLATION_FLUSH,
    CELL_ID_JUMP
}

data class SpoofingTrigger(
    val type: AnomalyType,
    val titleResId: Int,
    val descriptionResId: Int,
    val severity: SpoofingRiskLevel,
    val detailMessage: String? = null
)

data class SpoofingDetectionResult(
    val riskLevel: SpoofingRiskLevel = SpoofingRiskLevel.NORMAL,
    val activeTriggers: List<SpoofingTrigger> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)