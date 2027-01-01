package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.GoalEntity
import com.example.data.GoalEventEntity
import com.example.data.GoalScheduleMode
import com.example.data.GoalStatus
import com.example.data.RecordFilter
import com.example.data.SleepSessionEntity
import com.example.data.TempoRepository
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.data.TrackerEventEntity
import com.example.sleep.LiveSleepState
import com.example.sleep.SleepTrackerController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface RecordItem {
    val key: String
    val timestampMillis: Long
    val filterCategory: RecordFilter
    val note: String

    data class GoalEventItem(val event: GoalEventEntity) : RecordItem {
        override val key: String = "goal_${event.id}"
        override val timestampMillis: Long = event.timestampMillis
        override val filterCategory: RecordFilter = RecordFilter.GOALS
        override val note: String = event.note
    }

    data class TrackerEventItem(val event: TrackerEventEntity) : RecordItem {
        override val key: String = "tracker_${event.id}"
        override val timestampMillis: Long = event.timestampMillis
        override val filterCategory: RecordFilter = RecordFilter.TRACKERS
        override val note: String = event.note
    }

    data class SleepSessionItem(val session: SleepSessionEntity) : RecordItem {
        override val key: String = "sleep_${session.id}"
        override val timestampMillis: Long = session.trackingStartMillis
        override val filterCategory: RecordFilter = RecordFilter.SLEEP
        override val note: String = session.notes
    }
}

data class RecordsSummary(
    val activeGoals: Int = 0,
    val completedGoals: Int = 0,
    val trackerCount: Int = 0,
    val avgEstimatedSleepMillis: Long? = null,
)

class MainViewModel(
    private val repository: TempoRepository,
    val sleepController: SleepTrackerController,
) : ViewModel() {

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    private val _recordFilter = MutableStateFlow(RecordFilter.ALL)
    val recordFilter: StateFlow<RecordFilter> = _recordFilter.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val goals: StateFlow<List<GoalEntity>> = repository.goals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trackers: StateFlow<List<TrackerEntity>> = repository.trackers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sleepSessions: StateFlow<List<SleepSessionEntity>> = repository.sleepSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val liveSleepState: StateFlow<LiveSleepState> = sleepController.state

    val combinedRecords: StateFlow<List<RecordItem>> = combine(
        repository.goalEvents,
        repository.trackerEvents,
        repository.sleepSessions,
        _recordFilter,
    ) { goalEvents, trackerEvents, sleepSessions, filter ->
        val all = buildList {
            goalEvents.forEach { add(RecordItem.GoalEventItem(it)) }
            trackerEvents.forEach { add(RecordItem.TrackerEventItem(it)) }
            sleepSessions.forEach { add(RecordItem.SleepSessionItem(it)) }
        }.sortedByDescending { it.timestampMillis }

        if (filter == RecordFilter.ALL) all else all.filter { it.filterCategory == filter }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recordsSummary: StateFlow<RecordsSummary> = combine(
        repository.goals,
        repository.trackers,
        repository.sleepSessions,
    ) { goals, trackers, sessions ->
        val activeGoals = goals.count { it.status == GoalStatus.ACTIVE.name }
        val completedGoals = goals.count { it.status == GoalStatus.COMPLETED.name }
        val sleepDurations = sessions.mapNotNull { s ->
            val onset = s.estimatedSleepOnsetMillis ?: return@mapNotNull null
            val wake = s.estimatedWakeMillis ?: s.trackingEndMillis ?: return@mapNotNull null
            (wake - onset).takeIf { it > 0L }
        }
        val avgSleep = if (sleepDurations.isNotEmpty()) sleepDurations.average().toLong() else null
        RecordsSummary(
            activeGoals = activeGoals,
            completedGoals = completedGoals,
            trackerCount = trackers.size,
            avgEstimatedSleepMillis = avgSleep,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordsSummary())

    init {
        viewModelScope.launch {
            while (isActive) {
                _nowMillis.value = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    fun setRecordFilter(filter: RecordFilter) {
        _recordFilter.value = filter
    }

    // --- Goal actions ---
    fun saveGoal(
        editing: GoalEntity?,
        name: String,
        category: String,
        notes: String,
        scheduleMode: GoalScheduleMode,
        startDateUtcMillis: Long?,
        endDateUtcMillis: Long?,
        windowStartMinute: Int?,
        windowEndMinute: Int?,
        repeatDaysMask: Int,
        feedback: String,
    ) {
        viewModelScope.launch {
            if (editing == null) {
                repository.createGoal(
                    name = name,
                    category = category,
                    notes = notes,
                    scheduleMode = scheduleMode,
                    startDateUtcMillis = startDateUtcMillis,
                    endDateUtcMillis = endDateUtcMillis,
                    windowStartMinute = windowStartMinute,
                    windowEndMinute = windowEndMinute,
                    repeatDaysMask = repeatDaysMask,
                )
            } else {
                repository.updateGoal(
                    existing = editing,
                    name = name,
                    category = category,
                    notes = notes,
                    scheduleMode = scheduleMode,
                    startDateUtcMillis = startDateUtcMillis,
                    endDateUtcMillis = endDateUtcMillis,
                    windowStartMinute = windowStartMinute,
                    windowEndMinute = windowEndMinute,
                    repeatDaysMask = repeatDaysMask,
                )
            }
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun togglePauseGoal(goal: GoalEntity) {
        viewModelScope.launch {
            repository.togglePauseGoal(goal)
        }
    }

    fun completeGoal(goal: GoalEntity, feedback: String) {
        viewModelScope.launch {
            repository.completeGoal(goal)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun deleteGoal(goal: GoalEntity, feedback: String) {
        viewModelScope.launch {
            repository.deleteGoal(goal)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    // --- Tracker actions ---
    fun saveTracker(
        editing: TrackerEntity?,
        name: String,
        category: String,
        notes: String,
        displayFormat: TrackerDisplayFormat,
        startImmediately: Boolean,
        feedback: String,
    ) {
        viewModelScope.launch {
            if (editing == null) {
                repository.createTracker(
                    name = name,
                    category = category,
                    notes = notes,
                    displayFormat = displayFormat,
                    startImmediately = startImmediately,
                )
            } else {
                repository.updateTracker(
                    existing = editing,
                    name = name,
                    category = category,
                    notes = notes,
                    displayFormat = displayFormat,
                )
            }
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun updateTrackerFormat(tracker: TrackerEntity, format: TrackerDisplayFormat) {
        viewModelScope.launch {
            repository.updateTrackerFormat(tracker, format)
        }
    }

    fun toggleTrackerRunning(tracker: TrackerEntity) {
        viewModelScope.launch {
            if (tracker.isRunning) {
                repository.pauseTracker(tracker)
            } else {
                repository.startOrResumeTracker(tracker)
            }
        }
    }

    fun resetTracker(tracker: TrackerEntity, feedback: String) {
        viewModelScope.launch {
            repository.resetTracker(tracker)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun logTrackerMilestone(tracker: TrackerEntity, note: String, feedback: String) {
        viewModelScope.launch {
            repository.logTrackerMilestone(tracker, note)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun deleteTracker(tracker: TrackerEntity, feedback: String) {
        viewModelScope.launch {
            repository.deleteTracker(tracker)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    // --- Sleep actions ---
    fun startInAppSensorOnlySleep() {
        sleepController.startTracking(
            includeMicrophone = false,
            isForegroundService = false,
        )
    }

    fun stopInAppSleep(feedback: String) {
        sleepController.stopTracking()
        _snackbarMessages.tryEmit(feedback)
    }

    fun finalizeInterruptedSleep(session: SleepSessionEntity, feedback: String) {
        viewModelScope.launch {
            sleepController.finalizeInterruptedSession(session)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun updateSleepNotes(id: Long, notes: String, feedback: String) {
        viewModelScope.launch {
            repository.updateSleepSessionNotes(id, notes)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun deleteSleepSession(id: Long, feedback: String) {
        viewModelScope.launch {
            repository.deleteSleepSession(id)
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun refreshSensorAvailability() {
        sleepController.refreshAvailability()
    }

    fun clearSleepError() {
        sleepController.clearError()
    }

    // --- Record actions ---
    fun updateRecordNote(item: RecordItem, note: String, feedback: String) {
        viewModelScope.launch {
            when (item) {
                is RecordItem.GoalEventItem -> repository.updateGoalEventNote(item.event.id, note)
                is RecordItem.TrackerEventItem -> repository.updateTrackerEventNote(item.event.id, note)
                is RecordItem.SleepSessionItem -> repository.updateSleepSessionNotes(item.session.id, note)
            }
            _snackbarMessages.tryEmit(feedback)
        }
    }

    fun deleteRecord(item: RecordItem, feedback: String) {
        viewModelScope.launch {
            when (item) {
                is RecordItem.GoalEventItem -> repository.deleteGoalEvent(item.event.id)
                is RecordItem.TrackerEventItem -> repository.deleteTrackerEvent(item.event.id)
                is RecordItem.SleepSessionItem -> repository.deleteSleepSession(item.session.id)
            }
            _snackbarMessages.tryEmit(feedback)
        }
    }

    class Factory(
        private val repository: TempoRepository,
        private val sleepController: SleepTrackerController,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, sleepController) as T
        }
    }
}
