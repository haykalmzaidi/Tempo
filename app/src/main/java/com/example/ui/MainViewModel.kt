package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.media.session.MediaSession
import android.os.SystemClock
import com.example.data.GoalEntity
import com.example.data.GoalEventEntity
import com.example.data.GoalScheduleMode
import com.example.data.GoalStatus
import com.example.data.RecordFilter
import com.example.data.RecordScope
import com.example.data.SleepSessionEntity
import com.example.data.TempoRepository
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.data.TrackerEventType
import com.example.data.TrackerEventEntity
import com.example.sleep.LiveSleepState
import com.example.sleep.SleepTrackerController
import com.example.media.MediaSessionReader
import com.example.media.isPlayingMedia
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val MAX_MEDIA_SAMPLE_GAP_MILLIS = 2_000L
private const val MEDIA_PERSIST_INTERVAL_MILLIS = 5_000L
private const val MIN_SLEEP_SESSION_FOR_STATS_MILLIS = 10L * 60_000L
private const val MINUTES_PER_DAY = 1_440

internal fun calculateSleepStartSummary(
    sessions: List<SleepSessionEntity>,
    nowMillis: Long,
): Pair<Int?, Int?> {
    val recentCutoff = nowMillis - 7L * 24L * 60L * 60L * 1000L
    val startMinutes = sessions.asSequence()
        .filter { session ->
            val end = session.trackingEndMillis
            end != null &&
                session.trackingStartMillis in recentCutoff..nowMillis &&
                end - session.trackingStartMillis >= MIN_SLEEP_SESSION_FOR_STATS_MILLIS
        }
        .sortedByDescending { it.trackingStartMillis }
        .map { session ->
            Calendar.getInstance().apply { timeInMillis = session.trackingStartMillis }.let {
                it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
            }
        }
        .toList()
    if (startMinutes.isEmpty()) return null to null

    val angles = startMinutes.map { it * 2.0 * PI / MINUTES_PER_DAY }
    val meanAngle = atan2(angles.sumOf(::sin), angles.sumOf(::cos))
    val meanMinutes = (meanAngle * MINUTES_PER_DAY / (2.0 * PI)).roundToInt()
        .let { Math.floorMod(it, MINUTES_PER_DAY) }
    if (startMinutes.size < 2) return meanMinutes to null

    val spread = sqrt(
        startMinutes.sumOf { minute ->
            val difference = (minute - meanMinutes + MINUTES_PER_DAY / 2.0 +
                MINUTES_PER_DAY) % MINUTES_PER_DAY - MINUTES_PER_DAY / 2.0
            difference * difference
        } / startMinutes.size,
    ).roundToInt()
    return meanMinutes to spread
}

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

    data class TrackerSessionItem(
        val startedEvent: TrackerEventEntity,
        val pausedEvent: TrackerEventEntity,
        val elapsedMillis: Long,
    ) : RecordItem {
        override val key: String = "tracker_session_${startedEvent.id}"
        override val timestampMillis: Long = pausedEvent.timestampMillis
        override val filterCategory: RecordFilter = RecordFilter.TRACKERS
        override val note: String = pausedEvent.note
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
    val averageSleepStartMinuteOfDay: Int? = null,
    val sleepStartSpreadMinutes: Int? = null,
)

internal fun buildTrackerRecordItems(events: List<TrackerEventEntity>): List<RecordItem> {
    val pendingStarts = mutableMapOf<Long, TrackerEventEntity>()
    val records = mutableListOf<RecordItem>()

    events.sortedBy(TrackerEventEntity::timestampMillis).forEach { event ->
        when (TrackerEventType.valueOf(event.eventType)) {
            TrackerEventType.CREATED -> Unit
            TrackerEventType.STARTED -> pendingStarts[event.trackerId] = event
            TrackerEventType.PAUSED -> {
                val started = pendingStarts.remove(event.trackerId)
                if (started == null) {
                    records += RecordItem.TrackerEventItem(event)
                } else {
                    records += RecordItem.TrackerSessionItem(
                        startedEvent = started,
                        pausedEvent = event,
                        elapsedMillis = (event.elapsedMillisAtEvent - started.elapsedMillisAtEvent)
                            .coerceAtLeast(0L),
                    )
                }
            }

            TrackerEventType.MILESTONE -> records += RecordItem.TrackerEventItem(event)
            TrackerEventType.RESET -> {
                pendingStarts.remove(event.trackerId)
                records += RecordItem.TrackerEventItem(event)
            }
        }
    }

    return records
}

class MainViewModel(
    private val repository: TempoRepository,
    val sleepController: SleepTrackerController,
    private val mediaSessionReader: MediaSessionReader,
) : ViewModel() {

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    private val _recordFilter = MutableStateFlow(RecordFilter.ALL)
    val recordFilter: StateFlow<RecordFilter> = _recordFilter.asStateFlow()
    private val _recordScope = MutableStateFlow(RecordScope.ALL_TIME)
    val recordScope: StateFlow<RecordScope> = _recordScope.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()
    private val pendingMediaDurationMillis = mutableMapOf<Long, Long>()
    private var previousMediaSessionToken: MediaSession.Token? = null
    private var previousMediaWasPlaying = false
    private var previousMediaSampleElapsed = SystemClock.elapsedRealtime()
    private var lastMediaPersistElapsed = previousMediaSampleElapsed

    private val _goalsLoaded = MutableStateFlow(false)
    val goalsLoaded: StateFlow<Boolean> = _goalsLoaded.asStateFlow()
    private val _trackersLoaded = MutableStateFlow(false)
    val trackersLoaded: StateFlow<Boolean> = _trackersLoaded.asStateFlow()
    private val _sleepLoaded = MutableStateFlow(false)
    val sleepLoaded: StateFlow<Boolean> = _sleepLoaded.asStateFlow()
    private val _recordsLoaded = MutableStateFlow(false)
    val recordsLoaded: StateFlow<Boolean> = _recordsLoaded.asStateFlow()

    val goals: StateFlow<List<GoalEntity>> = repository.goals
        .onEach { _goalsLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val trackers: StateFlow<List<TrackerEntity>> = repository.trackers
        .onEach { _trackersLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sleepSessions: StateFlow<List<SleepSessionEntity>> = repository.sleepSessions
        .onEach { _sleepLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val liveSleepState: StateFlow<LiveSleepState> = sleepController.state

    val combinedRecords: StateFlow<List<RecordItem>> = combine(
        repository.goalEvents,
        repository.trackerEvents,
        repository.sleepSessions,
        _recordFilter,
    ) { goalEvents, trackerEvents, sleepSessions, filter ->
        val all = buildList {
            goalEvents.forEach { add(RecordItem.GoalEventItem(it)) }
            addAll(buildTrackerRecordItems(trackerEvents))
            sleepSessions.forEach { add(RecordItem.SleepSessionItem(it)) }
        }.sortedByDescending { it.timestampMillis }

        if (filter == RecordFilter.ALL) all else all.filter { it.filterCategory == filter }
    }.combine(_recordScope) { records, scope ->
        val now = System.currentTimeMillis()
        val cutoff = when (scope) {
            RecordScope.ALL_TIME -> Long.MIN_VALUE
            RecordScope.LAST_7_DAYS -> now - 7L * 24L * 60L * 60L * 1000L
            RecordScope.LAST_30_DAYS -> now - 30L * 24L * 60L * 60L * 1000L
        }
        records.filter { it.timestampMillis >= cutoff }
    }.onEach { _recordsLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recordsSummary: StateFlow<RecordsSummary> = combine(
        repository.goals,
        repository.trackers,
        repository.sleepSessions,
    ) { goals, trackers, sessions ->
        val activeGoals = goals.count { it.status == GoalStatus.ACTIVE.name }
        val completedGoals = goals.count { it.status == GoalStatus.COMPLETED.name }
        val (averageStart, startSpread) = calculateSleepStartSummary(
            sessions,
            System.currentTimeMillis(),
        )
        RecordsSummary(
            activeGoals = activeGoals,
            completedGoals = completedGoals,
            trackerCount = trackers.size,
            averageSleepStartMinuteOfDay = averageStart,
            sleepStartSpreadMinutes = startSpread,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordsSummary())

    init {
        viewModelScope.launch {
            while (isActive) {
                _nowMillis.value = System.currentTimeMillis()
                sampleTrackerMediaPlayback()
                delay(1_000L)
            }
        }
    }

    private suspend fun sampleTrackerMediaPlayback() {
        val nowElapsed = SystemClock.elapsedRealtime()
        val runningTrackerIds = trackers.value
            .asSequence()
            .filter { it.isRunning && it.mediaLink.isNotBlank() }
            .map { it.id }
            .toList()

        if (runningTrackerIds.isEmpty()) {
            flushTrackerMediaDuration()
            previousMediaSessionToken = null
            previousMediaWasPlaying = false
            previousMediaSampleElapsed = nowElapsed
            return
        }

        val controller = if (mediaSessionReader.hasNotificationAccess()) {
            mediaSessionReader.activeControllers().firstOrNull { it.isPlayingMedia() }
        } else {
            null
        }
        val sessionToken = controller?.sessionToken
        val isPlaying = controller?.isPlayingMedia() == true
        if (previousMediaWasPlaying && sessionToken == previousMediaSessionToken) {
            val delta = nowElapsed - previousMediaSampleElapsed
            if (delta in 1..MAX_MEDIA_SAMPLE_GAP_MILLIS) {
                runningTrackerIds.forEach { trackerId ->
                    pendingMediaDurationMillis[trackerId] =
                        (pendingMediaDurationMillis[trackerId] ?: 0L) + delta
                }
            }
        }

        if (nowElapsed - lastMediaPersistElapsed >= MEDIA_PERSIST_INTERVAL_MILLIS ||
            (previousMediaWasPlaying && !isPlaying)
        ) {
            flushTrackerMediaDuration()
            lastMediaPersistElapsed = nowElapsed
        }

        previousMediaSessionToken = sessionToken
        previousMediaWasPlaying = isPlaying
        previousMediaSampleElapsed = nowElapsed
    }

    private suspend fun flushTrackerMediaDuration() {
        pendingMediaDurationMillis.forEach { (trackerId, durationMillis) ->
            repository.addMediaDurationMillis(trackerId, durationMillis)
        }
        pendingMediaDurationMillis.clear()
    }

    fun setRecordFilter(filter: RecordFilter) {
        _recordFilter.value = filter
    }

    fun setRecordScope(scope: RecordScope) {
        _recordScope.value = scope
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
            if (feedback.isNotBlank()) _snackbarMessages.tryEmit(feedback)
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
        mediaLink: String,
        linkedGoalId: Long?,
        targetDurationMillis: Long?,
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
                    mediaLink = mediaLink,
                    linkedGoalId = linkedGoalId,
                    targetDurationMillis = targetDurationMillis,
                    startImmediately = startImmediately,
                )
            } else {
                repository.updateTracker(
                    existing = editing,
                    name = name,
                    category = category,
                    notes = notes,
                    displayFormat = displayFormat,
                    mediaLink = mediaLink,
                    linkedGoalId = linkedGoalId,
                    targetDurationMillis = targetDurationMillis,
                )
            }
            if (feedback.isNotBlank()) _snackbarMessages.tryEmit(feedback)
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
                is RecordItem.TrackerSessionItem ->
                    repository.updateTrackerEventNote(item.pausedEvent.id, note)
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
                is RecordItem.TrackerSessionItem -> repository.deleteTrackerSession(
                    item.startedEvent.id,
                    item.pausedEvent.id,
                )
                is RecordItem.SleepSessionItem -> repository.deleteSleepSession(item.session.id)
            }
            _snackbarMessages.tryEmit(feedback)
        }
    }

    class Factory(
        private val repository: TempoRepository,
        private val sleepController: SleepTrackerController,
        private val mediaSessionReader: MediaSessionReader,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, sleepController, mediaSessionReader) as T
        }
    }
}
