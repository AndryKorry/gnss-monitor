package com.example.gnssmonitor.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.gnssmonitor.domain.model.GnssSession
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity)

    @Query("UPDATE gnss_sessions SET endedAtMs = :endedAtMs, isActive = 0 WHERE sessionId = :sessionId")
    suspend fun markSessionStopped(sessionId: String, endedAtMs: Long)

    @Query(
        """
        UPDATE gnss_sessions 
        SET isActive = 0, 
            endedAtMs = COALESCE(endedAtMs, (SELECT MAX(timestampMs) FROM satellite_samples WHERE sessionId = gnss_sessions.sessionId), startedAtMs) 
        WHERE isActive = 1
        """
    )
    suspend fun closeHungSessions()

    @Insert
    suspend fun insertSatelliteSamples(samples: List<SatelliteSampleEntity>)

    @Insert
    suspend fun insertCellularSamples(samples: List<CellularSampleEntity>)

    @Insert
    suspend fun insertSpoofingEvent(event: SpoofingEventEntity)

    @Query(
        """
        SELECT 
            s.sessionId AS sessionId,
            s.startedAtMs AS startedAtMs,
            s.endedAtMs AS endedAtMs,
            s.isActive AS isActive,
            COUNT(DISTINCT m.timestampMs) AS sampleCount,
            COALESCE((SELECT e.riskLevel FROM spoofing_events e WHERE e.sessionId = s.sessionId ORDER BY 
                CASE e.riskLevel 
                    WHEN 'HIGH_RISK' THEN 3 
                    WHEN 'SUSPICIOUS' THEN 2 
                    ELSE 1 
                END DESC LIMIT 1), 'NORMAL') AS highestRiskLevel,
            (SELECT COUNT(*) FROM spoofing_events e WHERE e.sessionId = s.sessionId) AS anomalyEventCount
        FROM gnss_sessions s
        LEFT JOIN satellite_samples m ON m.sessionId = s.sessionId
        GROUP BY s.sessionId
        ORDER BY s.startedAtMs DESC
        """
    )
    fun observeSessionsWithCount(): Flow<List<GnssSession>>

    @Query(
        """
        SELECT * FROM satellite_samples
        WHERE sessionId = :sessionId
        ORDER BY timestampMs ASC, id ASC
        """
    )
    fun observeSamplesForSession(sessionId: String): Flow<List<SatelliteSampleEntity>>

    @Query(
        """
        SELECT * FROM cellular_samples
        WHERE sessionId = :sessionId
        ORDER BY timestampMs ASC, id ASC
        """
    )
    fun observeCellularSamplesForSession(sessionId: String): Flow<List<CellularSampleEntity>>

    @Query(
        """
        SELECT * FROM spoofing_events
        WHERE sessionId = :sessionId
        ORDER BY timestampMs ASC, id ASC
        """
    )
    fun observeSpoofingEventsForSession(sessionId: String): Flow<List<SpoofingEventEntity>>
}