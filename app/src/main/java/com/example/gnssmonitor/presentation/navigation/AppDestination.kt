package com.example.gnssmonitor.presentation.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.gnssmonitor.R

enum class AppDestination(
    val labelResId: Int,
    val icon: ImageVector
) {
    HOME(R.string.nav_home, Icons.Rounded.Home),
    TELEMETRY(R.string.nav_telemetry, Icons.Rounded.Sensors),
    HISTORY(R.string.nav_history, Icons.Rounded.History)
}