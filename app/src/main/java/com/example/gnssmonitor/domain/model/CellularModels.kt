package com.example.gnssmonitor.domain.model

data class CellInfoSnapshot(
    val cellType: String,
    val isRegistered: Boolean,
    val mcc: String?,
    val mnc: String?,
    val cellId: String?,
    val areaCode: String?,
    val pci: String?,
    val arfcn: String?,
    val dbm: Int?,
    val rsrp: Int?,
    val rsrq: Int?,
    val rssnr: Int?,
    val timingAdvance: Int?
)

data class CellularTelemetryState(
    val hasPermission: Boolean = false,
    val registeredCell: CellInfoSnapshot? = null,
    val neighboringCells: List<CellInfoSnapshot> = emptyList(),
    val cells: List<CellInfoSnapshot> = emptyList()
)