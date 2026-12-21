package com.example.gnssmonitor.presentation.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SessionHistoryUiState
import com.example.gnssmonitor.presentation.history.SessionHistoryScreen
import com.example.gnssmonitor.presentation.home.HomeScreen
import com.example.gnssmonitor.presentation.telemetry.TelemetryScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainNavigationHost(
    telemetryState: LocationTelemetryState,
    historyState: SessionHistoryUiState,
    onTelemetryActiveChanged: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onToggleSession: () -> Unit,
    onSelectSession: (String) -> Unit,
    onSelectSatellite: (String) -> Unit,
    onExportSession: (String) -> Unit,
    onClearExportResult: () -> Unit,
    onToggleLanguage: () -> Unit,
    currentLanguageTag: String,
    onOtherDestinationContent: @Composable (AppDestination, PaddingValues) -> Unit = { _, _ -> },
    startDestination: AppDestination = AppDestination.TELEMETRY
) {
    var currentDestination by rememberSaveable { mutableStateOf(startDestination) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val isTelemetryActive = currentDestination == AppDestination.TELEMETRY

    LaunchedEffect(isTelemetryActive) {
        onTelemetryActiveChanged(isTelemetryActive)
    }

    DisposableEffect(lifecycleOwner, isTelemetryActive) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (isTelemetryActive) onTelemetryActiveChanged(true)
                }
                Lifecycle.Event.ON_STOP -> {
                    onTelemetryActiveChanged(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            AppDestination.entries.forEach { destination ->
                item(
                    icon = {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = stringResource(destination.labelResId)
                        )
                    },
                    label = { Text(stringResource(destination.labelResId)) },
                    selected = destination == currentDestination,
                    onClick = { currentDestination = destination }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(destinationTitleResId(currentDestination)),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(onClick = onToggleLanguage) {
                            Text(
                                text = currentLanguageTag.uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            when (currentDestination) {
                AppDestination.TELEMETRY -> TelemetryScreen(
                    state = telemetryState,
                    historyState = historyState,
                    onRequestPermission = onRequestPermission,
                    onToggleSession = onToggleSession,
                    contentPadding = innerPadding
                )

                AppDestination.HISTORY -> SessionHistoryScreen(
                    historyState = historyState,
                    onSelectSession = onSelectSession,
                    onSelectSatellite = onSelectSatellite,
                    onExportSession = onExportSession,
                    onClearExportResult = onClearExportResult,
                    contentPadding = innerPadding
                )

                AppDestination.HOME -> HomeScreen(
                    contentPadding = innerPadding
                )
            }
        }
    }
}

private fun destinationTitleResId(destination: AppDestination): Int = when (destination) {
    AppDestination.HOME -> R.string.nav_home
    AppDestination.TELEMETRY -> R.string.nav_telemetry
    AppDestination.HISTORY -> R.string.nav_history
}