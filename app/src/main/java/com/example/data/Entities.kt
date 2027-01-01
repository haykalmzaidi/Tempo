package com.example.data

import androidx.room.Entity
import androidx.room.ColumnInfo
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
    @ColumnInfo(defaultValue = "''") val mediaLink: String = "",
    val mediaDurationMillis: Long? = null,
    val linkedGoalId: Long? = null,
    val targetDurationMillis: Long? = null,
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
    val isActive: Boolean = false,
    val notes: String = "",
    val mediaDurationMillis: Long? = null,
    val mediaPausedAfterMillis: Long? = null,
    val mediaLastTrack: String? = null,
    @ColumnInfo(defaultValue = "''") val mediaLink: String = "",
)
