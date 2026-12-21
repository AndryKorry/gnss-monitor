package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.FakeSessionRepository
import com.example.gnssmonitor.domain.model.LocationTelemetryState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionUseCasesTest {

    @Test
    fun testStartStopCleanupAndRecordDelegateToRepository() = runTest {
        val repo = FakeSessionRepository()
        val useCases = SessionUseCases(repo)

        val startedAt = 1_700_000_000_000L
        val sessionId = useCases.startNewSession(nowMs = startedAt)
        assertTrue(
            "Unexpected sessionId format: $sessionId",
            Regex("^SES-\\d{8}-\\d{6}-[0-9a-f]{6}$").matches(sessionId)
        )
        assertEquals(listOf(sessionId to startedAt), repo.startedSessions)

        val telemetry = LocationTelemetryState(hasFinePermission = true, isGpsEnabled = true)
        useCases.recordSample(sessionId, telemetry)
        assertEquals(listOf(sessionId to telemetry), repo.recordedSamples)

        val endedAt = startedAt + 35_000L
        useCases.stopSession(sessionId, nowMs = endedAt)
        assertEquals(listOf(sessionId to endedAt), repo.stoppedSessions)

        useCases.cleanupHungSessions()
        assertEquals(1, repo.cleanupCalls)

        val sessions = useCases.observeSessions().first()
        assertEquals(1, sessions.size)
        assertEquals(sessionId, sessions.single().sessionId)
        assertEquals(false, sessions.single().isActive)
    }

    @Test
    fun testObserveDelegatesReturnRepositoryFlows() = runTest {
        val repo = FakeSessionRepository()
        val useCases = SessionUseCases(repo)

        assertTrue(useCases.observeSessionSamples("s1").first().isEmpty())
        assertTrue(useCases.observeSessionCellularSamples("s1").first().isEmpty())
        assertTrue(useCases.observeSessionSpoofingEvents("s1").first().isEmpty())
    }
}
