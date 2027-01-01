package com.example.sleep

import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.SystemClock
import com.example.R
import com.example.data.SleepSessionEntity
import com.example.data.TempoRepository
import com.example.media.MediaPreferences
import com.example.media.MediaSessionReader
import com.example.media.canBeAutoPaused
import com.example.media.isPlayingMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LiveSleepState(
    val isTracking: Boolean = false,
    val isForegroundServiceActive: Boolean = false,
    val activeSessionId: Long? = null,
    val trackingStartMillis: Long? = null,
    val availability: SensorAvailabilitySnapshot = SensorAvailabilitySnapshot(),
    val latestReadings: LiveSensorReadings = LiveSensorReadings(),
    val statusError: String? = null,
)

/** Coordinates on-device sensor collection, media controls, and session persistence. */
class SleepTrackerController(
    private val context: Context,
    private val repository: TempoRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val collector = SensorStreamCollector(context)
    private val mediaPreferences = MediaPreferences(context)
    private val mediaSessionReader = MediaSessionReader(context)

    private val _state = MutableStateFlow(
        LiveSleepState(availability = collector.inspectStaticAvailability()),
    )
    val state: StateFlow<LiveSleepState> = _state.asStateFlow()

    private var loopJob: Job? = null
    @Volatile
    private var currentSessionId: Long? = null
    @Volatile
    private var sessionInsert: Deferred<Long>? = null
    @Volatile
    private var isFinalizingSession = false
    @Volatile
    private var sessionStartMillis: Long? = null
    private var mediaMonitoringEnabled = false
    private var mediaMonitoringObserved = false
    private var mediaDurationMillis = 0L
    private var mediaLastPlayingTokens = emptySet<MediaSession.Token>()
    private var mediaLastSampleElapsedRealtime = 0L
    private var mediaAutoPausedTokens = mutableSetOf<MediaSession.Token>()
    private var mediaPausedAfterMillis: Long? = null
    private var quietSinceElapsedRealtime: Long? = null

    fun refreshAvailability() {
        val snapshot = if (_state.value.isTracking) {
            collector.currentAvailability()
        } else {
            collector.inspectStaticAvailability()
        }
        _state.value = _state.value.copy(availability = snapshot)
    }

    fun startTracking(isForegroundService: Boolean) {
        if (_state.value.isTracking || isFinalizingSession) return

        val now = System.currentTimeMillis()
        currentSessionId = null
        sessionStartMillis = now
        mediaMonitoringEnabled =
            mediaPreferences.autoPauseEnabled && mediaSessionReader.hasNotificationAccess()
        mediaMonitoringObserved = mediaMonitoringEnabled
        mediaDurationMillis = 0L
        mediaLastPlayingTokens = emptySet()
        mediaLastSampleElapsedRealtime = SystemClock.elapsedRealtime()
        mediaAutoPausedTokens.clear()
        mediaPausedAfterMillis = null
        quietSinceElapsedRealtime = null

        collector.start()

        _state.value = LiveSleepState(
            isTracking = true,
            isForegroundServiceActive = isForegroundService,
            trackingStartMillis = now,
            availability = collector.currentAvailability(),
            latestReadings = collector.currentReadings(),
        )

        val insert = scope.async {
            repository.insertSleepSession(
                SleepSessionEntity(
                    trackingStartMillis = now,
                    isActive = true,
                    mediaDurationMillis = if (mediaMonitoringObserved) 0L else null,
                    mediaLink = mediaPreferences.sleepMediaLink,
                ),
            )
        }
        sessionInsert = insert
        scope.launch {
            val id = insert.await()
            if (sessionInsert === insert) {
                currentSessionId = id
                sessionInsert = null
                val currentState = _state.value
                if (currentState.isTracking && currentState.trackingStartMillis == now) {
                    _state.value = currentState.copy(activeSessionId = id)
                }
            }
        }

        loopJob?.cancel()
        loopJob = scope.launch {
            var lastWindowStart = now
            while (isActive) {
                delay(UI_POLL_INTERVAL_MS)
                val tickNow = System.currentTimeMillis()
                val activeMediaControllers = readMediaControllers()
                val tickElapsedRealtime = SystemClock.elapsedRealtime()
                updateMediaDuration(activeMediaControllers, tickElapsedRealtime)
                _state.value = _state.value.copy(
                    availability = collector.currentAvailability(),
                    latestReadings = collector.currentReadings(),
                )

                if (tickNow - lastWindowStart >= WINDOW_DURATION_MS) {
                    lastWindowStart = tickNow
                    val window = collector.flushWindow()
                    updateQuietState(window, tickElapsedRealtime)
                    maybeAutoPauseMedia(activeMediaControllers, tickElapsedRealtime)
                    persistActiveSession()
                }
            }
        }
    }

    fun stopTracking() {
        if (!_state.value.isTracking) return
        val start = sessionStartMillis ?: System.currentTimeMillis()
        val end = System.currentTimeMillis()
        if (mediaMonitoringEnabled) {
            val finalControllers = readMediaControllers()
            updateMediaDuration(finalControllers, SystemClock.elapsedRealtime())
        }

        loopJob?.cancel()
        loopJob = null

        collector.flushWindow()

        collector.stop()

        val id = currentSessionId
        val pendingInsert = sessionInsert
        currentSessionId = null
        sessionInsert = null
        sessionStartMillis = null

        if (id != null || pendingInsert != null) {
            isFinalizingSession = true
            scope.launch {
                try {
                    val sessionId = id ?: pendingInsert?.await() ?: return@launch
                    val target = repository.getActiveSleepSession()
                        ?.takeIf { it.id == sessionId }
                        ?: return@launch
                    repository.updateSleepSession(
                        target.copy(
                            trackingEndMillis = end,
                            isActive = false,
                            mediaDurationMillis = if (mediaMonitoringObserved) {
                                mediaDurationMillis
                            } else {
                                target.mediaDurationMillis
                            },
                            mediaPausedAfterMillis = mediaPausedAfterMillis
                                ?: target.mediaPausedAfterMillis,
                            mediaLastTrack = target.mediaLastTrack,
                            mediaLink = mediaPreferences.sleepMediaLink,
                        ),
                    )
                } finally {
                    isFinalizingSession = false
                }
            }
        }

        _state.value = LiveSleepState(
            isTracking = false,
            isForegroundServiceActive = false,
            availability = collector.inspectStaticAvailability(),
        )
    }

    fun reportError(message: String) {
        _state.value = _state.value.copy(statusError = message)
    }

    fun clearError() {
        _state.value = _state.value.copy(statusError = null)
    }

    suspend fun finalizeInterruptedSession(session: SleepSessionEntity) {
        repository.updateSleepSession(
            session.copy(
                trackingEndMillis = System.currentTimeMillis(),
                isActive = false,
            ),
        )
    }

    private suspend fun persistActiveSession() {
        val id = currentSessionId ?: return
        val activeSession = repository.getActiveSleepSession()
            ?.takeIf { it.id == id }
            ?: return
        repository.updateSleepSession(
            activeSession.copy(
                mediaDurationMillis = if (mediaMonitoringObserved) mediaDurationMillis else null,
                mediaPausedAfterMillis = mediaPausedAfterMillis,
                mediaLink = mediaPreferences.sleepMediaLink,
            ),
        )
    }

    private fun readMediaControllers(): List<MediaController> {
        if (mediaMonitoringEnabled && !mediaPreferences.autoPauseEnabled) {
            mediaMonitoringEnabled = false
            mediaAutoPausedTokens.clear()
            quietSinceElapsedRealtime = null
        } else if (!mediaMonitoringEnabled &&
            mediaPreferences.autoPauseEnabled &&
            mediaSessionReader.hasNotificationAccess()
        ) {
            mediaMonitoringEnabled = true
            mediaMonitoringObserved = true
        }

        if (!mediaMonitoringEnabled) return emptyList()
        if (!mediaSessionReader.hasNotificationAccess()) {
            mediaMonitoringEnabled = false
            reportError(context.getString(R.string.media_access_revoked))
            return emptyList()
        }
        return mediaSessionReader.activeControllers()
    }

    private fun updateMediaDuration(controllers: List<MediaController>, nowElapsed: Long) {
        val playingTokens = controllers
            .filter { it.isPlayingMedia() }
            .mapTo(mutableSetOf()) { it.sessionToken }
        if (playingTokens.isNotEmpty() && playingTokens == mediaLastPlayingTokens) {
            val delta = nowElapsed - mediaLastSampleElapsedRealtime
            if (delta in 1..MAX_MEDIA_SAMPLE_GAP_MILLIS) {
                mediaDurationMillis += delta
            }
        }
        mediaLastPlayingTokens = playingTokens
        mediaLastSampleElapsedRealtime = nowElapsed
    }

    private fun updateQuietState(window: SensorFeatureWindow, nowElapsed: Long) {
        val stillAndDark = window.accelVariance?.let { it < STILL_ACCEL_VARIANCE_THRESHOLD } == true &&
            window.gyroMeanMagnitude?.let { it < STILL_GYRO_MAGNITUDE_THRESHOLD } == true &&
            window.lightLuxMean?.let { it < DARK_LUX_THRESHOLD } == true
        if (stillAndDark) {
            if (quietSinceElapsedRealtime == null) {
                quietSinceElapsedRealtime = (nowElapsed - WINDOW_DURATION_MS).coerceAtLeast(0L)
            }
        } else {
            quietSinceElapsedRealtime = null
            mediaAutoPausedTokens.clear()
        }
    }

    private fun maybeAutoPauseMedia(controllers: List<MediaController>, nowElapsed: Long) {
        if (!mediaMonitoringEnabled) return
        val quietSince = quietSinceElapsedRealtime ?: return
        val requiredQuietMillis = mediaPreferences.quietDelayMinutes * 60_000L
        if (nowElapsed - quietSince < requiredQuietMillis) return

        controllers.filter { it.canBeAutoPaused() }.forEach { controller ->
            val isRemote = controller.playbackInfo.playbackType ==
                MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
            if ((isRemote && !mediaPreferences.pauseRemotePlayback) ||
                controller.sessionToken in mediaAutoPausedTokens
            ) {
                return@forEach
            }

            try {
                controller.transportControls.pause()
                mediaAutoPausedTokens += controller.sessionToken
                if (mediaPausedAfterMillis == null) {
                    mediaPausedAfterMillis = mediaDurationMillis
                }
            } catch (exception: SecurityException) {
                reportError(context.getString(R.string.media_pause_failed))
            }
        }
    }

    companion object {
        const val WINDOW_DURATION_MS = 10_000L
        const val UI_POLL_INTERVAL_MS = 1_000L
        private const val STILL_ACCEL_VARIANCE_THRESHOLD = 0.05
        private const val STILL_GYRO_MAGNITUDE_THRESHOLD = 0.04
        private const val DARK_LUX_THRESHOLD = 5.0
        private const val MAX_MEDIA_SAMPLE_GAP_MILLIS = 2_000L
    }
}
