package com.example.sleep

import android.content.Context
import com.example.R
import kotlin.math.roundToInt

/**
 * One rolling aggregation window of real on-device sensor & microphone energy features.
 * Any field is null when that sensor is missing on the device or permission is unavailable.
 */
data class SensorFeatureWindow(
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val accelVariance: Double?,
    val gyroMeanMagnitude: Double?,
    val lightLuxMean: Double?,
    val proximityNear: Boolean?,
    val audioRmsDb: Double?,
    val sampleCount: Int,
)

/**
 * Output produced by a [SleepInferenceEngine].
 * Always separates [trackingStartMillis] from [estimatedSleepOnsetMillis].
 */
data class SleepInferenceResult(
    val estimatedSleepOnsetMillis: Long?,
    val estimatedWakeMillis: Long?,
    val restlessnessCount: Int,
    val confidencePercent: Int,
    val engineName: String,
    val explanation: String,
    val asleepWindowCount: Int,
)

/**
 * Abstraction allowing a future LiteRT (.tflite) on-device sleep model to be plugged in
 * without changing the foreground service, repository, or UI layers.
 */
interface SleepInferenceEngine {
    val name: String

    fun infer(
        trackingStartMillis: Long,
        trackingEndMillis: Long?,
        windows: List<SensorFeatureWindow>,
    ): SleepInferenceResult
}

/**
 * Deterministic, 100% offline heuristic sleep onset estimator using rolling windows of:
 * - accelerometer motion variance
 * - gyroscope angular magnitude
 * - ambient light drop (or proximity near)
 * - sustained quiet in-memory microphone RMS dBFS
 *
 * Produces zero fabricated values when sensors or permissions are unavailable.
 */
class OfflineHeuristicSleepEngine(
    private val context: Context,
    private val minConsecutiveAsleepWindows: Int = 3,
    private val minLatencyWindowsBeforeOnset: Int = 1,
) : SleepInferenceEngine {

    override val name: String = ENGINE_ID

    override fun infer(
        trackingStartMillis: Long,
        trackingEndMillis: Long?,
        windows: List<SensorFeatureWindow>,
    ): SleepInferenceResult {
        if (windows.isEmpty()) {
            return SleepInferenceResult(
                estimatedSleepOnsetMillis = null,
                estimatedWakeMillis = null,
                restlessnessCount = 0,
                confidencePercent = 0,
                engineName = name,
                explanation = context.getString(R.string.sleep_inference_waiting),
                asleepWindowCount = 0,
            )
        }

        val hasAccel = windows.any { it.accelVariance != null }
        val hasGyro = windows.any { it.gyroMeanMagnitude != null }
        val hasLight = windows.any { it.lightLuxMean != null }
        val hasProx = windows.any { it.proximityNear != null }
        val hasAudio = windows.any { it.audioRmsDb != null }

        val modalityCount = listOf(hasAccel, hasGyro, hasLight, hasProx, hasAudio).count { it }
        if (modalityCount == 0) {
            return SleepInferenceResult(
                estimatedSleepOnsetMillis = null,
                estimatedWakeMillis = null,
                restlessnessCount = 0,
                confidencePercent = 0,
                engineName = name,
                explanation = context.getString(R.string.sleep_inference_no_signals),
                asleepWindowCount = 0,
            )
        }

        val windowScores = windows.map { scoreWindow(it) }
        val asleepFlags = windowScores.map { it != null && it >= 0.65 }

        // Require sustained quiet/still windows after initial latency so tracking start != sleep onset.
        var onsetIndex: Int? = null
        var consecutive = 0
        for (i in asleepFlags.indices) {
            if (asleepFlags[i]) {
                consecutive++
                val startCandidate = i - minConsecutiveAsleepWindows + 1
                if (consecutive >= minConsecutiveAsleepWindows && startCandidate >= minLatencyWindowsBeforeOnset) {
                    onsetIndex = startCandidate
                    break
                }
            } else {
                consecutive = 0
            }
        }

        val onsetIdx = onsetIndex ?: return SleepInferenceResult(
            estimatedSleepOnsetMillis = null,
            estimatedWakeMillis = null,
            restlessnessCount = 0,
            confidencePercent = (modalityCount * 6).coerceIn(0, 30),
            engineName = name,
            explanation = context.getString(
                R.string.sleep_inference_insufficient_format,
                context.resources.getQuantityString(
                    R.plurals.sleep_inference_windows_count,
                    windows.size,
                    windows.size,
                ),
                context.resources.getQuantityString(
                    R.plurals.sleep_inference_signals_count,
                    modalityCount,
                    modalityCount,
                ),
            ),
            asleepWindowCount = asleepFlags.count { it },
        )

        val estimatedOnset = windows[onsetIdx].windowStartMillis

        // Find last asleep window at or after onset to estimate wake time.
        var lastAsleepIndex = onsetIdx
        for (i in onsetIdx until asleepFlags.size) {
            if (asleepFlags[i]) lastAsleepIndex = i
        }

        val estimatedWake = if (trackingEndMillis != null) {
            // If trailing wake run is >= 2 windows, wake occurred right after last asleep window.
            if (windows.lastIndex - lastAsleepIndex >= 2) {
                windows[lastAsleepIndex].windowEndMillis
            } else {
                trackingEndMillis
            }
        } else {
            null
        }

        // Count restlessness spikes between estimated onset and last asleep window.
        var restlessness = 0
        for (i in onsetIdx..lastAsleepIndex) {
            val w = windows[i]
            val motionSpike = (w.accelVariance != null && w.accelVariance > 0.35) ||
                (w.gyroMeanMagnitude != null && w.gyroMeanMagnitude > 0.30)
            val audioSpike = w.audioRmsDb != null && w.audioRmsDb > -24.0
            if (motionSpike || audioSpike) restlessness++
        }

        val asleepCount = asleepFlags.count { it }
        val asleepRatio = asleepCount.toDouble() / windows.size.toDouble()
        val coverageFactor = (modalityCount.toDouble() / 5.0).coerceIn(0.2, 1.0)
        // More windows steadily improve confidence (saturates around 60 windows = 10 min+ of 10s windows).
        val durationFactor = (windows.size.toDouble() / 60.0).coerceIn(0.25, 1.0)
        val rawConfidence = (20.0 + 40.0 * coverageFactor + 25.0 * durationFactor + 15.0 * asleepRatio)
            .roundToInt()
            .coerceIn(10, 95)

        val signalNames = buildList {
            if (hasAccel) add(context.getString(R.string.sleep_inference_accel))
            if (hasGyro) add(context.getString(R.string.sleep_inference_gyro))
            if (hasLight) add(context.getString(R.string.sleep_inference_light))
            if (hasProx) add(context.getString(R.string.sleep_inference_proximity))
            if (hasAudio) add(context.getString(R.string.sleep_inference_audio))
        }.joinToString(", ")

        val explanation = context.getString(
            R.string.sleep_inference_estimate_format,
            context.resources.getQuantityString(
                R.plurals.sleep_inference_windows_count,
                windows.size,
                windows.size,
            ),
            signalNames,
            context.resources.getQuantityString(
                R.plurals.sleep_inference_quiet_windows_count,
                minConsecutiveAsleepWindows,
                minConsecutiveAsleepWindows,
            ),
        )

        return SleepInferenceResult(
            estimatedSleepOnsetMillis = estimatedOnset,
            estimatedWakeMillis = estimatedWake,
            restlessnessCount = restlessness,
            confidencePercent = rawConfidence,
            engineName = name,
            explanation = explanation,
            asleepWindowCount = asleepCount,
        )
    }

    /** Returns weighted stillness/dark/quiet score in 0.0..1.0, or null if window has no readings. */
    private fun scoreWindow(window: SensorFeatureWindow): Double? {
        var totalWeight = 0.0
        var weightedScore = 0.0

        window.accelVariance?.let { variance ->
            val score = when {
                variance < 0.05 -> 1.0
                variance < 0.12 -> 0.75
                variance < 0.30 -> 0.35
                else -> 0.0
            }
            weightedScore += score * 0.35
            totalWeight += 0.35
        }

        window.gyroMeanMagnitude?.let { gyro ->
            val score = when {
                gyro < 0.04 -> 1.0
                gyro < 0.12 -> 0.7
                gyro < 0.30 -> 0.3
                else -> 0.0
            }
            weightedScore += score * 0.15
            totalWeight += 0.15
        }

        window.lightLuxMean?.let { lux ->
            val score = when {
                lux < 5.0 -> 1.0
                lux < 20.0 -> 0.75
                lux < 60.0 -> 0.35
                else -> 0.0
            }
            weightedScore += score * 0.20
            totalWeight += 0.20
        }

        window.proximityNear?.let { near ->
            // Near proximity commonly indicates face-down phone on bedside table; weak positive signal.
            val score = if (near) 0.85 else 0.55
            weightedScore += score * 0.05
            totalWeight += 0.05
        }

        window.audioRmsDb?.let { db ->
            val score = when {
                db < -42.0 -> 1.0
                db < -34.0 -> 0.75
                db < -26.0 -> 0.35
                else -> 0.0
            }
            weightedScore += score * 0.25
            totalWeight += 0.25
        }

        return if (totalWeight > 0.0) weightedScore / totalWeight else null
    }

    companion object {
        const val ENGINE_ID = "offline_heuristic_v1"
    }
}
