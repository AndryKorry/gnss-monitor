package com.example.gnssmonitor.presentation.telemetry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.GnssSession
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.SessionHistoryUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val RiskSegmentRed = Color(0xFFD32F2F)

@Composable
fun SessionControlCard(
    activeSessionId: String?,
    onToggleSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRecording = activeSessionId != null
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Запис сесії в базу даних",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = if (isRecording) {
                    "Активна сесія: $activeSessionId"
                } else {
                    "Сесія зупинена — натисніть Старт для запису"
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onToggleSession,
                colors = if (isRecording) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(if (isRecording) "Стоп сесії" else "Старт сесії")
            }
        }
    }
}

@Composable
fun SessionsListCard(
    sessions: List<GnssSession>,
    selectedSessionId: String?,
    onSelectSession: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault())

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Збережені сесії (${sessions.size})",
                style = MaterialTheme.typography.titleMedium
            )

            if (sessions.isEmpty()) {
                Text(
                    text = "Поки немає записаних сесій",
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            sessions.forEach { session ->
                val isSelected = session.sessionId == selectedSessionId
                val statusLabel = if (session.isActive) "ЗАПИС" else "ЗАВЕРШЕНА"
                val timeLabel = formatter.format(Date(session.startedAtMs))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = session.sessionId,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Старт: $timeLabel | Записів: ${session.sampleCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectSession(session.sessionId) },
                            label = { Text(if (isSelected) "Обрано" else "Відкрити") }
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun SatelliteDynamicsChartCard(
    historyState: SessionHistoryUiState,
    onSelectSatellite: (String) -> Unit,
    modifier: Modifier = Modifier,
    anomalyTimestampsMs: Set<Long> = emptySet()
) {
    val keys = historyState.availableSatelliteKeys
    val currentKey = historyState.selectedSatelliteKey
    val currentIndex = keys.indexOf(currentKey).coerceAtLeast(0)

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(currentIndex, keys.size) {
        if (currentIndex in keys.indices) {
            lazyListState.animateScrollToItem(currentIndex)
        }
    }

    var totalDragX by remember { mutableFloatStateOf(0f) }

    val swipeModifier = if (keys.size > 1) {
        Modifier.pointerInput(keys, currentKey) {
            detectHorizontalDragGestures(
                onDragStart = { totalDragX = 0f },
                onDragEnd = {
                    val threshold = 30.dp.toPx()
                    if (totalDragX < -threshold) {
                        val nextIndex = if (currentIndex < keys.lastIndex) currentIndex + 1 else 0
                        onSelectSatellite(keys[nextIndex])
                    } else if (totalDragX > threshold) {
                        val prevIndex = if (currentIndex > 0) currentIndex - 1 else keys.lastIndex
                        onSelectSatellite(keys[prevIndex])
                    }
                },
                onHorizontalDrag = { _, dragAmount ->
                    totalDragX += dragAmount
                }
            )
        }
    } else {
        Modifier
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.title_satellite_dynamics),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            val sessionLabel = historyState.selectedSessionId ?: stringResource(R.string.lbl_no_data)
            Text(
                text = stringResource(R.string.lbl_session_id, sessionLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (keys.isEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_no_sat_series_data),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            LazyRow(
                state = lazyListState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(keys) { index, key ->
                    FilterChip(
                        selected = key == currentKey,
                        onClick = {
                            onSelectSatellite(key)
                            coroutineScope.launch {
                                lazyListState.animateScrollToItem(index)
                            }
                        },
                        label = { Text(key) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(swipeModifier)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (keys.size > 1) {
                                val prevIndex = if (currentIndex > 0) currentIndex - 1 else keys.lastIndex
                                onSelectSatellite(keys[prevIndex])
                            }
                        },
                        enabled = keys.size > 1,
                        modifier = Modifier.padding(start = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous Satellite",
                            tint = if (keys.size > 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        currentKey?.let { key ->
                            Text(
                                text = key,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        SatelliteCn0LineChart(
                            points = historyState.satelliteSeries,
                            anomalyTimestampsMs = anomalyTimestampsMs
                        )
                    }

                    IconButton(
                        onClick = {
                            if (keys.size > 1) {
                                val nextIndex = if (currentIndex < keys.lastIndex) currentIndex + 1 else 0
                                onSelectSatellite(keys[nextIndex])
                            }
                        },
                        enabled = keys.size > 1,
                        modifier = Modifier.padding(end = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Next Satellite",
                            tint = if (keys.size > 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SatelliteCn0LineChart(
    points: List<SatelliteSamplePoint>,
    anomalyTimestampsMs: Set<Long> = emptySet()
) {
    if (points.isEmpty()) {
        Text(stringResource(R.string.lbl_no_sat_series_data), style = MaterialTheme.typography.bodyMedium)
        return
    }

    val maxScale = 50f
    val normalLineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    fun isRiskPoint(point: SatelliteSamplePoint, index: Int): Boolean {
        if (anomalyTimestampsMs.any { abs(it - point.timestampMs) <= 3000L }) return true
        if (point.timestampMs in anomalyTimestampsMs) return true
        val prev = points.getOrNull(index - 1) ?: return false
        val dtSec = ((point.timestampMs - prev.timestampMs).coerceAtLeast(1L)) / 1000.0
        val cn0Jump = abs(point.cn0DbHz - prev.cn0DbHz)
        return dtSec <= 5.0 && cn0Jump >= 15.0f
    }

    val first = points.first()
    val last = points.last()

    Text(
        text = String.format(
            Locale.US,
            stringResource(R.string.fmt_sat_dynamics_info),
            points.size,
            last.cn0DbHz,
            last.elevationDeg,
            last.azimuthDeg
        ),
        style = MaterialTheme.typography.bodySmall
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .padding(vertical = 8.dp)
    ) {
        val topPad = 8.dp.toPx()
        val bottomPad = 8.dp.toPx()
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val usableW = size.width.coerceAtLeast(1f)

        listOf(20f, 30f, 40f).forEach { level ->
            val y = topPad + usableH * (1f - (level / maxScale).coerceIn(0f, 1f))
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(usableW, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val coords = points.mapIndexed { idx, pt ->
            val x = if (points.size == 1) {
                usableW / 2f
            } else {
                (idx.toFloat() / (points.size - 1)) * usableW
            }
            val y = topPad + usableH * (1f - (pt.cn0DbHz / maxScale).coerceIn(0f, 1f))
            Offset(x, y) to isRiskPoint(pt, idx)
        }

        if (coords.size >= 2) {
            for (i in 0 until coords.lastIndex) {
                val (startPt, startRisk) = coords[i]
                val (endPt, endRisk) = coords[i + 1]
                val segColor = if (startRisk || endRisk) RiskSegmentRed else normalLineColor
                drawLine(
                    color = segColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        } else if (coords.isNotEmpty()) {
            val (pt, isRisk) = coords.first()
            drawCircle(
                color = if (isRisk) RiskSegmentRed else normalLineColor,
                radius = 4.dp.toPx(),
                center = pt
            )
        }
    }

    Text(
        text = String.format(
            Locale.US,
            stringResource(R.string.fmt_start_current_cn0),
            first.cn0DbHz,
            last.cn0DbHz
        ),
        style = MaterialTheme.typography.labelSmall
    )
}
