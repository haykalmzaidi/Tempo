package com.example.sleep

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

enum class StreamAvailability {
    AVAILABLE,
    ACTIVE,
    MISSING_HARDWARE,
    UNAVAILABLE,
}

data class SensorAvailabilitySnapshot(
    val accelerometer: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val gyroscope: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val light: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
    val proximity: StreamAvailability = StreamAvailability.MISSING_HARDWARE,
)

data class LiveSensorReadings(
    val latestAccelMagnitude: Double? = null,
    val latestGyroMagnitude: Double? = null,
    val latestLightLux: Double? = null,
    val latestProximityNear: Boolean? = null,
)

data class SensorFeatureWindow(
    val accelVariance: Double?,
    val gyroMeanMagnitude: Double?,
    val lightLuxMean: Double?,
    val proximityNear: Boolean?,
)

class SensorStreamCollector(context: Context) : SensorEventListener {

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

    private var latestReadings = LiveSensorReadings()
    private var availability = inspectStaticAvailability()

    fun inspectStaticAvailability(): SensorAvailabilitySnapshot = SensorAvailabilitySnapshot(
        accelerometer = if (accelSensor != null) {
            StreamAvailability.AVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        },
        gyroscope = if (gyroSensor != null) {
            StreamAvailability.AVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        },
        light = if (lightSensor != null) {
            StreamAvailability.AVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        },
        proximity = if (proximitySensor != null) {
            StreamAvailability.AVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        },
    )

    fun currentAvailability(): SensorAvailabilitySnapshot = synchronized(lock) { availability }

    fun currentReadings(): LiveSensorReadings = synchronized(lock) { latestReadings }

    fun start() {
        synchronized(lock) {
            accelMagnitudes.clear()
            gyroMagnitudes.clear()
            lightReadings.clear()
            proximityReadings.clear()
            latestReadings = LiveSensorReadings()
        }

        val sm = sensorManager
        var accelStatus = if (accelSensor != null) {
            StreamAvailability.UNAVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        }
        var gyroStatus = if (gyroSensor != null) {
            StreamAvailability.UNAVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        }
        var lightStatus = if (lightSensor != null) {
            StreamAvailability.UNAVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        }
        var proximityStatus = if (proximitySensor != null) {
            StreamAvailability.UNAVAILABLE
        } else {
            StreamAvailability.MISSING_HARDWARE
        }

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
                    proximityStatus = StreamAvailability.ACTIVE
                }
            }
        }

        synchronized(lock) {
            availability = SensorAvailabilitySnapshot(
                accelerometer = accelStatus,
                gyroscope = gyroStatus,
                light = lightStatus,
                proximity = proximityStatus,
            )
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
        synchronized(lock) {
            availability = inspectStaticAvailability()
        }
    }

    fun flushWindow(): SensorFeatureWindow =
        synchronized(lock) {
            val accelVariance = computeVariance(accelMagnitudes)
            val gyroMeanMagnitude = computeMean(gyroMagnitudes)
            val lightLuxMean = computeMean(lightReadings)
            val proximityNear = if (proximityReadings.isNotEmpty()) {
                proximityReadings.count { it } >= (proximityReadings.size + 1) / 2
            } else {
                null
            }
            accelMagnitudes.clear()
            gyroMagnitudes.clear()
            lightReadings.clear()
            proximityReadings.clear()

            SensorFeatureWindow(
                accelVariance = accelVariance,
                gyroMeanMagnitude = gyroMeanMagnitude,
                lightLuxMean = lightLuxMean,
                proximityNear = proximityNear,
            )
        }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        synchronized(lock) {
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val z = event.values[2].toDouble()
                    val magnitude = sqrt(x * x + y * y + z * z)
                    accelMagnitudes.add(magnitude)
                    latestReadings = latestReadings.copy(latestAccelMagnitude = magnitude)
                }

                Sensor.TYPE_GYROSCOPE -> {
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val z = event.values[2].toDouble()
                    val magnitude = sqrt(x * x + y * y + z * z)
                    gyroMagnitudes.add(magnitude)
                    latestReadings = latestReadings.copy(latestGyroMagnitude = magnitude)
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

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun computeMean(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        return values.sum() / values.size.toDouble()
    }

    private fun computeVariance(values: List<Double>): Double? {
        if (values.size < 2) return null
        val mean = values.sum() / values.size.toDouble()
        return values.sumOf { value ->
            val difference = value - mean
            difference * difference
        } / values.size.toDouble()
    }
}
