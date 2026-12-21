package com.example.gnssmonitor.domain.model

data class TelemetryEvalSnapshot(
    val schemaVersion: String = "1.0",
    val sessionId: String,
    val windowIndex: Int,
    val dtS: Double,
    val constellations: List<String>,
    val satellitesVisible: Int,
    val satellitesUsedInFix: Int,
    val cn0DbhzMean: Double?,
    val cn0DbhzMax: Double?,
    val carrierFrequenciesMhz: List<Double>,
    val fusedVsGpsDiffM: Double?,
    val positionJumpM: Double?,
    val cellRadioType: String?,
    val cellRsrpDbm: Int?,
    val cellSinrDb: Int?,
    val cellChanged: Boolean,
    val localRiskLevel: String,
    val localAnomalyFlags: List<String>,
    val agcDbDelta: Double? = null,
    val notes: String = ""
) {
    fun toJsonMap(): Map<String, Any?> {
        return mapOf(
            "schema_version" to schemaVersion,
            "session_id" to sessionId,
            "window_index" to windowIndex,
            "dt_s" to dtS,
            "constellations" to constellations,
            "satellites_visible" to satellitesVisible,
            "satellites_used_in_fix" to satellitesUsedInFix,
            "cn0_dbhz_mean" to cn0DbhzMean,
            "cn0_dbhz_max" to cn0DbhzMax,
            "carrier_frequencies_mhz" to carrierFrequenciesMhz,
            "fused_vs_gps_diff_m" to fusedVsGpsDiffM,
            "position_jump_m" to positionJumpM,
            "cell_radio_type" to cellRadioType,
            "cell_rsrp_dbm" to cellRsrpDbm,
            "cell_sinr_db" to cellSinrDb,
            "cell_changed" to cellChanged,
            "local_risk_level" to localRiskLevel,
            "local_anomaly_flags" to localAnomalyFlags,
            "agc_db_delta" to agcDbDelta,
            "notes" to notes
        )
    }

    fun toJsonString(): String {
        val map = toJsonMap()
        val sb = StringBuilder("{")
        var first = true
        for ((k, v) in map) {
            if (!first) sb.append(",")
            first = false
            sb.append("\"").append(k).append("\":")
            sb.append(formatJsonValue(v))
        }
        sb.append("}")
        return sb.toString()
    }

    private fun formatJsonValue(v: Any?): String {
        return when (v) {
            null -> "null"
            is String -> "\"" + escapeJson(v) + "\""
            is Number, is Boolean -> v.toString()
            is List<*> -> {
                val sb = StringBuilder("[")
                var firstItem = true
                for (item in v) {
                    if (!firstItem) sb.append(",")
                    firstItem = false
                    sb.append(formatJsonValue(item))
                }
                sb.append("]")
                sb.toString()
            }
            else -> "\"" + escapeJson(v.toString()) + "\""
        }
    }

    private fun escapeJson(s: String): String {
        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\b", "\\b")
            .replace("\u000c", "\\f")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }
}

fun List<TelemetryEvalSnapshot>.toJsonL(): String {
    return joinToString("\n") { it.toJsonString() }
}
