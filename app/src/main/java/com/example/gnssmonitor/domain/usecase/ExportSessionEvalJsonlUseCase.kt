package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.domain.model.toJsonL
import com.example.gnssmonitor.domain.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class ExportSessionEvalJsonlUseCase(
    private val sessionRepository: SessionRepository,
    private val buildSnapshotsUseCase: BuildTelemetryEvalSnapshotsUseCase = BuildTelemetryEvalSnapshotsUseCase()
) {
    suspend operator fun invoke(sessionId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val samples = sessionRepository.observeSessionSamples(sessionId).first()
            val cellular = sessionRepository.observeSessionCellularSamples(sessionId).first()
            val spoofing = sessionRepository.observeSessionSpoofingEvents(sessionId).first()

            val snapshots = buildSnapshotsUseCase(
                sessionId = sessionId,
                satelliteSamples = samples,
                cellularSamples = cellular,
                spoofingEvents = spoofing
            )
            snapshots.toJsonL()
        }
    }
}
