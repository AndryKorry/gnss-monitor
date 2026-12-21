package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.domain.model.toJsonL
import com.example.gnssmonitor.domain.repository.SessionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class ExportSessionEvalJsonlUseCase(
    private val sessionRepository: SessionRepository,
    private val buildSnapshotsUseCase: BuildTelemetryEvalSnapshotsUseCase = BuildTelemetryEvalSnapshotsUseCase(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend operator fun invoke(sessionId: String): Result<String> = withContext(ioDispatcher) {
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
