package com.example.gnssmonitor.presentation.history

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.GnssSession
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.SessionHistoryUiState
import com.example.gnssmonitor.domain.model.SatelliteRiskReason
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.model.getSatelliteRiskReason
import com.example.gnssmonitor.domain.model.satelliteDisplayKey
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val RiskSegmentRed = Color(0xFFD32F2F)

@Composable
fun SessionHistoryScreen(
    historyState: SessionHistoryUiState,
    onSelectSession: (String) -> Unit,
    onSelectSatellite: (String) -> Unit,
    onExportSession: (String) -> Unit,
    onClearExportResult: () -> Unit,
    anomalyTimestampsMs: Set<Long> = emptySet(),
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val successMsg = stringResource(R.string.msg_export_success)
    val errorMsg = stringResource(R.string.msg_export_error)

    LaunchedEffect(historyState.exportResult) {
        historyState.exportResult?.let { result ->
            val msg = if (result.isSuccess) successMsg else errorMsg
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onClearExportResult()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SessionsExpandableCard(
            historyState = historyState,
            onToggleExpandSession = onSelectSession,
            onSelectSatellite = onSelectSatellite,
            onExportSession = onExportSession,
            anomalyTimestampsMs = anomalyTimestampsMs
        )
    }
}

@Composable
private fun SessionsExpandableCard(
    historyState: SessionHistoryUiState,
    onToggleExpandSession: (String) -> Unit,
    onSelectSatellite: (String) -> Unit,
    onExportSession: (String) -> Unit,
    anomalyTimestampsMs: Set<Long>
) {
    val sessions = historyState.sessions
    val dateFormatter = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault())
    val fullTimeFormatter = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.title_sessions_count, sessions.size),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (sessions.isEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_no_sessions),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            sessions.forEachIndexed { index, session ->
                val isExpanded = session.sessionId == historyState.selectedSessionId
                val statusLabel = if (session.isActive) {
                    stringResource(R.string.lbl_status_active)
                } else {
                    stringResource(R.string.lbl_status_completed)
                }
                val dateLabel = dateFormatter.format(Date(session.startedAtMs))

                val sessionSamples = if (isExpanded) {
                    historyState.allSessionSamples
                } else {
                    emptyList()
                }
                val maxSatellitesCount = if (isExpanded) {
                    sessionSamples.maxOfOrNull { it.visibleSatellites } ?: 0
                } else {
                    0
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleExpandSession(session.sessionId) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = session.sessionId,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (session.highestRiskLevel != "NORMAL") {
                                        val riskColor = when (session.highestRiskLevel) {
                                            "HIGH_RISK" -> Color(0xFFC62828)
                                            "SUSPICIOUS" -> Color(0xFFE65100)
                                            else -> Color(0xFF2E7D32)
                                        }
                                        val riskIcon = when (session.highestRiskLevel) {
                                            "HIGH_RISK" -> Icons.Rounded.GppBad
                                            "SUSPICIOUS" -> Icons.Rounded.GppMaybe
                                            else -> Icons.Rounded.GppGood
                                        }
                                        Icon(
                                            imageVector = riskIcon,
                                            contentDescription = session.highestRiskLevel,
                                            tint = riskColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = statusLabel,
                                        color = if (session.isActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Text(
                                text = if (isExpanded) {
                                    stringResource(
                                        R.string.fmt_session_expanded_info,
                                        dateLabel,
                                        session.sampleCount,
                                        maxSatellitesCount
                                    )
                                } else {
                                    stringResource(
                                        R.string.fmt_session_date_samples,
                                        dateLabel,
                                        session.sampleCount
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Rounded.ExpandLess
                            } else {
                                Icons.Rounded.ExpandMore
                            },
                            contentDescription = stringResource(
                                if (isExpanded) R.string.cd_collapse else R.string.cd_expand
                            )
                        )
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        ExpandedSessionContent(
                            session = session,
                            samples = sessionSamples,
                            historyState = historyState,
                            fullTimeFormatter = fullTimeFormatter,
                            onSelectSatellite = onSelectSatellite,
                            onExportSession = onExportSession,
                            anomalyTimestampsMs = anomalyTimestampsMs
                        )
                    }
                }

                if (index < sessions.lastIndex) {
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun ExpandedSessionContent(
    session: GnssSession,
    samples: List<SatelliteSamplePoint>,
    historyState: SessionHistoryUiState,
    fullTimeFormatter: SimpleDateFormat,
    onSelectSatellite: (String) -> Unit,
    onExportSession: (String) -> Unit,
    anomalyTimestampsMs: Set<Long>
) {
    val startText = fullTimeFormatter.format(Date(session.startedAtMs))
    val endText = session.endedAtMs?.let { fullTimeFormatter.format(Date(it)) }
        ?: stringResource(R.string.lbl_end_ongoing)

    val latestSample = samples.lastOrNull()
    val visibleSatCount = latestSample?.visibleSatellites ?: 0
    val usedSatCount = latestSample?.usedInFixSatellites ?: 0
    val maxSatellites = samples.maxOfOrNull { it.visibleSatellites } ?: 0

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.lbl_start_time, startText),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.lbl_end_time, endText),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            HorizontalDivider()

            Text(
                text = stringResource(
                    R.string.fmt_sats_available,
                    visibleSatCount,
                    usedSatCount,
                    maxSatellites
                ),
                style = MaterialTheme.typography.bodyMedium
            )

            HorizontalDivider()

            Text(
                text = stringResource(R.string.title_position_by_provider),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            val fusedText = if (latestSample?.fusedLat != null && latestSample.fusedLon != null) {
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_fused_pos),
                    latestSample.fusedLat,
                    latestSample.fusedLon,
                    latestSample.fusedAccuracyMeters ?: 0f
                )
            } else {
                "FusedLocationProvider: " + stringResource(R.string.lbl_no_data)
            }

            val gpsText = if (latestSample?.gpsLat != null && latestSample.gpsLon != null) {
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_gps_pos),
                    latestSample.gpsLat,
                    latestSample.gpsLon,
                    latestSample.gpsAccuracyMeters ?: 0f
                )
            } else {
                "GPS_PROVIDER: " + stringResource(R.string.lbl_no_data)
            }

            Text(text = fusedText, style = MaterialTheme.typography.bodySmall)
            Text(text = gpsText, style = MaterialTheme.typography.bodySmall)

            HorizontalDivider()

            val anomalySummary = historyState.sessionAnomalySummary
            Text(
                text = stringResource(R.string.title_session_anomalies),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            val riskText = when (anomalySummary.highestRiskLevel) {
                SpoofingRiskLevel.NORMAL -> stringResource(R.string.risk_normal)
                SpoofingRiskLevel.SUSPICIOUS -> stringResource(R.string.risk_suspicious)
                SpoofingRiskLevel.HIGH_RISK -> stringResource(R.string.risk_high_risk)
            }

            Text(
                text = stringResource(R.string.fmt_highest_risk, riskText),
                style = MaterialTheme.typography.bodySmall,
                color = when (anomalySummary.highestRiskLevel) {
                    SpoofingRiskLevel.NORMAL -> MaterialTheme.colorScheme.primary
                    SpoofingRiskLevel.SUSPICIOUS -> MaterialTheme.colorScheme.tertiary
                    SpoofingRiskLevel.HIGH_RISK -> MaterialTheme.colorScheme.error
                },
                fontWeight = FontWeight.Bold
            )

            if (anomalySummary.anomalyEventCount > 0) {
                Text(
                    text = stringResource(
                        R.string.fmt_anomalies_recorded,
                        anomalySummary.anomalyEventCount
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Text(
                    text = stringResource(R.string.lbl_no_anomalies_recorded),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            HistorySatelliteDynamicsSection(
                historyState = historyState,
                onSelectSatellite = onSelectSatellite,
                anomalyTimestampsMs = anomalyTimestampsMs
            )

            HorizontalDivider()

            Text(
                text = stringResource(R.string.title_cellular_telemetry),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            val allCells = historyState.sessionCellularSamples
                .distinctBy { listOf(it.cellType, it.mcc, it.mnc, it.cellId, it.areaCode, it.pci, it.arfcn) }

            if (allCells.isEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_no_cellular_data),
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                val reg = allCells.firstOrNull { it.isRegistered } ?: allCells.firstOrNull()
                val others = allCells.filter { it != reg }

                if (reg != null) {
                    Text(
                        text = stringResource(R.string.lbl_registered_cell),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    HistoryCellDetailContent(cell = reg)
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
                        HistoryCellDetailContent(cell = cell)
                    }
                }

                Text(
                    text = stringResource(
                        R.string.fmt_history_cell_records,
                        historyState.sessionCellularSamples.size,
                        allCells.size
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            Button(
                onClick = { onExportSession(session.sessionId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(stringResource(R.string.btn_export_jsonl))
            }
        }
    }
}

@Composable
private fun HistorySatelliteDynamicsSection(
    historyState: SessionHistoryUiState,
    onSelectSatellite: (String) -> Unit,
    anomalyTimestampsMs: Set<Long>
) {
    val keys = historyState.availableSatelliteKeys
    if (keys.isEmpty()) return

    val selectedIndex = keys.indexOf(historyState.selectedSatelliteKey).coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = selectedIndex,
        pageCount = { keys.size }
    )
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(historyState.selectedSatelliteKey, keys) {
        val targetIndex = keys.indexOf(historyState.selectedSatelliteKey)
        if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    LaunchedEffect(pagerState, keys) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                val keyAtPage = keys.getOrNull(page) ?: return@collect
                if (keyAtPage != historyState.selectedSatelliteKey) {
                    onSelectSatellite(keyAtPage)
                }
            }
    }

    val currentPage = pagerState.currentPage.coerceIn(0, keys.lastIndex)
    val canGoPrev = currentPage > 0
    val canGoNext = currentPage < keys.lastIndex

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = {
                if (canGoPrev) {
                    val prevIndex = currentPage - 1
                    onSelectSatellite(keys[prevIndex])
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(prevIndex)
                    }
                }
            },
            enabled = canGoPrev,
            modifier = Modifier.size(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = null
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            val satKey = keys[page]
            val seriesForPage = if (satKey == historyState.selectedSatelliteKey) {
                historyState.satelliteSeries
            } else {
                historyState.allSessionSamples.filter {
                    satelliteDisplayKey(it.constellationType, it.svid, it.carrierFrequencyMhz) == satKey
                }
            }

            HistorySatelliteDetailCard(
                satelliteKey = satKey,
                series = seriesForPage,
                anomalyTimestampsMs = anomalyTimestampsMs,
                currentIndex = page,
                totalCount = keys.size
            )
        }

        IconButton(
            onClick = {
                if (canGoNext) {
                    val nextIndex = currentPage + 1
                    onSelectSatellite(keys[nextIndex])
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(nextIndex)
                    }
                }
            },
            enabled = canGoNext,
            modifier = Modifier.size(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null
            )
        }
    }
}

@Composable
private fun HistorySatelliteDetailCard(
    satelliteKey: String,
    series: List<SatelliteSamplePoint>,
    anomalyTimestampsMs: Set<Long>,
    currentIndex: Int,
    totalCount: Int
) {
    val latest = series.lastOrNull()
    val normalLineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    fun isRiskPoint(point: SatelliteSamplePoint, index: Int): Boolean {
        if (anomalyTimestampsMs.any { abs(it - point.timestampMs) <= 3000L }) return true
        if (point.timestampMs in anomalyTimestampsMs) return true
        val prev = series.getOrNull(index - 1) ?: return false
        val dtSec = ((point.timestampMs - prev.timestampMs).coerceAtLeast(1L)) / 1000.0
        val cn0Jump = abs(point.cn0DbHz - prev.cn0DbHz)
        return dtSec <= 5.0 && cn0Jump >= 15.0f
    }

    Card(modifier = Modifier.padding(horizontal = 2.dp).fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = satelliteKey,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${currentIndex + 1} / $totalCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = if (latest != null) {
                    String.format(
                        Locale.US,
                        stringResource(R.string.fmt_history_sat_metrics),
                        latest.cn0DbHz,
                        latest.elevationDeg,
                        latest.azimuthDeg,
                        series.size
                    )
                } else {
                    "—"
                },
                style = MaterialTheme.typography.bodySmall
            )

            val riskReason = getSatelliteRiskReason(series, anomalyTimestampsMs)
            if (riskReason != null) {
                val riskResId = when (riskReason) {
                    SatelliteRiskReason.HIGH_RISK_ANOMALY_AND_SIGNAL -> R.string.sat_risk_high_anomaly_signal
                    SatelliteRiskReason.ANOMALY_EVENT -> R.string.sat_risk_anomaly_event
                    SatelliteRiskReason.CN0_VARIATION -> R.string.sat_risk_cn0_variation
                    SatelliteRiskReason.LOW_CN0 -> R.string.sat_risk_low_cn0
                }
                Text(
                    text = stringResource(riskResId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Text(
                    text = stringResource(R.string.sat_risk_normal),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val width = size.width
                val height = size.height
                val minCn0 = 0f
                val maxCn0 = 50f

                listOf(20f, 30f, 40f).forEach { level ->
                    val y = height - ((level - minCn0) / (maxCn0 - minCn0)) * height
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (series.isEmpty()) return@Canvas

                val stepX = if (series.size > 1) width / (series.size - 1) else 0f
                val points = series.mapIndexed { idx, p ->
                    val clamped = p.cn0DbHz.coerceIn(minCn0, maxCn0)
                    val x = if (series.size == 1) width / 2f else idx * stepX
                    val y = height - ((clamped - minCn0) / (maxCn0 - minCn0)) * height
                    Offset(x, y) to isRiskPoint(p, idx)
                }

                for (i in 0 until points.lastIndex) {
                    val (startPt, startRisk) = points[i]
                    val (endPt, endRisk) = points[i + 1]
                    val segColor = if (startRisk || endRisk) RiskSegmentRed else normalLineColor
                    drawLine(
                        color = segColor,
                        start = startPt,
                        end = endPt,
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryCellDetailContent(cell: com.example.gnssmonitor.data.local.CellularSampleEntity) {
    val opMcc = cell.mcc ?: "—"
    val opMnc = cell.mnc ?: "—"
    val type = cell.cellType
    val regStatus = stringResource(
        if (cell.isRegistered) R.string.cell_status_registered else R.string.cell_status_unconnected
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = "${stringResource(R.string.fmt_cell_operator, opMcc, opMnc, type)} $regStatus",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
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