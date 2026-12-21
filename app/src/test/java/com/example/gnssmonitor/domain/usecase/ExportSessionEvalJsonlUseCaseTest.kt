package com.example.gnssmonitor.domain.usecase

import com.example.gnssmonitor.FakeSessionRepository
import com.example.gnssmonitor.domain.model.SatelliteSamplePoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSessionEvalJsonlUseCaseTest {

    @Test
    fun testExportSuccessReturnsJsonl() = runTest {
        val repo = FakeSessionRepository()
        repo.samplesBySession["s1"] = MutableStateFlow(
            listOf(
                SatelliteSamplePoint(
                    sessionId = "s1",
                    timestampMs = 1_000L,
                    constellationType = 1,
                    svid = 10,
                    cn0DbHz = 38f,
                    elevationDeg = 50f,
                    azimuthDeg = 120f,
                    usedInFix = true
                )
            )
        )

        val useCase = ExportSessionEvalJsonlUseCase(repo)
        val result = useCase("s1")

        assertTrue(result.isSuccess)
        val content = result.getOrThrow()
        assertTrue(content.contains("\"schema_version\":\"1.0\""))
        assertTrue(content.contains("\"constellations\":[\"GPS\"]"))
    }

    @Test
    fun testExportEmptySessionReturnsEmptyString() = runTest {
        val repo = FakeSessionRepository()
        val useCase = ExportSessionEvalJsonlUseCase(repo)
        val result = useCase("empty")

        assertTrue(result.isSuccess)
        assertEquals("", result.getOrThrow())
    }

    @Test
    fun testExportPropagatesRepositoryFailure() = runTest {
        val repo = FakeSessionRepository()
        repo.throwOnObserveSamples = IllegalStateException("DB read error")

        val useCase = ExportSessionEvalJsonlUseCase(repo)
        val result = useCase("s1")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }
}
