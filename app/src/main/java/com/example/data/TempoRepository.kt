package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlin.math.max

class TempoRepository(
    private val goalDao: GoalDao,
    private val goalEventDao: GoalEventDao,
    private val trackerDao: TrackerDao,
    private val trackerEventDao: TrackerEventDao,
    private val sleepSessionDao: SleepSessionDao,
) {
    val goals: Flow<List<GoalEntity>> = goalDao.observeAll()
    val goalEvents: Flow<List<GoalEventEntity>> = goalEventDao.observeAll()
    val trackers: Flow<List<TrackerEntity>> = trackerDao.observeAll()
    val trackerEvents: Flow<List<TrackerEventEntity>> = trackerEventDao.observeAll()
    val sleepSessions: Flow<List<SleepSessionEntity>> = sleepSessionDao.observeAll()

    // --- Goals ---
    suspend fun createGoal(
        name: String,
        category: String,
        notes: String,
        scheduleMode: GoalScheduleMode,
        startDateUtcMillis: Long?,
        endDateUtcMillis: Long?,
        windowStartMinute: Int?,
        windowEndMinute: Int?,
        repeatDaysMask: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long {
        val goalId = goalDao.insert(
            GoalEntity(
                name = name.trim(),
                category = category.trim(),
                notes = notes.trim(),
                scheduleMode = scheduleMode.name,
                startDateUtcMillis = startDateUtcMillis,
                endDateUtcMillis = endDateUtcMillis,
                windowStartMinute = windowStartMinute,
                windowEndMinute = windowEndMinute,
                repeatDaysMask = repeatDaysMask,
                status = GoalStatus.ACTIVE.name,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
        )
        goalEventDao.insert(
            GoalEventEntity(
                goalId = goalId,
                goalNameSnapshot = name.trim(),
                eventType = GoalEventType.CREATED.name,
                note = notes.trim(),
                timestampMillis = nowMillis,
            ),
        )
        return goalId
    }

    suspend fun updateGoal(
        existing: GoalEntity,
        name: String,
        category: String,
        notes: String,
        scheduleMode: GoalScheduleMode,
        startDateUtcMillis: Long?,
        endDateUtcMillis: Long?,
        windowStartMinute: Int?,
        windowEndMinute: Int?,
        repeatDaysMask: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val updated = existing.copy(
            name = name.trim(),
            category = category.trim(),
            notes = notes.trim(),
            scheduleMode = scheduleMode.name,
            startDateUtcMillis = startDateUtcMillis,
            endDateUtcMillis = endDateUtcMillis,
            windowStartMinute = windowStartMinute,
            windowEndMinute = windowEndMinute,
            repeatDaysMask = repeatDaysMask,
            updatedAtMillis = nowMillis,
        )
        goalDao.update(updated)
        goalEventDao.insert(
            GoalEventEntity(
                goalId = updated.id,
                goalNameSnapshot = updated.name,
                eventType = GoalEventType.EDITED.name,
                note = notes.trim(),
                timestampMillis = nowMillis,
            ),
        )
    }

    suspend fun togglePauseGoal(goal: GoalEntity, nowMillis: Long = System.currentTimeMillis()) {
        val currentStatus = GoalStatus.valueOf(goal.status)
        when (currentStatus) {
            GoalStatus.ACTIVE -> {
                goalDao.update(
                    goal.copy(
                        status = GoalStatus.PAUSED.name,
                        pausedAtMillis = nowMillis,
                        updatedAtMillis = nowMillis,
                    ),
                )
                goalEventDao.insert(
                    GoalEventEntity(
                        goalId = goal.id,
                        goalNameSnapshot = goal.name,
                        eventType = GoalEventType.PAUSED.name,
                        timestampMillis = nowMillis,
                    ),
                )
            }
            GoalStatus.PAUSED -> {
                val extraPaused = goal.pausedAtMillis?.let { max(0L, nowMillis - it) } ?: 0L
                goalDao.update(
                    goal.copy(
                        status = GoalStatus.ACTIVE.name,
                        pausedAtMillis = null,
                        accumulatedPausedMillis = goal.accumulatedPausedMillis + extraPaused,
                        updatedAtMillis = nowMillis,
                    ),
                )
                goalEventDao.insert(
                    GoalEventEntity(
                        goalId = goal.id,
                        goalNameSnapshot = goal.name,
                        eventType = GoalEventType.RESUMED.name,
                        timestampMillis = nowMillis,
                    ),
                )
            }
            GoalStatus.COMPLETED -> {
                goalDao.update(
                    goal.copy(
                        status = GoalStatus.ACTIVE.name,
                        completedAtMillis = null,
                        pausedAtMillis = null,
                        updatedAtMillis = nowMillis,
                    ),
                )
                goalEventDao.insert(
                    GoalEventEntity(
                        goalId = goal.id,
                        goalNameSnapshot = goal.name,
                        eventType = GoalEventType.REOPENED.name,
                        timestampMillis = nowMillis,
                    ),
                )
            }
        }
    }

    suspend fun completeGoal(goal: GoalEntity, nowMillis: Long = System.currentTimeMillis()) {
        val extraPaused = if (goal.status == GoalStatus.PAUSED.name) {
            goal.pausedAtMillis?.let { max(0L, nowMillis - it) } ?: 0L
        } else 0L
        goalDao.update(
            goal.copy(
                status = GoalStatus.COMPLETED.name,
                completedAtMillis = nowMillis,
                pausedAtMillis = null,
                accumulatedPausedMillis = goal.accumulatedPausedMillis + extraPaused,
                updatedAtMillis = nowMillis,
            ),
        )
        goalEventDao.insert(
            GoalEventEntity(
                goalId = goal.id,
                goalNameSnapshot = goal.name,
                eventType = GoalEventType.COMPLETED.name,
                note = goal.notes,
                timestampMillis = nowMillis,
            ),
        )
    }

    suspend fun deleteGoal(goal: GoalEntity) {
        trackerDao.clearGoalLink(goal.id)
        goalDao.delete(goal)
    }

    suspend fun updateGoalEventNote(id: Long, note: String) {
        val existing = goalEventDao.getById(id) ?: return
        goalEventDao.update(existing.copy(note = note.trim()))
    }

    suspend fun deleteGoalEvent(id: Long) {
        goalEventDao.deleteById(id)
    }

    // --- Trackers ---
    suspend fun createTracker(
        name: String,
        category: String,
        notes: String,
        displayFormat: TrackerDisplayFormat,
        startImmediately: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        mediaLink: String = "",
        linkedGoalId: Long? = null,
        targetDurationMillis: Long? = null,
    ): Long {
        val trackerId = trackerDao.insert(
            TrackerEntity(
                name = name.trim(),
                category = category.trim(),
                notes = notes.trim(),
                displayFormat = displayFormat.name,
                isRunning = startImmediately,
                startedAtMillis = if (startImmediately) nowMillis else null,
                accumulatedMillis = 0L,
                mediaLink = mediaLink,
                linkedGoalId = linkedGoalId,
                targetDurationMillis = targetDurationMillis,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
        )
        trackerEventDao.insert(
            TrackerEventEntity(
                trackerId = trackerId,
                trackerNameSnapshot = name.trim(),
                eventType = if (startImmediately) TrackerEventType.STARTED.name else TrackerEventType.CREATED.name,
                elapsedMillisAtEvent = 0L,
                note = notes.trim(),
                timestampMillis = nowMillis,
            ),
        )
        return trackerId
    }

    suspend fun updateTracker(
        existing: TrackerEntity,
        name: String,
        category: String,
        notes: String,
        displayFormat: TrackerDisplayFormat,
        nowMillis: Long = System.currentTimeMillis(),
        mediaLink: String = existing.mediaLink,
        linkedGoalId: Long? = existing.linkedGoalId,
        targetDurationMillis: Long? = existing.targetDurationMillis,
    ) {
        trackerDao.update(
            existing.copy(
                name = name.trim(),
                category = category.trim(),
                notes = notes.trim(),
                displayFormat = displayFormat.name,
                mediaLink = mediaLink,
                linkedGoalId = linkedGoalId,
                targetDurationMillis = targetDurationMillis,
                updatedAtMillis = nowMillis,
            ),
        )
    }

    suspend fun updateTrackerFormat(
        existing: TrackerEntity,
        format: TrackerDisplayFormat,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        trackerDao.update(existing.copy(displayFormat = format.name, updatedAtMillis = nowMillis))
    }

    suspend fun startOrResumeTracker(tracker: TrackerEntity, nowMillis: Long = System.currentTimeMillis()) {
        if (tracker.isRunning) return
        trackerDao.update(
            tracker.copy(
                isRunning = true,
                startedAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
            ),
        )
        trackerEventDao.insert(
            TrackerEventEntity(
                trackerId = tracker.id,
                trackerNameSnapshot = tracker.name,
                eventType = TrackerEventType.STARTED.name,
                elapsedMillisAtEvent = tracker.accumulatedMillis,
                timestampMillis = nowMillis,
            ),
        )
    }

    suspend fun pauseTracker(tracker: TrackerEntity, nowMillis: Long = System.currentTimeMillis()) {
        if (!tracker.isRunning) return
        val delta = tracker.startedAtMillis?.let { max(0L, nowMillis - it) } ?: 0L
        val total = tracker.accumulatedMillis + delta
        trackerDao.update(
            tracker.copy(
                isRunning = false,
                startedAtMillis = null,
                accumulatedMillis = total,
                updatedAtMillis = nowMillis,
            ),
        )
        trackerEventDao.insert(
            TrackerEventEntity(
                trackerId = tracker.id,
                trackerNameSnapshot = tracker.name,
                eventType = TrackerEventType.PAUSED.name,
                elapsedMillisAtEvent = total,
                timestampMillis = nowMillis,
            ),
        )
    }

    suspend fun resetTracker(tracker: TrackerEntity, nowMillis: Long = System.currentTimeMillis()) {
        val elapsed = computeTrackerElapsed(tracker, nowMillis)
        trackerDao.update(
            tracker.copy(
                isRunning = false,
                startedAtMillis = null,
                accumulatedMillis = 0L,
                updatedAtMillis = nowMillis,
            ),
        )
        trackerEventDao.insert(
            TrackerEventEntity(
                trackerId = tracker.id,
                trackerNameSnapshot = tracker.name,
                eventType = TrackerEventType.RESET.name,
                elapsedMillisAtEvent = elapsed,
                note = "",
                timestampMillis = nowMillis,
            ),
        )
    }

    suspend fun logTrackerMilestone(
        tracker: TrackerEntity,
        note: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val elapsed = computeTrackerElapsed(tracker, nowMillis)
        trackerEventDao.insert(
            TrackerEventEntity(
                trackerId = tracker.id,
                trackerNameSnapshot = tracker.name,
                eventType = TrackerEventType.MILESTONE.name,
                elapsedMillisAtEvent = elapsed,
                note = note.trim(),
                timestampMillis = nowMillis,
            ),
        )
    }

    suspend fun deleteTracker(tracker: TrackerEntity) {
        trackerDao.delete(tracker)
    }

    suspend fun runningLinkedTrackerIds(): List<Long> = trackerDao.getRunningLinkedTrackerIds()

    suspend fun addMediaDurationMillis(trackerId: Long, durationMillis: Long) {
        if (durationMillis > 0L) trackerDao.addMediaDurationMillis(trackerId, durationMillis)
    }

    suspend fun updateTrackerEventNote(id: Long, note: String) {
        val existing = trackerEventDao.getById(id) ?: return
        trackerEventDao.update(existing.copy(note = note.trim()))
    }

    suspend fun deleteTrackerEvent(id: Long) {
        trackerEventDao.deleteById(id)
    }

    suspend fun deleteTrackerSession(startEventId: Long, pauseEventId: Long) {
        trackerEventDao.deleteByIds(listOf(startEventId, pauseEventId))
    }

    // --- Sleep Sessions ---
    suspend fun getActiveSleepSession(): SleepSessionEntity? = sleepSessionDao.getActiveSession()

    suspend fun insertSleepSession(session: SleepSessionEntity): Long = sleepSessionDao.insert(session)

    suspend fun updateSleepSession(session: SleepSessionEntity) = sleepSessionDao.update(session)

    suspend fun updateSleepSessionNotes(id: Long, notes: String) {
        val existing = sleepSessionDao.getById(id) ?: return
        sleepSessionDao.update(existing.copy(notes = notes.trim()))
    }

    suspend fun deleteSleepSession(id: Long) {
        sleepSessionDao.deleteById(id)
    }

    companion object {
        fun computeTrackerElapsed(tracker: TrackerEntity, nowMillis: Long): Long {
            val runningDelta = if (tracker.isRunning && tracker.startedAtMillis != null) {
                max(0L, nowMillis - tracker.startedAtMillis)
            } else {
                0L
            }
            return tracker.accumulatedMillis + runningDelta
        }
    }
}
