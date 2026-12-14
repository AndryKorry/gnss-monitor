package com.example.gnssmonitor.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionEntity::class,
        SatelliteSampleEntity::class,
        CellularSampleEntity::class,
        SpoofingEventEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class GnssDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        @Volatile
        private var instance: GnssDatabase? = null

        fun getInstance(context: Context): GnssDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GnssDatabase::class.java,
                    "gnss_monitor.db"
                ).fallbackToDestructiveMigration(true)
                .build().also { instance = it }
            }
        }
    }
}