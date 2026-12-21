package com.example.gnssmonitor.data.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.CellIdentityNr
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

    private var telephonyCallback: TelephonyCallback? = null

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
        stopUpdates()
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
            telephonyCallback = null
        }
    }

    fun stopUpdates() {
        telephonyCallback?.let {
            runCatching { telephonyManager.unregisterTelephonyCallback(it) }
        }
        telephonyCallback = null
    }

    private fun updateCellInfo(cellInfoList: List<CellInfo>) {
        val parsed = cellInfoList.mapNotNull(::parseCellInfo)
        _cellularState.value = CellularSnapshotNormalizer.buildState(
            hasPermission = true,
            parsedCells = parsed
        )
    }

    private fun parseCellInfo(cellInfo: CellInfo): CellInfoSnapshot? {
        return when (cellInfo) {
            is CellInfoLte -> {
                val id = cellInfo.cellIdentity
                val signal = cellInfo.cellSignalStrength as CellSignalStrengthLte
                CellInfoSnapshot(
                    cellType = "LTE (4G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = CellularSnapshotNormalizer.sanitizeString(id.mccString),
                    mnc = CellularSnapshotNormalizer.sanitizeString(id.mncString),
                    cellId = CellularSnapshotNormalizer.sanitizeInt(id.ci)?.toString(),
                    areaCode = CellularSnapshotNormalizer.sanitizeInt(id.tac)?.toString(),
                    pci = CellularSnapshotNormalizer.sanitizeInt(id.pci)?.toString(),
                    arfcn = CellularSnapshotNormalizer.sanitizeInt(id.earfcn)?.toString(),
                    dbm = CellularSnapshotNormalizer.sanitizeInt(signal.dbm),
                    rsrp = CellularSnapshotNormalizer.sanitizeInt(signal.rsrp),
                    rsrq = CellularSnapshotNormalizer.sanitizeInt(signal.rsrq),
                    rssnr = CellularSnapshotNormalizer.sanitizeInt(signal.rssnr),
                    timingAdvance = CellularSnapshotNormalizer.sanitizeInt(signal.timingAdvance)
                )
            }

            is CellInfoNr -> {
                val id = cellInfo.cellIdentity as? CellIdentityNr ?: return null
                val signal = cellInfo.cellSignalStrength as? CellSignalStrengthNr
                CellInfoSnapshot(
                    cellType = "NR (5G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = CellularSnapshotNormalizer.sanitizeString(id.mccString),
                    mnc = CellularSnapshotNormalizer.sanitizeString(id.mncString),
                    cellId = CellularSnapshotNormalizer.sanitizeLong(id.nci)?.toString(),
                    areaCode = CellularSnapshotNormalizer.sanitizeInt(id.tac)?.toString(),
                    pci = CellularSnapshotNormalizer.sanitizeInt(id.pci)?.toString(),
                    arfcn = CellularSnapshotNormalizer.sanitizeInt(id.nrarfcn)?.toString(),
                    dbm = CellularSnapshotNormalizer.sanitizeInt(signal?.dbm),
                    rsrp = CellularSnapshotNormalizer.sanitizeInt(signal?.ssRsrp),
                    rsrq = CellularSnapshotNormalizer.sanitizeInt(signal?.ssRsrq),
                    rssnr = CellularSnapshotNormalizer.sanitizeInt(signal?.ssSinr),
                    timingAdvance = null
                )
            }

            is CellInfoWcdma -> {
                val id = cellInfo.cellIdentity
                val signal = cellInfo.cellSignalStrength as CellSignalStrengthWcdma
                CellInfoSnapshot(
                    cellType = "WCDMA (3G)",
                    isRegistered = cellInfo.isRegistered,
                    mcc = CellularSnapshotNormalizer.sanitizeString(id.mccString),
                    mnc = CellularSnapshotNormalizer.sanitizeString(id.mncString),
                    cellId = CellularSnapshotNormalizer.sanitizeInt(id.cid)?.toString(),
                    areaCode = CellularSnapshotNormalizer.sanitizeInt(id.lac)?.toString(),
                    pci = CellularSnapshotNormalizer.sanitizeInt(id.psc)?.toString(),
                    arfcn = CellularSnapshotNormalizer.sanitizeInt(id.uarfcn)?.toString(),
                    dbm = CellularSnapshotNormalizer.sanitizeInt(signal.dbm),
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
                    mcc = CellularSnapshotNormalizer.sanitizeString(id.mccString),
                    mnc = CellularSnapshotNormalizer.sanitizeString(id.mncString),
                    cellId = CellularSnapshotNormalizer.sanitizeInt(id.cid)?.toString(),
                    areaCode = CellularSnapshotNormalizer.sanitizeInt(id.lac)?.toString(),
                    pci = CellularSnapshotNormalizer.sanitizeInt(id.bsic)?.toString(),
                    arfcn = CellularSnapshotNormalizer.sanitizeInt(id.arfcn)?.toString(),
                    dbm = CellularSnapshotNormalizer.sanitizeInt(signal.dbm),
                    rsrp = null,
                    rsrq = null,
                    rssnr = null,
                    timingAdvance = null
                )
            }

            else -> null
        }
    }
}
