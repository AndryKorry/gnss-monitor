package com.example.gnssmonitor.presentation.telemetry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.CellInfoSnapshot
import com.example.gnssmonitor.domain.model.CellularTelemetryState

@Composable
fun CellularCard(
    cellular: CellularTelemetryState,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.title_cellular_telemetry),
                style = MaterialTheme.typography.titleMedium
            )

            if (!cellular.hasPermission) {
                Text(
                    text = stringResource(R.string.lbl_no_cellular_data),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            val allCells = (listOfNotNull(cellular.registeredCell) + cellular.neighboringCells + cellular.cells)
                .distinctBy { listOf(it.cellType, it.mcc, it.mnc, it.cellId, it.areaCode, it.pci, it.arfcn) }

            if (allCells.isEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_no_cellular_data),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            val reg = allCells.firstOrNull { it.isRegistered } ?: allCells.firstOrNull()
            val others = allCells.filter { it != reg }

            if (reg != null) {
                Text(
                    text = stringResource(R.string.lbl_registered_cell),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                CellDetailContent(cell = reg)
            }

            if (others.isNotEmpty()) {
                if (reg != null) {
                    HorizontalDivider()
                }
                Text(
                    text = stringResource(R.string.lbl_neighboring_cells, others.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                others.forEach { cell ->
                    CellDetailContent(cell = cell)
                }
            }
        }
    }
}

@Composable
private fun CellDetailContent(cell: CellInfoSnapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val opMcc = cell.mcc ?: "—"
        val opMnc = cell.mnc ?: "—"
        val type = cell.cellType
        val regStatus = stringResource(
            if (cell.isRegistered) R.string.cell_status_registered else R.string.cell_status_unconnected
        )

        Text(
            text = "${stringResource(R.string.fmt_cell_operator, opMcc, opMnc, type)} $regStatus",
            style = MaterialTheme.typography.bodyMedium
        )

        val cId = cell.cellId ?: "—"
        val tac = cell.areaCode ?: "—"
        Text(
            text = stringResource(R.string.fmt_cell_identity, cId, tac),
            style = MaterialTheme.typography.bodySmall
        )

        val pci = cell.pci ?: "—"
        val arfcn = cell.arfcn ?: "—"
        Text(
            text = stringResource(R.string.fmt_cell_pci_arfcn, pci, arfcn),
            style = MaterialTheme.typography.bodySmall
        )

        val dbm = cell.dbm ?: 0
        val rsrp = cell.rsrp ?: 0
        val rsrq = cell.rsrq ?: 0
        Text(
            text = stringResource(R.string.fmt_cell_signal_rsrp, dbm, rsrp, rsrq),
            style = MaterialTheme.typography.bodySmall
        )

        val sinr = cell.rssnr ?: 0
        val ta = cell.timingAdvance?.toString() ?: "—"
        Text(
            text = stringResource(R.string.fmt_cell_sinr_ta, sinr, ta),
            style = MaterialTheme.typography.bodySmall
        )
    }
}
