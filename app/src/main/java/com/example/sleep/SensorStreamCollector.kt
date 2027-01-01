package com.example.sleep

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

enum class StreamAvailability {
    AVAILABLE,
    ACTIVE,
    MISSING_HARDWARE,
    PERMISSION_DENIED,
    UNAVAILABLE,
}

data class SensorAvailabilitySnapshot(
    val accelerometer: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val gyroscope: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val light: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val proximity: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val microphone: StreamAvailability = StreamAvailability.PERMISSION_DENIED,
    val detailNote: String = "",
) {
    fun summaryText(context: Context): String = context.getString(
        R.string.sleep_sensor_summary_format,
        context.getString(R.string.sleep_sensor_abbr_accel),
        context.getString(accelerometer.labelResource),
        context.getString(R.string.sleep_sensor_abbr_gyro),
        context.getString(gyroscope.labelResource),
        context.getString(R.string.sleep_sensor_abbr_light),
        context.getString(light.labelResource),
        context.getString(R.string.sleep_sensor_abbr_proximity),
        context.getString(proximity.labelResource),
        context.getString(R.string.sleep_sensor_abbr_mic),
        context.getString(microphone.labelResource),
    )

    private val StreamAvailability.labelResource: Int
        get() = when (this) {
            StreamAvailability.ACTIVE -> R.string.sleep_status_active
            StreamAvailability.AVAILABLE -> R.string.sleep_status_available
            StreamAvailability.MISSING_HARDWARE -> R.string.sleep_status_missing
            StreamAvailability.PERMISSION_DENIED -> R.string.sleep_status_denied
            StreamAvailability.UNAVAILABLE -> R.string.sleep_status_unavailable
        }
}

data class LiveSensorReadings(
    val latestAccelMagnitude: Double? = null,
    val latestGyroMagnitude: Double? = null,
    val latestLightLux: Double? = null,
    val latestProximityNear: Boolean? = null,
    val latestAudioRmsDb: Double? = null,
)

/**
 * Collects real on-device SensorManager streams and strictly in-memory AudioRecord RMS energy.
 * Never persists raw audio files to disk and never generates synthetic readings.
 */
class SensorStreamCollector(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private val lock = Any()
    private val accelMagnitudes = mutableListOf<Double>()
    private val gyroMagnitudes = mutableListOf<Double>()
    private val lightReadings = mutableListOf<Double>()
    private val proximityReadings = mutableListOf<Boolean>()
    private val audioDbReadings = mutableListOf<Double>()

    private var latestReadings = LiveSensorReadings()
    private var availability = inspectStaticAvailability()

    private var audioJob: Job? = null
    private var isCollecting = false

    fun inspectStaticAvailability(): SensorAvailabilitySnapshot {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val hasMicHardware = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

        return SensorAvailabilitySnapshot(
            accelerometer = if (accelSensor != null) StreamAvailability.AVAILABLE else StreamAvailability.MISSING_HARDWARE,
            gyroscope = if (gyroSensor != null) StreamAvailability.AVAILABLE else StreamAvailability.MISSING_HARDWARE,
            light = if (lightSensor != null) StreamAvailability.AVAILABLE else StreamAvailability.MISSING_HARDWARE,
            proximity = if (proximitySensor != null) StreamAvailability.AVAILABLE else StreamAvailability.MISSING_HARDWARE,
            microphone = when {
                !hasMicHardware -> StreamAvailability.MISSING_HARDWARE
                !micGranted -> StreamAvailability.PERMISSION_DENIED
                else -> StreamAvailability.AVAILABLE
            },
        )
    }

    fun currentAvailability(): SensorAvailabilitySnapshot = synchronized(lock) { availability }

    fun currentReadings(): LiveSensorReadings = synchronized(lock) { latestReadings }

    fun start(scope: CoroutineScope, includeMicrophone: Boolean) {
        if (isCollecting) return
        isCollecting = true

        synchronized(lock) {
            accelMagnitudes.clear()
            gyroMagnitudes.clear()
            lightReadings.clear()
            proximityReadings.clear()
            audioDbReadings.clear()
            latestReadings = LiveSensorReadings()
        }

        val sm = sensorManager
        var accelStatus = if (accelSensor != null) StreamAvailability.UNAVAILABLE else StreamAvailability.MISSING_HARDWARE
        var gyroStatus = if (gyroSensor != null) StreamAvailability.UNAVAILABLE else StreamAvailability.MISSING_HARDWARE
        var lightStatus = if (lightSensor != null) StreamAvailability.UNAVAILABLE else StreamAvailability.MISSING_HARDWARE
        var proxStatus = if (proximitySensor != null) StreamAvailability.UNAVAILABLE else StreamAvailability.MISSING_HARDWARE

        if (sm != null) {
            accelSensor?.let {
                if (sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)) {
                    accelStatus = StreamAvailability.ACTIVE
                }
            }
            gyroSensor?.let {
                if (sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)) {
                    gyroStatus = StreamAvailability.ACTIVE
                }
            }
            lightSensor?.let {
                if (sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)) {
                    lightStatus = StreamAvailability.ACTIVE
                }
            }
            proximitySensor?.let {
                if (sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)) {
                    proxStatus = StreamAvailability.ACTIVE
                }
            }
        }

        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val hasMicHardware = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        var micStatus = when {
            !hasMicHardware -> StreamAvailability.MISSING_HARDWARE
            !micGranted -> StreamAvailability.PERMISSION_DENIED
            !includeMicrophone -> StreamAvailability.AVAILABLE
            else -> StreamAvailability.ACTIVE
        }
        var micNote = ""

        if (includeMicrophone && micGranted && hasMicHardware) {
            val started = startAudioRmsLoop(scope) { errMsg ->
                synchronized(lock) {
                    availability = availability.copy(
                        microphone = StreamAvailability.UNAVAILABLE,
                        detailNote = errMsg,
                    )
                }
            }
            if (!started) {
                micStatus = StreamAvailability.UNAVAILABLE
                micNote = context.getString(R.string.sleep_error_audio_init)
            }
        }

        synchronized(lock) {
            availability = SensorAvailabilitySnapshot(
                accelerometer = accelStatus,
                gyroscope = gyroStatus,
                light = lightStatus,
                proximity = proxStatus,
                microphone = micStatus,
                detailNote = micNote,
            )
        }
    }

    fun stop() {
        isCollecting = false
        sensorManager?.unregisterListener(this)
        audioJob?.cancel()
        audioJob = null
        synchronized(lock) {
            availability = inspectStaticAvailability()
        }
    }

    /** Drains accumulated samples into one [SensorFeatureWindow] with zero fabricated values. */
    fun flushWindow(windowStartMillis: Long, windowEndMillis: Long): SensorFeatureWindow {
        return synchronized(lock) {
            val accelVar = computeVariance(accelMagnitudes)
            val gyroMean = computeMean(gyroMagnitudes)
            val lightMean = computeMean(lightReadings)
            val proxNear = if (proximityReadings.isNotEmpty()) {
                proximityReadings.count { it } >= (proximityReadings.size + 1) / 2
            } else {
                null
            }
            val audioDb = computeMean(audioDbReadings)
            val sampleCount = accelMagnitudes.size + gyroMagnitudes.size +
                lightReadings.size + proximityReadings.size + audioDbReadings.size

            accelMagnitudes.clear()
            gyroMagnitudes.clear()
            lightReadings.clear()
            proximityReadings.clear()
            audioDbReadings.clear()

            SensorFeatureWindow(
                windowStartMillis = windowStartMillis,
                windowEndMillis = windowEndMillis,
                accelVariance = accelVar,
                gyroMeanMagnitude = gyroMean,
                lightLuxMean = lightMean,
                proximityNear = proxNear,
                audioRmsDb = audioDb,
                sampleCount = sampleCount,
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioRmsLoop(
        scope: CoroutineScope,
        onError: (String) -> Unit,
    ): Boolean {
        val sampleRates = intArrayOf(16_000, 8_000)
        var recorder: AudioRecord? = null
        var chosenBufferSize = 0

        for (rate in sampleRates) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            val bufSize = (minBuf * 2).coerceAtLeast(2048)
            try {
                val candidate = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize,
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    recorder = candidate
                    chosenBufferSize = bufSize
                    break
                } else {
                    candidate.release()
                }
            } catch (_: SecurityException) {
                onError(context.getString(R.string.sleep_error_audio_permission))
                return false
            } catch (_: IllegalArgumentException) {
                continue
            } catch (_: IllegalStateException) {
                continue
            }
        }

        val activeRecorder = recorder ?: run {
            onError(context.getString(R.string.sleep_error_audio_init))
            return false
        }

        audioJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(chosenBufferSize / 2)
            try {
                activeRecorder.startRecording()
                while (isActive && isCollecting) {
                    val read = activeRecorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val s = buffer[i].toDouble()
                            sumSquares += s * s
                        }
                        val rms = sqrt(sumSquares / read.toDouble())
                        val dbFs = if (rms > 1.0) {
                            (20.0 * log10(rms / 32768.0)).coerceIn(-96.0, 0.0)
                        } else {
                            -96.0
                        }
                        synchronized(lock) {
                            audioDbReadings.add(dbFs)
                            latestReadings = latestReadings.copy(latestAudioRmsDb = dbFs)
                        }
                    } else if (read < 0) {
                        onError(context.getString(R.string.sleep_error_audio_read_format, read))
                        break
                    }
                }
            } catch (_: SecurityException) {
                onError(context.getString(R.string.sleep_error_audio_revoked))
            } catch (_: IllegalStateException) {
                onError(context.getString(R.string.sleep_error_audio_interrupted))
            } finally {
                try {
                    if (activeRecorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        activeRecorder.stop()
                    }
                } catch (_: IllegalStateException) {
                    onError(context.getString(R.string.sleep_error_audio_stop))
                } catch (_: SecurityException) {
                    onError(context.getString(R.string.sleep_error_audio_revoked))
                } finally {
                    try {
                        activeRecorder.release()
                    } catch (_: IllegalStateException) {
                        onError(context.getString(R.string.sleep_error_audio_release))
                    }
                }
            }
        }
        return true
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        synchronized(lock) {
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val z = event.values[2].toDouble()
                    val mag = sqrt(x * x + y * y + z * z)
                    accelMagnitudes.add(mag)
                    latestReadings = latestReadings.copy(latestAccelMagnitude = mag)
                }
                Sensor.TYPE_GYROSCOPE -> {
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val z = event.values[2].toDouble()
                    val mag = sqrt(x * x + y * y + z * z)
                    gyroMagnitudes.add(mag)
                    latestReadings = latestReadings.copy(latestGyroMagnitude = mag)
                }
                Sensor.TYPE_LIGHT -> {
                    val lux = event.values[0].toDouble()
                    lightReadings.add(lux)
                    latestReadings = latestReadings.copy(latestLightLux = lux)
                }
                Sensor.TYPE_PROXIMITY -> {
                    val maxRange = event.sensor.maximumRange.toDouble()
                    val near = event.values[0].toDouble() < maxRange.coerceAtMost(5.0)
                    proximityReadings.add(near)
                    latestReadings = latestReadings.copy(latestProximityNear = near)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op; sensor accuracy changes do not alter feature extraction.
    }

    private fun computeMean(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        return values.sum() / values.size.toDouble()
    }

    private fun computeVariance(values: List<Double>): Double? {
        if (values.size < 2) return null
        val mean = values.sum() / values.size.toDouble()
        var sumSq = 0.0
        for (v in values) {
            val d = v - mean
            sumSq += d * d
        }
        return sumSq / values.size.toDouble()
    }
}
