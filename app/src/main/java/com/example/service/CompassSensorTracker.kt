package com.example.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import com.example.model.CardinalDirection
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tracks real hardware magnetic/fusion compass heading via Android SensorManager.
 * Uses TYPE_ROTATION_VECTOR with automatic fallback to ACCELEROMETER + MAGNETIC_FIELD,
 * and remaps axes using DisplayManager so heading remains accurate in any screen rotation.
 * Gracefully reports hasHardwareCompass = false on devices/emulators without sensors.
 */
class CompassSensorTracker(private val context: Context) {

    private val sensorManager: SensorManager? =
        context.getSystemService(SensorManager::class.java)
    private val displayManager: DisplayManager? =
        context.getSystemService(DisplayManager::class.java)

    private val rotationVectorSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    val hasHardwareCompass: Boolean
        get() = rotationVectorSensor != null ||
            (accelerometerSensor != null && magnetometerSensor != null)

    fun headingUpdates(): Flow<Float> = callbackFlow {
        val mgr = sensorManager
        if (mgr == null || !hasHardwareCompass) {
            close()
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasGeomagnetic = false

        var smoothedSin = 0.0
        var smoothedCos = 1.0
        var hasInitialSample = false
        var lastEmittedDeg = -999f

        fun emitSmoothedAzimuth(rawDegrees: Float) {
            val rad = Math.toRadians(CardinalDirection.normalizeBearing(rawDegrees).toDouble())
            val alpha = 0.18
            if (!hasInitialSample) {
                smoothedSin = sin(rad)
                smoothedCos = cos(rad)
                hasInitialSample = true
            } else {
                smoothedSin = smoothedSin * (1.0 - alpha) + sin(rad) * alpha
                smoothedCos = smoothedCos * (1.0 - alpha) + cos(rad) * alpha
            }
            val smoothedDeg = CardinalDirection.normalizeBearing(
                Math.toDegrees(atan2(smoothedSin, smoothedCos)).toFloat()
            )

            val delta = kotlin.math.abs(((smoothedDeg - lastEmittedDeg + 540f) % 360f) - 180f)
            if (lastEmittedDeg < 0f || delta >= 1.2f) {
                lastEmittedDeg = smoothedDeg
                trySend(smoothedDeg)
            }
        }

        fun computeAzimuthFromMatrix(matrix: FloatArray): Float {
            val rotation = displayManager
                ?.getDisplay(Display.DEFAULT_DISPLAY)
                ?.rotation ?: Surface.ROTATION_0

            val (axisX, axisY) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }

            val remappedOk = SensorManager.remapCoordinateSystem(
                matrix,
                axisX,
                axisY,
                remappedMatrix
            )
            SensorManager.getOrientation(
                if (remappedOk) remappedMatrix else matrix,
                orientationAngles
            )
            return Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        val azimuth = computeAzimuthFromMatrix(rotationMatrix)
                        emitSmoothedAzimuth(azimuth)
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasGeomagnetic &&
                            SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                        ) {
                            emitSmoothedAzimuth(computeAzimuthFromMatrix(rotationMatrix))
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasGeomagnetic = true
                        if (hasGravity &&
                            SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                        ) {
                            emitSmoothedAzimuth(computeAzimuthFromMatrix(rotationMatrix))
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (rotationVectorSensor != null) {
            mgr.registerListener(listener, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelerometerSensor?.let {
                mgr.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
            }
            magnetometerSensor?.let {
                mgr.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
            }
        }

        awaitClose {
            mgr.unregisterListener(listener)
        }
    }
}
