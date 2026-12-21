package com.example.gnssmonitor.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.gnssmonitor.data.local.GnssDatabase
import com.example.gnssmonitor.data.local.RoomSessionRepository
import com.example.gnssmonitor.data.location.AndroidLocationTelemetryRepository
import com.example.gnssmonitor.domain.usecase.ObserveLocationTelemetryUseCase
import com.example.gnssmonitor.domain.usecase.SessionUseCases
import com.example.gnssmonitor.presentation.telemetry.TelemetryViewModel

class AppContainer(appContext: Context) {

    private val locationTelemetryRepository by lazy {
        AndroidLocationTelemetryRepository(appContext)
    }

    private val observeLocationTelemetryUseCase by lazy {
        ObserveLocationTelemetryUseCase(locationTelemetryRepository)
    }

    private val database by lazy {
        GnssDatabase.getInstance(appContext)
    }

    private val sessionRepository by lazy {
        RoomSessionRepository(database.sessionDao())
    }

    private val sessionUseCases by lazy {
        SessionUseCases(sessionRepository)
    }

    private val exportSessionEvalJsonlUseCase by lazy {
        com.example.gnssmonitor.domain.usecase.ExportSessionEvalJsonlUseCase(sessionRepository)
    }

    val telemetryViewModelFactory: ViewModelProvider.Factory by lazy {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TelemetryViewModel(
                    observeLocationTelemetryUseCase = observeLocationTelemetryUseCase,
                    sessionUseCases = sessionUseCases,
                    exportSessionEvalJsonlUseCase = exportSessionEvalJsonlUseCase
                ) as T
            }
        }
    }
}