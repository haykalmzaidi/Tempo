package com.example.sleep

import android.content.Context
import com.example.data.SleepSessionEntity
import com.example.data.TempoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LiveSleepState(
    val isTracking: Boolean = false,
    val isForegroundServiceActive: Boolean = false,
    val trackingModeLabel: String = "Idle",
    val activeSessionId: Long? = null,
    val trackingStartMillis: Long? = null,
    val windowsRecorded: Int = 0,
    val accelWindows: Int = 0,
    val gyroWindows: Int = 0,
    val lightWindows: Int = 0,
    val proximityWindows: Int = 0,
    val audioWindows: Int = 0,
    val latestInference: SleepInferenceResult? = null,
    val availability: SensorAvailabilitySnapshot = SensorAvailabilitySnapshot(),
    val latestReadings: LiveSensorReadings = LiveSensorReadings(),
    val statusError: String? = null,
)

/**
 * Coordinates live sleep tracking windows, real sensor collection, inference engine execution,
 * and Room persistence for both Foreground Service tracking (with mic) and in-app sensor-only fallback.
 */
class SleepTrackerController(
    private val context: Context,
    private val repository: TempoRepository,
    private val inferenceEngine: SleepInferenceEngine = OfflineHeuristicSleepEngine(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val collector = SensorStreamCollector(context)

    private val _state = MutableStateFlow(
        LiveSleepState(availability = collector.inspectStaticAvailability()),
    )
    val state: StateFlow<LiveSleepState> = _state.asStateFlow()

    private val recordedWindows = mutableListOf<SensorFeatureWindow>()
    private var loopJob: Job? = null
    private var currentSessionId: Long? = null
    private var sessionStartMillis: Long? = null
    private var currentTrackingMode: String = MODE_FOREGROUND_MIC

    fun refreshAvailability() {
        val snapshot = if (_state.value.isTracking) {
            collector.currentAvailability()
        } else {
            collector.inspectStaticAvailability()
        }
        _state.value = _state.value.copy(availability = snapshot)
    }

    fun startTracking(
        includeMicrophone: Boolean,
        isForegroundService: Boolean,
    ) {
        if (_state.value.isTracking) return

        val now = System.currentTimeMillis()
        recordedWindows.clear()
        sessionStartMillis = now
        currentTrackingMode = if (isForegroundService) MODE_FOREGROUND_MIC else MODE_IN_APP_SENSOR_ONLY

        collector.start(scope, includeMicrophone = includeMicrophone)

        _state.value = LiveSleepState(
            isTracking = true,
            isForegroundServiceActive = isForegroundService,
            trackingModeLabel = if (isForegroundService) "Foreground service (sensors + mic)" else "In-app sensor-only",
            trackingStartMillis = now,
            availability = collector.currentAvailability(),
            latestReadings = collector.currentReadings(),
            latestInference = inferenceEngine.infer(now, null, emptyList()),
        )

        scope.launch {
            val id = repository.insertSleepSession(
                SleepSessionEntity(
                    trackingStartMillis = now,
                    trackingEndMillis = null,
                    estimatedSleepOnsetMillis = null,
                    estimatedWakeMillis = null,
                    sensorsStatusSummary = collector.currentAvailability().summaryText(),
                    inferenceEngineName = inferenceEngine.name,
                    inferenceExplanation = "Tracking active. Collecting real sensor windows before estimating sleep onset.",
                    isActive = true,
                    trackingMode = currentTrackingMode,
                ),
            )
            currentSessionId = id
            _state.value = _state.value.copy(activeSessionId = id)
        }

        loopJob?.cancel()
        loopJob = scope.launch {
            var windowStart = now
            while (isActive) {
                delay(UI_POLL_INTERVAL_MS)
                val tickNow = System.currentTimeMillis()
                _state.value = _state.value.copy(
                    availability = collector.currentAvailability(),
                    latestReadings = collector.currentReadings(),
                )

                if (tickNow - windowStart >= WINDOW_DURATION_MS) {
                    val window = collector.flushWindow(windowStart, tickNow)
                    windowStart = tickNow
                    recordedWindows.add(window)
                    updateInferenceAndPersist(
                        trackingStart = now,
                        trackingEnd = null,
                        isActiveSession = true,
                    )
                }
            }
        }
    }

    fun stopTracking() {
        if (!_state.value.isTracking) return
        val start = sessionStartMillis ?: System.currentTimeMillis()
        val end = System.currentTimeMillis()

        loopJob?.cancel()
        loopJob = null

        val lastWindow = collector.flushWindow(
            windowStartMillis = recordedWindows.lastOrNull()?.windowEndMillis ?: start,
            windowEndMillis = end,
        )
        if (lastWindow.sampleCount > 0) {
            recordedWindows.add(lastWindow)
        }

        val finalAvailabilitySummary = collector.currentAvailability().summaryText()
        collector.stop()

        val id = currentSessionId
        val windowsSnapshot = recordedWindows.toList()
        recordedWindows.clear()
        currentSessionId = null
        sessionStartMillis = null

        val inference = inferenceEngine.infer(start, end, windowsSnapshot)
        val accelCount = windowsSnapshot.count { it.accelVariance != null }
        val gyroCount = windowsSnapshot.count { it.gyroMeanMagnitude != null }
        val lightCount = windowsSnapshot.count { it.lightLuxMean != null }
        val proxCount = windowsSnapshot.count { it.proximityNear != null }
        val audioCount = windowsSnapshot.count { it.audioRmsDb != null }

        if (id != null) {
            scope.launch {
                val existing = repository.getActiveSleepSession()
                val target = if (existing?.id == id) existing else SleepSessionEntity(
                    id = id,
                    trackingStartMillis = start,
                    trackingMode = currentTrackingMode,
                )
                repository.updateSleepSession(
                    target.copy(
                        trackingEndMillis = end,
                        estimatedSleepOnsetMillis = inference.estimatedSleepOnsetMillis,
                        estimatedWakeMillis = inference.estimatedWakeMillis,
                        restlessnessCount = inference.restlessnessCount,
                        confidencePercent = inference.confidencePercent,
                        totalSensorWindows = windowsSnapshot.size,
                        accelWindows = accelCount,
                        gyroWindows = gyroCount,
                        lightWindows = lightCount,
                        proximityWindows = proxCount,
                        audioWindows = audioCount,
                        sensorsStatusSummary = finalAvailabilitySummary,
                        inferenceEngineName = inference.engineName,
                        inferenceExplanation = inference.explanation,
                        isActive = false,
                    ),
                )
            }
        }

        _state.value = LiveSleepState(
            isTracking = false,
            isForegroundServiceActive = false,
            trackingModeLabel = "Idle",
            availability = collector.inspectStaticAvailability(),
            latestInference = inference,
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
                inferenceExplanation = session.inferenceExplanation.ifBlank {
                    "Session finalized after process interruption."
                },
            ),
        )
    }

    private suspend fun updateInferenceAndPersist(
        trackingStart: Long,
        trackingEnd: Long?,
        isActiveSession: Boolean,
    ) {
        val snapshot = recordedWindows.toList()
        val inference = inferenceEngine.infer(trackingStart, trackingEnd, snapshot)
        val accelCount = snapshot.count { it.accelVariance != null }
        val gyroCount = snapshot.count { it.gyroMeanMagnitude != null }
        val lightCount = snapshot.count { it.lightLuxMean != null }
        val proxCount = snapshot.count { it.proximityNear != null }
        val audioCount = snapshot.count { it.audioRmsDb != null }
        val statusSummary = collector.currentAvailability().summaryText()

        _state.value = _state.value.copy(
            windowsRecorded = snapshot.size,
            accelWindows = accelCount,
            gyroWindows = gyroCount,
            lightWindows = lightCount,
            proximityWindows = proxCount,
            audioWindows = audioCount,
            latestInference = inference,
        )

        val id = currentSessionId ?: return
        repository.updateSleepSession(
            SleepSessionEntity(
                id = id,
                trackingStartMillis = trackingStart,
                trackingEndMillis = trackingEnd,
                estimatedSleepOnsetMillis = inference.estimatedSleepOnsetMillis,
                estimatedWakeMillis = inference.estimatedWakeMillis,
                restlessnessCount = inference.restlessnessCount,
                confidencePercent = inference.confidencePercent,
                totalSensorWindows = snapshot.size,
                accelWindows = accelCount,
                gyroWindows = gyroCount,
                lightWindows = lightCount,
                proximityWindows = proxCount,
                audioWindows = audioCount,
                sensorsStatusSummary = statusSummary,
                inferenceEngineName = inference.engineName,
                inferenceExplanation = inference.explanation,
                isActive = isActiveSession,
                trackingMode = currentTrackingMode,
            ),
        )
    }

    companion object {
        const val WINDOW_DURATION_MS = 10_000L
        const val UI_POLL_INTERVAL_MS = 1_000L
        const val MODE_FOREGROUND_MIC = "FOREGROUND_SERVICE"
        const val MODE_IN_APP_SENSOR_ONLY = "IN_APP_SENSOR_ONLY"
    }
}
