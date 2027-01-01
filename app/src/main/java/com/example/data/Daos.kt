package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY CASE status WHEN 'ACTIVE' THEN 0 WHEN 'PAUSED' THEN 1 ELSE 2 END, updatedAtMillis DESC")
    fun observeAll(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: GoalEntity): Long

    @Update
    suspend fun update(goal: GoalEntity)

    @Delete
    suspend fun delete(goal: GoalEntity)
}

@Dao
interface GoalEventDao {
    @Query("SELECT * FROM goal_events ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<GoalEventEntity>>

    @Query("SELECT * FROM goal_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GoalEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: GoalEventEntity): Long

    @Update
    suspend fun update(event: GoalEventEntity)

    @Query("DELETE FROM goal_events WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TrackerDao {
    @Query("SELECT * FROM trackers ORDER BY isRunning DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<TrackerEntity>>

    @Query("SELECT * FROM trackers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrackerEntity?

    @Query("SELECT id FROM trackers WHERE isRunning = 1 AND mediaLink != ''")
    suspend fun getRunningLinkedTrackerIds(): List<Long>

    @Query("UPDATE trackers SET mediaDurationMillis = COALESCE(mediaDurationMillis, 0) + :durationMillis WHERE id = :trackerId AND mediaLink != ''")
    suspend fun addMediaDurationMillis(trackerId: Long, durationMillis: Long)

    @Query("UPDATE trackers SET linkedGoalId = NULL WHERE linkedGoalId = :goalId")
    suspend fun clearGoalLink(goalId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tracker: TrackerEntity): Long

    @Update
    suspend fun update(tracker: TrackerEntity)

    @Delete
    suspend fun delete(tracker: TrackerEntity)
}

@Dao
interface TrackerEventDao {
    @Query("SELECT * FROM tracker_events ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<TrackerEventEntity>>

    @Query("SELECT * FROM tracker_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrackerEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: TrackerEventEntity): Long

    @Update
    suspend fun update(event: TrackerEventEntity)

    @Query("DELETE FROM tracker_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tracker_events WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface SleepSessionDao {
    @Query("SELECT * FROM sleep_sessions ORDER BY trackingStartMillis DESC")
    fun observeAll(): Flow<List<SleepSessionEntity>>

    @Query("SELECT * FROM sleep_sessions WHERE isActive = 1 ORDER BY trackingStartMillis DESC LIMIT 1")
    suspend fun getActiveSession(): SleepSessionEntity?

    @Query("SELECT * FROM sleep_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SleepSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SleepSessionEntity): Long

    @Update
    suspend fun update(session: SleepSessionEntity)

    @Query("DELETE FROM sleep_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
