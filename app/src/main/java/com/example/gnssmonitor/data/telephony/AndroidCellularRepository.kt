package com.example.gnssmonitor.data.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthWcdma
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.gnssmonitor.domain.model.CellInfoSnapshot
import com.example.gnssmonitor.domain.model.CellularTelemetryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AndroidCellularRepository(
    private val context: Context
) {
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    private val _cellularState = MutableStateFlow(CellularTelemetryState())
    val cellularState: StateFlow<CellularTelemetryState> = _cellularState.asStateFlow()

    private var telephonyCallback: Any? = null

    fun hasPhonePermissions(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val readPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        return fineLocation && readPhoneState
    }

    @SuppressLint("MissingPermission")
    fun refresh() {
        val permitted = hasPhonePermissions()
        _cellularState.update { it.copy(hasPermission = permitted) }
        if (!permitted) return

        try {
            telephonyManager.requestCellInfoUpdate(
                context.mainExecutor,
                object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(activeCellInfo: List<CellInfo>) {
                        updateCellInfo(activeCellInfo)
                    }
                }
            )
        } catch (_: Exception) {
            runCatching {
                val cellInfoList = telephonyManager.allCellInfo ?: emptyList()
                updateCellInfo(cellInfoList)
            }
        }
    }

    fun startUpdates() {
        refresh()
        if (!hasPhonePermissions()) return

        val callback = object : TelephonyCallback(), TelephonyCallback.CellInfoListener {
            override fun onCellInfoChanged(activeCellInfo: List<CellInfo>) {
                updateCellInfo(activeCellInfo)
            }
        }
        telephonyCallback = callback
        try {
            telephonyManager.registerTelephonyCallback(
                context.mainExecutor,
                callback
            )
        } catch (_: SecurityException) {
        }
    }

    fun stopUpdates() {
        (telephonyCallback as? TelephonyCallback)?.let {
            telephonyManager.unregisterTelephonyCallback(it)
        }
        telephonyCallback = null
    }

    private val knownCells = mutableMapOf<String, CellInfoSnapshot>()

    private fun updateCellInfo(cellInfoList: List<CellInfo>) {
        val parsed = cellInfoList.mapNotNull { parseCellInfo(it) }
        for (cell in parsed) {
            val key = "${cell.cellType}-${cell.mcc}-${cell.mnc}-${cell.cellId}-${cell.areaCode}-${cell.pci}-${cell.arfcn}"
            knownCells[key] = cell
        }

        val allKnown = knownCells.values.toList()
        val registered = parsed.firstOrNull { it.isRegistered }
            ?: allKnown.firstOrNull { it.isRegistered }
            ?: parsed.firstOrNull()
            ?: allKnown.firstOrNull()

        val neighbors = allKnown.filter { it != registered }

        _cellularState.update {
            it.copy(
                hasPermission = true,
                registeredCell = registered,
                neighboringCells = neighbors,
                cells = allKnown
            )
        }
    }

    private fun parseCellInfo(cellInfo: CellInfo): CellInfoSnapshot? {
        return when (cellInfo) {
            is CellInfoLte -> {
                val id = cellInfo.cellIdentity
                val signal = cellInfo.cellSignalStrength as CellSignalStrengthLte
                CellInfoSnapshot(
                    cellType = "LTE (4G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = sanitizeString(id.mccString),
                    mnc = sanitizeString(id.mncString),
                    cellId = sanitizeInt(id.ci)?.toString(),
                    areaCode = sanitizeInt(id.tac)?.toString(),
                    pci = sanitizeInt(id.pci)?.toString(),
                    arfcn = sanitizeInt(id.earfcn)?.toString(),
                    dbm = sanitizeInt(signal.dbm),
                    rsrp = sanitizeInt(signal.rsrp),
                    rsrq = sanitizeInt(signal.rsrq),
                    rssnr = sanitizeInt(signal.rssnr),
                    timingAdvance = sanitizeInt(signal.timingAdvance)
                )
            }

            is CellInfoNr -> {
                val id = cellInfo.cellIdentity as? android.telephony.CellIdentityNr ?: return null
                val signal = cellInfo.cellSignalStrength as? CellSignalStrengthNr
                CellInfoSnapshot(
                    cellType = "NR (5G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = sanitizeString(id.mccString),
                    mnc = sanitizeString(id.mncString),
                    cellId = sanitizeLong(id.nci)?.toString(),
                    areaCode = sanitizeInt(id.tac)?.toString(),
                    pci = sanitizeInt(id.pci)?.toString(),
                    arfcn = sanitizeInt(id.nrarfcn)?.toString(),
                    dbm = sanitizeInt(signal?.dbm),
                    rsrp = sanitizeInt(signal?.ssRsrp),
                    rsrq = sanitizeInt(signal?.ssRsrq),
                    rssnr = sanitizeInt(signal?.ssSinr),
                    timingAdvance = null
                )
            }

            is CellInfoWcdma -> {
                val id = cellInfo.cellIdentity
                val signal = cellInfo.cellSignalStrength as CellSignalStrengthWcdma
                CellInfoSnapshot(
                    cellType = "WCDMA (3G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = sanitizeString(id.mccString),
                    mnc = sanitizeString(id.mncString),
                    cellId = sanitizeInt(id.cid)?.toString(),
                    areaCode = sanitizeInt(id.lac)?.toString(),
                    pci = sanitizeInt(id.psc)?.toString(),
                    arfcn = sanitizeInt(id.uarfcn)?.toString(),
                    dbm = sanitizeInt(signal.dbm),
                    rsrp = null,
                    rsrq = null,
                    rssnr = null,
                    timingAdvance = null
                )
            }

            is CellInfoGsm -> {
                val id = cellInfo.cellIdentity
                val signal = cellInfo.cellSignalStrength as CellSignalStrengthGsm
                CellInfoSnapshot(
                    cellType = "GSM (2G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = sanitizeString(id.mccString),
                    mnc = sanitizeString(id.mncString),
                    cellId = sanitizeInt(id.cid)?.toString(),
                    areaCode = sanitizeInt(id.lac)?.toString(),
                    pci = sanitizeInt(id.bsic)?.toString(),
                    arfcn = sanitizeInt(id.arfcn)?.toString(),
                    dbm = sanitizeInt(signal.dbm),
                    rsrp = null,
                    rsrq = null,
                    rssnr = null,
                    timingAdvance = null
                )
            }

            else -> null
        }
    }

    private fun sanitizeInt(value: Int?): Int? {
        if (value == null || value == Int.MAX_VALUE) return null
        return value
    }

    private fun sanitizeLong(value: Long?): Long? {
        if (value == null || value == Long.MAX_VALUE) return null
        return value
    }

    private fun sanitizeString(value: String?): String? {
        if (value.isNull_or_blank()) return null
        return value
    }

    private fun String?.isNull_or_blank(): Boolean {
        return this == null || this.trim().isEmpty() || this == "null"
    }
}