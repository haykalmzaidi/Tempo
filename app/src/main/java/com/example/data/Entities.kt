package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val category: String = "",
    val notes: String = "",
    val scheduleMode: String = GoalScheduleMode.DEADLINE.name,
    val startDateUtcMillis: Long? = null,
    val endDateUtcMillis: Long? = null,
    val windowStartMinute: Int? = null,
    val windowEndMinute: Int? = null,
    val repeatDaysMask: Int = 0,
    val status: String = GoalStatus.ACTIVE.name,
    val pausedAtMillis: Long? = null,
    val accumulatedPausedMillis: Long = 0L,
    val completedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "goal_events")
data class GoalEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalId: Long? = null,
    val goalNameSnapshot: String,
    val eventType: String,
    val note: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "trackers")
data class TrackerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val category: String = "",
    val notes: String = "",
    val displayFormat: String = TrackerDisplayFormat.HMS.name,
    val isRunning: Boolean = false,
    val startedAtMillis: Long? = null,
    val accumulatedMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "tracker_events",
    foreignKeys = [
        ForeignKey(
            entity = TrackerEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["trackerId"])],
)
data class TrackerEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackerId: Long,
    val trackerNameSnapshot: String,
    val eventType: String,
    val elapsedMillisAtEvent: Long,
    val note: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sleep_sessions")
data class SleepSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackingStartMillis: Long,
    val trackingEndMillis: Long? = null,
    val estimatedSleepOnsetMillis: Long? = null,
    val estimatedWakeMillis: Long? = null,
    val restlessnessCount: Int = 0,
    val confidencePercent: Int = 0,
    val totalSensorWindows: Int = 0,
    val accelWindows: Int = 0,
    val gyroWindows: Int = 0,
    val lightWindows: Int = 0,
    val proximityWindows: Int = 0,
    val audioWindows: Int = 0,
    val sensorsStatusSummary: String = "",
    val inferenceEngineName: String = "",
    val inferenceExplanation: String = "",
    val isActive: Boolean = false,
    val notes: String = "",
    val trackingMode: String = "FOREGROUND_SERVICE",
)
