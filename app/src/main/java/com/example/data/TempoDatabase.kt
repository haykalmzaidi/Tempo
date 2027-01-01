package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GoalEntity::class,
        GoalEventEntity::class,
        TrackerEntity::class,
        TrackerEventEntity::class,
        SleepSessionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class TempoDatabase : RoomDatabase() {
    abstract fun goalDao(): GoalDao
    abstract fun goalEventDao(): GoalEventDao
    abstract fun trackerDao(): TrackerDao
    abstract fun trackerEventDao(): TrackerEventDao
    abstract fun sleepSessionDao(): SleepSessionDao

    companion object {
        @Volatile
        private var instance: TempoDatabase? = null

        fun getInstance(context: Context): TempoDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TempoDatabase::class.java,
                    "tempo_offline.db",
                ).build().also { instance = it }
            }
        }
    }
}
