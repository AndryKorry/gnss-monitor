package com.example.gnssmonitor.data.telephony

import com.example.gnssmonitor.domain.model.CellInfoSnapshot
import com.example.gnssmonitor.domain.model.CellularTelemetryState

internal object CellularSnapshotNormalizer {

    fun sanitizeInt(value: Int?): Int? {
        if (value == null || value == Int.MAX_VALUE) return null
        return value
    }

    fun sanitizeLong(value: Long?): Long? {
        if (value == null || value == Long.MAX_VALUE) return null
        return value
    }

    fun sanitizeString(value: String?): String? {
        if (value == null) return null
        val trimmed = value.trim()
        if (trimmed.isEmpty() || trimmed == "null") return null
        return trimmed
    }

    fun cellKey(cell: CellInfoSnapshot): List<String?> = listOf(
        cell.cellType,
        cell.mcc,
        cell.mnc,
        cell.cellId,
        cell.areaCode,
        cell.pci,
        cell.arfcn
    )

    fun buildState(
        hasPermission: Boolean,
        parsedCells: List<CellInfoSnapshot>
    ): CellularTelemetryState {
        val uniqueCells = parsedCells.distinctBy(::cellKey)
        val registered = uniqueCells.firstOrNull { it.isRegistered } ?: uniqueCells.firstOrNull()
        val neighbors = if (registered != null) {
            uniqueCells.filter { it !== registered }
        } else {
            emptyList()
        }
        return CellularTelemetryState(
            hasPermission = hasPermission,
            registeredCell = registered,
            neighboringCells = neighbors,
            cells = uniqueCells
        )
    }
}
