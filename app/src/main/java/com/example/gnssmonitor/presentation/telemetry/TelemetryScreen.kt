package com.example.gnssmonitor.presentation.telemetry

import android.location.GnssStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.FixSnapshot
import com.example.gnssmonitor.domain.model.GnssSnapshot
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SessionHistoryUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val StatusActiveBlue = Color(0xFF1E88E5)
private val StatusInactiveRed = Color(0xFFD32F2F)

@Composable
fun TelemetryScreen(
    state: LocationTelemetryState,
    historyState: SessionHistoryUiState,
    onRequestPermission: () -> Unit,
    onToggleSession: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val density = LocalDensity.current
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }
    val scrollState = rememberScrollState()

    // Requirement 4: Keep Screen On while session active
    val view = LocalView.current
    val isRecording = historyState.activeSessionId != null
    DisposableEffect(isRecording) {
        view.keepScreenOn = isRecording
        onDispose {
            view.keepScreenOn = false
        }
    }

    val activeSession = historyState.activeSessionId?.let { activeId ->
        historyState.sessions.firstOrNull { it.sessionId == activeId }
    }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val startedAtText = activeSession?.let {
        timeFormatter.format(Date(it.startedAtMs))
    } ?: "—"

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = bottomBarHeightDp + 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TopStatusAndSessionHeader(
                hasFinePermission = state.hasFinePermission,
                isGpsEnabled = state.isGpsEnabled,
                isCellularActive = state.cellular.hasPermission && state.cellular.registeredCell != null,
                activeSessionId = historyState.activeSessionId,
                startedAtText = startedAtText,
                elapsedDurationText = historyState.elapsedDurationText,
                onRequestPermission = onRequestPermission
            )

            state.errorMessage?.let { err ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Anti-Spoofing & Anomaly Detector Card
            SpoofingDetectorCard(spoofingResult = state.spoofingResult)

            // Location Fix Cards
            FixCard(
                title = stringResource(R.string.title_fused_fix),
                fix = state.fusedFix
            )

            FixCard(
                title = stringResource(R.string.title_gps_fix),
                fix = state.gpsFix
            )

            // GNSS Satellites, Chart & Table
            GnssCard(gnss = state.gnss)
            Cn0BarChartCard(satellites = state.gnss.satellites)
            SatellitesTableSection(satellites = state.gnss.satellites)

            // Cellular Network Telemetry
            CellularCard(cellular = state.cellular)
        }

        BottomSessionActionBar(
            activeSessionId = historyState.activeSessionId,
            canStopSession = historyState.canStopSession,
            remainingSecondsToStop = historyState.remainingSecondsToStop,
            onToggleSession = onToggleSession,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { size -> bottomBarHeightPx = size.height }
        )
    }
}

@Composable
private fun TopStatusAndSessionHeader(
    hasFinePermission: Boolean,
    isGpsEnabled: Boolean,
    isCellularActive: Boolean,
    activeSessionId: String?,
    startedAtText: String,
    elapsedDurationText: String,
    onRequestPermission: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusIndicatorIcon(
                    icon = Icons.Rounded.LocationOn,
                    contentDescription = stringResource(R.string.perm_location_desc),
                    isActive = hasFinePermission
                )
                StatusIndicatorIcon(
                    icon = Icons.Rounded.GpsFixed,
                    contentDescription = stringResource(R.string.perm_gps_provider_desc),
                    isActive = isGpsEnabled
                )
                StatusIndicatorIcon(
                    icon = Icons.Rounded.CellTower,
                    contentDescription = stringResource(R.string.title_cellular_telemetry),
                    isActive = isCellularActive
                )
                if (activeSessionId != null) {
                    Text(
                        text = stringResource(R.string.lbl_session_id, activeSessionId),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (!hasFinePermission) {
                OutlinedButton(onClick = onRequestPermission) {
                    Text(stringResource(R.string.btn_grant_permissions))
                }
            }
        }

        if (activeSessionId != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.lbl_started_at, startedAtText),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.lbl_session_time, elapsedDurationText),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatusIndicatorIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean
) {
    val tint = if (isActive) StatusActiveBlue else StatusInactiveRed
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(
                color = tint.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun BottomSessionActionBar(
    activeSessionId: String?,
    canStopSession: Boolean,
    remainingSecondsToStop: Int,
    onToggleSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRecording = activeSessionId != null
    val buttonEnabled = if (isRecording) canStopSession else true

    val buttonText = when {
        !isRecording -> stringResource(R.string.btn_start_session)
        canStopSession -> stringResource(R.string.btn_stop_session)
        else -> stringResource(R.string.btn_stop_session_countdown, remainingSecondsToStop)
    }

    Surface(
        modifier = modifier,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Button(
                onClick = onToggleSession,
                enabled = buttonEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = if (isRecording) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(buttonText)
            }
        }
    }
}

@Composable
private fun FixCard(
    title: String,
    fix: FixSnapshot?
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (fix == null) {
                Text(stringResource(R.string.val_waiting_fix), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }

            Text(
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_lat_lon),
                    fix.latitude,
                    fix.longitude
                )
            )
            Text(
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_accuracy_altitude),
                    fix.accuracyMeters,
                    fix.altitudeMeters
                )
            )
            Text(
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_speed_bearing),
                    fix.speedMps,
                    fix.bearingDeg
                )
            )
            val mockText = if (fix.isMock) stringResource(R.string.val_yes) else stringResource(R.string.val_no)
            Text(
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_provider_mock),
                    fix.provider,
                    mockText
                )
            )
        }
    }
}

@Composable
private fun GnssCard(gnss: GnssSnapshot) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(stringResource(R.string.title_gnss_satellites), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.fmt_visible_used, gnss.visibleSatellites, gnss.usedInFixSatellites))
            Text(
                String.format(
                    Locale.US,
                    stringResource(R.string.fmt_cn0_avg_max),
                    gnss.avgCn0DbHz,
                    gnss.maxCn0DbHz
                )
            )
            if (gnss.constellationCounts.isNotEmpty()) {
                val formatted =
                    gnss.constellationCounts.entries.joinToString(", ") { (type, count) ->
                        "${constellationName(type)}: $count"
                    }
                Text(stringResource(R.string.fmt_constellations, formatted))
            }
        }
    }
}

private fun constellationName(type: Int): String = when (type) {
    GnssStatus.CONSTELLATION_GPS -> "GPS"
    GnssStatus.CONSTELLATION_SBAS -> "SBAS"
    GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
    GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
    GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
    GnssStatus.CONSTELLATION_QZSS -> "QZSS"
    GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
    else -> "Other($type)"
}