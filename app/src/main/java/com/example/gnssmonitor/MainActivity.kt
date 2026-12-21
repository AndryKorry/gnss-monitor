package com.example.gnssmonitor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gnssmonitor.di.AppContainer
import com.example.gnssmonitor.presentation.navigation.MainNavigationHost
import com.example.gnssmonitor.presentation.telemetry.TelemetryViewModel
import com.example.gnssmonitor.ui.LocaleHelper
import com.example.gnssmonitor.ui.theme.StartAppTheme

class MainActivity : ComponentActivity() {

    private var onPermissionResultCallback: ((Boolean) -> Unit)? = null
    private var launchPermissionRequest: () -> Unit = {}
    private var currentLanguageTag by mutableStateOf("en")

    private var writeExportToUriCallback: ((android.net.Uri) -> Unit)? = null
    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/jsonl")
    ) { uri ->
        uri?.let { writeExportToUriCallback?.invoke(it) }
    }

    private val requiredPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.READ_PHONE_STATE
    )

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        onPermissionResultCallback?.invoke(fineGranted)
    }

    override fun attachBaseContext(newBase: Context) {
        val lang = LocaleHelper.getPersistedLanguage(newBase)
        super.attachBaseContext(LocaleHelper.updateConfiguration(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        currentLanguageTag = LocaleHelper.getPersistedLanguage(this)
        LocaleHelper.updateConfiguration(this, currentLanguageTag)

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = AppContainer(applicationContext)

        launchPermissionRequest = {
            permissionLauncher.launch(requiredPermissions)
        }

        if (!hasAllRequiredPermissions()) {
            launchPermissionRequest()
        }

        setContent {
            StartAppTheme {
                val telemetryViewModel: TelemetryViewModel = viewModel(
                    factory = appContainer.telemetryViewModelFactory
                )
                val telemetryState by telemetryViewModel.state.collectAsState()
                val historyState by telemetryViewModel.historyState.collectAsState()

                onPermissionResultCallback = { granted ->
                    telemetryViewModel.onPermissionResult(granted)
                }

                MainNavigationHost(
                    telemetryState = telemetryState,
                    historyState = historyState,
                    onTelemetryActiveChanged = { isActive ->
                        if (isActive) {
                            telemetryViewModel.onScreenStart()
                        } else {
                            telemetryViewModel.onScreenStop()
                        }
                    },
                    onRequestPermission = {
                        if (!hasAllRequiredPermissions()) {
                            launchPermissionRequest()
                        } else {
                            telemetryViewModel.onScreenStart()
                        }
                    },
                    onToggleSession = telemetryViewModel::toggleSession,
                    onSelectSession = telemetryViewModel::selectSession,
                    onSelectSatellite = telemetryViewModel::selectSatellite,
                    onExportSession = { sessionId ->
                        telemetryViewModel.exportSessionJsonl(sessionId) { defaultFileName ->
                            writeExportToUriCallback = { uri ->
                                telemetryViewModel.writeExportToUri(contentResolver, uri)
                            }
                            createDocumentLauncher.launch(defaultFileName)
                        }
                    },
                    onClearExportResult = telemetryViewModel::clearExportResult,
                    currentLanguageTag = currentLanguageTag,
                    onToggleLanguage = {
                        val nextLang = if (currentLanguageTag == "uk") "en" else "uk"
                        currentLanguageTag = nextLang
                        LocaleHelper.setPersistedLanguage(this@MainActivity, nextLang)
                        recreate()
                    }
                )
            }
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) ==
                PackageManager.PERMISSION_GRANTED
    }

    private fun hasAllRequiredPermissions(): Boolean {
        return hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) &&
                hasPermission(Manifest.permission.READ_PHONE_STATE)
    }
}