package com.example.gnssmonitor.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "gnss_sessions")
data class SessionEntity(
    @PrimaryKey val sessionId: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val isActive: Boolean
)

@Entity(
    tableName = "satellite_samples",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["sessionId", "timestampMs"])
    ]
)
data class SatelliteSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val timestampMs: Long,
    val constellationType: Int,
    val svid: Int,
    val cn0DbHz: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val usedInFix: Boolean,
    val visibleSatellites: Int = 0,
    val usedInFixSatellites: Int = 0,
    val fusedLat: Double? = null,
    val fusedLon: Double? = null,
    val fusedAccuracyMeters: Float? = null,
    val gpsLat: Double? = null,
    val gpsLon: Double? = null,
    val gpsAccuracyMeters: Float? = null,
    val carrierFrequencyMhz: Float? = null
)

@Entity(
    tableName = "cellular_samples",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["sessionId", "timestampMs"])
    ]
)
data class CellularSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val timestampMs: Long,
    val cellType: String,
    val isRegistered: Boolean,
    val mcc: String?,
    val mnc: String?,
    val cellId: String?,
    val areaCode: String?,
    val pci: String?,
    val arfcn: String?,
    val dbm: Int?,
    val rsrp: Int?,
    val rsrq: Int?,
    val rssnr: Int?,
    val timingAdvance: Int?
)

@Entity(
    tableName = "spoofing_events",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["sessionId", "timestampMs"])
    ]
)
data class SpoofingEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val timestampMs: Long,
    val riskLevel: String,
    val triggeredTypes: String,
    val detailSummary: String? = null
)