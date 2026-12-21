package com.example.gnssmonitor.presentation.telemetry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import com.example.gnssmonitor.domain.model.SessionAnomalySummary
import com.example.gnssmonitor.domain.model.SessionHistoryUiState
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.model.isSatelliteSeriesAtRisk
import com.example.gnssmonitor.domain.model.satelliteDisplayKey
import com.example.gnssmonitor.domain.usecase.ObserveLocationTelemetryUseCase
import com.example.gnssmonitor.domain.usecase.SessionUseCases
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

class TelemetryViewModel(
    private val observeLocationTelemetryUseCase: ObserveLocationTelemetryUseCase,
    private val sessionUseCases: SessionUseCases,
    private val exportSessionEvalJsonlUseCase: com.example.gnssmonitor.domain.usecase.ExportSessionEvalJsonlUseCase,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    val state: StateFlow<LocationTelemetryState> = observeLocationTelemetryUseCase.state

    private val _historyState = MutableStateFlow(SessionHistoryUiState())
    val historyState: StateFlow<SessionHistoryUiState> = _historyState.asStateFlow()

    private var elapsedTimerJob: Job? = null
    private var samplesJob: Job? = null
    private var activeSessionId: String? = null

    init {
        viewModelScope.launch {
            sessionUseCases.cleanupHungSessions()
        }

        viewModelScope.launch {
            sessionUseCases.observeSessions().collectLatest { sessions ->
                val stillExists = _historyState.value.selectedSessionId?.let { selected ->
                    sessions.any { it.sessionId == selected }
                } ?: false

                val currentSelected = if (stillExists) _historyState.value.selectedSessionId else null

                _historyState.update {
                    it.copy(
                        sessions = sessions,
                        selectedSessionId = currentSelected,
                        allSessionSamples = if (currentSelected == null) emptyList() else it.allSessionSamples,
                        availableSatelliteKeys = if (currentSelected == null) emptyList() else it.availableSatelliteKeys,
                        selectedSatelliteKey = if (currentSelected == null) null else it.selectedSatelliteKey,
                        satelliteSeries = if (currentSelected == null) emptyList() else it.satelliteSeries
                    )
                }
            }
        }

        viewModelScope.launch {
            observeLocationTelemetryUseCase.state.collect { telemetry ->
                val currentSession = activeSessionId ?: return@collect
                sessionUseCases.recordSample(currentSession, telemetry)
            }
        }
    }

    fun toggleSession() {
        viewModelScope.launch {
            val runningId = activeSessionId
            if (runningId == null) {
                observeLocationTelemetryUseCase.refreshStatus()
                if (!observeLocationTelemetryUseCase.hasPermission()) {
                    return@launch
                }

                val nowMs = clock()
                val newId = sessionUseCases.startNewSession(nowMs = nowMs)
                activeSessionId = newId

                _historyState.update {
                    it.copy(
                        activeSessionId = newId,
                        selectedSessionId = newId,
                        elapsedDurationText = "00:00:00",
                        canStopSession = false,
                        remainingSecondsToStop = 30
                    )
                }

                loadSessionSamples(newId)
                startElapsedTimer(nowMs)
                observeLocationTelemetryUseCase.start()
            } else {
                if (!_historyState.value.canStopSession) {
                    return@launch
                }
                stopElapsedTimer()
                observeLocationTelemetryUseCase.stop()
                sessionUseCases.stopSession(runningId)
                activeSessionId = null

                _historyState.update {
                    it.copy(
                        activeSessionId = null,
                        elapsedDurationText = "00:00:00",
                        canStopSession = false,
                        remainingSecondsToStop = 0
                    )
                }
            }
        }
    }

    fun selectSession(sessionId: String) {
        val isCurrentlyExpanded = _historyState.value.selectedSessionId == sessionId
        samplesJob?.cancel()

        if (isCurrentlyExpanded) {
            _historyState.update {
                it.copy(
                    selectedSessionId = null,
                    allSessionSamples = emptyList(),
                    availableSatelliteKeys = emptyList(),
                    selectedSatelliteKey = null,
                    satelliteSeries = emptyList(),
                    sessionAnomalySummary = SessionAnomalySummary()
                )
            }
            return
        }

        _historyState.update { it.copy(selectedSessionId = sessionId) }
        loadSessionSamples(sessionId)
    }

    private fun loadSessionSamples(sessionId: String) {
        samplesJob?.cancel()
        samplesJob = viewModelScope.launch {
            launch {
                combine(
                    sessionUseCases.observeSessionSamples(sessionId),
                    sessionUseCases.observeSessionSpoofingEvents(sessionId)
                ) { samples, events ->
                    samples to events
                }.collectLatest { (samples, events) ->
                    val highestRisk = when {
                        events.any { it.riskLevel == SpoofingRiskLevel.HIGH_RISK.name } -> SpoofingRiskLevel.HIGH_RISK
                        events.any { it.riskLevel == SpoofingRiskLevel.SUSPICIOUS.name } -> SpoofingRiskLevel.SUSPICIOUS
                        else -> SpoofingRiskLevel.NORMAL
                    }
                    val anomalyTimes = events.map { it.timestampMs }.toSet()

                    _historyState.update {
                        it.copy(
                            sessionAnomalySummary = SessionAnomalySummary(
                                highestRiskLevel = highestRisk,
                                anomalyEventCount = events.size
                            ),
                            anomalyTimestampsMs = anomalyTimes
                        )
                    }

                    if (samples.isEmpty()) {
                        _historyState.update {
                            it.copy(
                                allSessionSamples = emptyList(),
                                availableSatelliteKeys = emptyList(),
                                selectedSatelliteKey = null,
                                satelliteSeries = emptyList()
                            )
                        }
                        return@collectLatest
                    }

                    val samplesByKey = samples.groupBy { sampleSatKey(it) }

                    val riskKeys = mutableSetOf<String>()
                    for ((key, series) in samplesByKey) {
                        if (isSatelliteSeriesAtRisk(series, anomalyTimes)) {
                            riskKeys.add(key)
                        }
                    }

                    val keys = samplesByKey.keys.sortedWith(
                        compareBy<String> { key -> if (key in riskKeys) 0 else 1 }
                            .thenByDescending { key ->
                                val series = samplesByKey[key] ?: emptyList()
                                series.indices.maxOfOrNull { idx ->
                                    val pt = series[idx]
                                    val prev = series.getOrNull(idx - 1)
                                    val jump = if (prev != null) abs(pt.cn0DbHz - prev.cn0DbHz) else 0f
                                    val anomalyBonus = if (anomalyTimes.any { abs(it - pt.timestampMs) <= 15000L } || pt.timestampMs in anomalyTimes) 100f else 0f
                                    jump + anomalyBonus
                                } ?: 0f
                            }
                            .thenBy { it }
                    )

                    val chosenKey = keys.firstOrNull()
                    val filtered = chosenKey?.let { samplesByKey[it] } ?: emptyList()

                    _historyState.update {
                        it.copy(
                            allSessionSamples = samples,
                            availableSatelliteKeys = keys,
                            selectedSatelliteKey = chosenKey,
                            satelliteSeries = filtered,
                            anomalyTimestampsMs = anomalyTimes
                        )
                    }
                }
            }

            launch {
                sessionUseCases.observeSessionCellularSamples(sessionId).collectLatest { cellList ->
                    _historyState.update {
                        it.copy(sessionCellularSamples = cellList)
                    }
                }
            }
        }
    }

    fun selectSatellite(key: String) {
        _historyState.update { current ->
            val filtered = filterSamplesByKey(current.allSessionSamples, key)
            current.copy(
                selectedSatelliteKey = key,
                satelliteSeries = filtered
            )
        }
    }

    private fun filterSamplesByKey(
        samples: List<SatelliteSamplePoint>,
        key: String?
    ): List<SatelliteSamplePoint> {
        if (key == null) return emptyList()
        return samples.filter { sampleSatKey(it) == key }
    }

    private fun sampleSatKey(sample: SatelliteSamplePoint): String {
        return satelliteDisplayKey(sample.constellationType, sample.svid, sample.carrierFrequencyMhz)
    }

    fun hasLocationPermission(): Boolean = observeLocationTelemetryUseCase.hasPermission()

    fun onPermissionResult(granted: Boolean) {
        observeLocationTelemetryUseCase.refreshStatus()
        if (granted && activeSessionId != null) {
            observeLocationTelemetryUseCase.start()
        }
    }

    fun onScreenStart() {
        observeLocationTelemetryUseCase.refreshStatus()
        if (observeLocationTelemetryUseCase.hasPermission() && activeSessionId != null) {
            observeLocationTelemetryUseCase.start()
        }
    }

    fun onScreenStop() {
        if (activeSessionId == null) {
            observeLocationTelemetryUseCase.stop()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopElapsedTimer()
        observeLocationTelemetryUseCase.stop()
    }

    private fun startElapsedTimer(startedAtMs: Long) {
        elapsedTimerJob?.cancel()
        elapsedTimerJob = viewModelScope.launch {
            while (true) {
                val diffMs = (clock() - startedAtMs).coerceAtLeast(0L)
                val elapsedSec = diffMs / 1_000L
                val canStop = elapsedSec >= 30L
                val remainingSec = (30L - elapsedSec).coerceAtLeast(0L).toInt()

                _historyState.update {
                    it.copy(
                        elapsedDurationText = formatElapsedDuration(diffMs),
                        canStopSession = canStop,
                        remainingSecondsToStop = remainingSec
                    )
                }
                delay(1_000L)
            }
        }
    }

    private fun stopElapsedTimer() {
        elapsedTimerJob?.cancel()
        elapsedTimerJob = null
        _historyState.update {
            it.copy(
                elapsedDurationText = "00:00:00",
                canStopSession = false,
                remainingSecondsToStop = 0
            )
        }
    }

    private fun formatElapsedDuration(durationMs: Long): String {
        val totalSeconds = durationMs / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    private var pendingExportContent: String? = null

    fun exportSessionJsonl(
        sessionId: String,
        onLaunchFilePicker: (defaultFileName: String) -> Unit
    ) {
        viewModelScope.launch {
            _historyState.update { it.copy(exportResult = null) }
            val result = exportSessionEvalJsonlUseCase(sessionId)
            result.fold(
                onSuccess = { content ->
                    pendingExportContent = content
                    onLaunchFilePicker("gnss_eval_session_$sessionId.jsonl")
                },
                onFailure = { err ->
                    _historyState.update { it.copy(exportResult = Result.failure(err)) }
                }
            )
        }
    }

    fun writeExportToUri(
        contentResolver: android.content.ContentResolver,
        uri: android.net.Uri
    ): Result<Unit> {
        val content = pendingExportContent ?: return Result.failure(IllegalStateException("No pending export content"))
        return runCatching {
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(content.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Could not open output stream for URI")
            pendingExportContent = null
            _historyState.update { it.copy(exportResult = Result.success(Unit)) }
        }.onFailure { err ->
            _historyState.update { it.copy(exportResult = Result.failure(err)) }
        }
    }

    fun clearExportResult() {
        _historyState.update { it.copy(exportResult = null) }
    }
}