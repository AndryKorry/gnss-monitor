package com.example.gnssmonitor.presentation.telemetry

import android.location.GnssStatus
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.SatelliteInfo
import java.util.Locale

@Composable
fun Cn0BarChartCard(
    satellites: List<SatelliteInfo>,
    modifier: Modifier = Modifier
) {
    val maxScaleDbHz = 50f
    val activeColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.secondaryContainer
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.title_cn0_chart),
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(stringResource(R.string.lbl_in_fix), color = activeColor, style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.lbl_idle), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.lbl_scale), style = MaterialTheme.typography.labelSmall)
            }

            if (satellites.isEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_no_satellites_chart),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            val slotWidth = 36.dp
            val barWidth = 24.dp
            val barSpacing = 8.dp
            val totalSlotWidth = slotWidth + barSpacing
            val chartWidth = (totalSlotWidth.value * satellites.size).dp.coerceAtLeast(320.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Canvas(
                    modifier = Modifier
                        .width(chartWidth)
                        .height(160.dp)
                        .padding(top = 8.dp, bottom = 4.dp)
                ) {
                    val topPadding = 8.dp.toPx()
                    val bottomPadding = 8.dp.toPx()
                    val usableHeight = (size.height - topPadding - bottomPadding).coerceAtLeast(1f)

                    listOf(20f, 30f, 40f).forEach { level ->
                        val ratio = (level / maxScaleDbHz).coerceIn(0f, 1f)
                        val y = topPadding + usableHeight * (1f - ratio)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val bw = barWidth.toPx()
                    val slotW = slotWidth.toPx()
                    val sp = barSpacing.toPx()
                    val offsetInSlot = (slotW - bw) / 2f
                    val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                    satellites.forEachIndexed { index, sat ->
                        val clampedCn0 = sat.cn0DbHz.coerceIn(0f, maxScaleDbHz)
                        val barHeight = (clampedCn0 / maxScaleDbHz) * usableHeight
                        val x = index * (slotW + sp) + offsetInSlot
                        val y = topPadding + (usableHeight - barHeight)

                        val barColor: Color = if (sat.usedInFix) activeColor else idleColor
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, y),
                            size = Size(bw, barHeight.coerceAtLeast(2.dp.toPx())),
                            cornerRadius = radius
                        )
                    }
                }

                Row(
                    modifier = Modifier.width(chartWidth),
                    horizontalArrangement = Arrangement.spacedBy(barSpacing)
                ) {
                    satellites.forEach { sat ->
                        Column(
                            modifier = Modifier.width(slotWidth),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "${constellationShortCode(sat.constellationType)}${sat.svid}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                            sat.carrierFrequencyMhz?.let { freq ->
                                Text(
                                    text = String.format(Locale.US, "%.0f", freq),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.0f", sat.cn0DbHz),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun constellationShortCode(type: Int): String = when (type) {
    GnssStatus.CONSTELLATION_GPS -> "G"
    GnssStatus.CONSTELLATION_SBAS -> "S"
    GnssStatus.CONSTELLATION_GALILEO -> "E"
    GnssStatus.CONSTELLATION_GLONASS -> "R"
    GnssStatus.CONSTELLATION_BEIDOU -> "C"
    GnssStatus.CONSTELLATION_QZSS -> "J"
    GnssStatus.CONSTELLATION_IRNSS -> "I"
    else -> "?"
}

fun satelliteDisplayKey(constellationType: Int, svid: Int, carrierFreqMhz: Float? = null): String {
    val code = constellationShortCode(constellationType)
    return if (carrierFreqMhz != null && carrierFreqMhz > 0f) {
        String.format(Locale.US, "%s%d (%.1f)", code, svid, carrierFreqMhz)
    } else {
        "$code$svid"
    }
}