package com.example.gnssmonitor.presentation.telemetry

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.SatelliteInfo
import com.example.gnssmonitor.domain.model.constellationShortCode
import java.util.Locale

@Composable
fun SatellitesTableSection(
    satellites: List<SatelliteInfo>,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.title_satellites_table, satellites.size),
                style = MaterialTheme.typography.titleMedium
            )

            if (satellites.isEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_no_satellites_table),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SatelliteTableHeader()
                HorizontalDivider()

                satellites.forEach { sat ->
                    SatelliteTableRow(sat = sat)
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun SatelliteTableHeader() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.col_sv), modifier = Modifier.width(76.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.col_fix), modifier = Modifier.width(44.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.col_cn0), modifier = Modifier.width(74.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.col_el_az), modifier = Modifier.width(88.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.col_freq), modifier = Modifier.width(76.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.col_data), modifier = Modifier.width(72.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SatelliteTableRow(sat: SatelliteInfo) {
    val svLabel = "${constellationShortCode(sat.constellationType)}${sat.svid}"
    val fixLabel = if (sat.usedInFix) "FIX" else "—"
    val cn0Label = String.format(Locale.US, "%.1f dB", sat.cn0DbHz)
    val elAzLabel = String.format(Locale.US, "%.0f° / %.0f°", sat.elevationDeg, sat.azimuthDeg)
    val freqLabel = sat.carrierFrequencyMhz?.let {
        String.format(Locale.US, "%.1f", it)
    } ?: "—"
    val dataFlags = buildList {
        if (sat.hasEphemeris) add("EPH")
        if (sat.hasAlmanac) add("ALM")
    }.joinToString("/").ifEmpty { "—" }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(svLabel, modifier = Modifier.width(76.dp), style = MaterialTheme.typography.bodySmall)
        Text(fixLabel, modifier = Modifier.width(44.dp), style = MaterialTheme.typography.bodySmall)
        Text(cn0Label, modifier = Modifier.width(74.dp), style = MaterialTheme.typography.bodySmall)
        Text(elAzLabel, modifier = Modifier.width(88.dp), style = MaterialTheme.typography.bodySmall)
        Text(freqLabel, modifier = Modifier.width(76.dp), style = MaterialTheme.typography.bodySmall)
        Text(dataFlags, modifier = Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall)
    }
}