package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GoalEntity::class,
        GoalEventEntity::class,
        TrackerEntity::class,
        TrackerEventEntity::class,
        SleepSessionEntity::class,
    ],
    version = 4,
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE trackers ADD COLUMN mediaLink TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "ALTER TABLE trackers ADD COLUMN mediaDurationMillis INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE sleep_sessions ADD COLUMN mediaDurationMillis INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE sleep_sessions ADD COLUMN mediaPausedAfterMillis INTEGER",
                )
                db.execSQL(
                    "ALTER TABLE sleep_sessions ADD COLUMN mediaLastTrack TEXT",
                )
                db.execSQL(
                    "ALTER TABLE sleep_sessions ADD COLUMN mediaLink TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trackers ADD COLUMN linkedGoalId INTEGER")
                db.execSQL("ALTER TABLE trackers ADD COLUMN targetDurationMillis INTEGER")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE sleep_sessions_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        trackingStartMillis INTEGER NOT NULL,
                        trackingEndMillis INTEGER,
                        isActive INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        mediaDurationMillis INTEGER,
                        mediaPausedAfterMillis INTEGER,
                        mediaLastTrack TEXT,
                        mediaLink TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO sleep_sessions_new (
                        id, trackingStartMillis, trackingEndMillis, isActive, notes,
                        mediaDurationMillis, mediaPausedAfterMillis, mediaLastTrack, mediaLink
                    )
                    SELECT
                        id, trackingStartMillis, trackingEndMillis, isActive, notes,
                        mediaDurationMillis, mediaPausedAfterMillis, mediaLastTrack, mediaLink
                    FROM sleep_sessions
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE sleep_sessions")
                db.execSQL("ALTER TABLE sleep_sessions_new RENAME TO sleep_sessions")
            }
        }
    }
}
