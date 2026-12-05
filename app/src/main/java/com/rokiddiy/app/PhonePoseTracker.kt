package com.rokiddiy.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.PI

/**
 * Development-only pose source backed by the Android device's rotation sensor.
 * It deliberately does not claim to read the Rokid glasses IMU.
 */
class PhonePoseTracker(context: Context) : SensorEventListener, HeadPoseSource {
    private val sensorManager = context.applicationContext
        .getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var referenceOrientation: FloatArray? = null
    private var latestOrientation: FloatArray? = null
    private var listener: ((HeadPose) -> Unit)? = null

    override var isRunning: Boolean = false
        private set

    override fun start(onPoseChanged: (HeadPose) -> Unit): Boolean {
        if (isRunning) return true
        val sensor = rotationSensor ?: return false
        listener = onPoseChanged
        referenceOrientation = null
        isRunning = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        return isRunning
    }

    override fun stop() {
        if (isRunning) sensorManager.unregisterListener(this)
        isRunning = false
        listener = null
    }

    override fun recenter() {
        referenceOrientation = latestOrientation?.copyOf()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR &&
            event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR
        ) return

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientation)
        val current = orientation.copyOf()
        latestOrientation = current
        val reference = referenceOrientation ?: current.copyOf().also { referenceOrientation = it }

        listener?.invoke(
            HeadPose(
                yawDegrees = Math.toDegrees(wrapRadians(current[0] - reference[0]).toDouble()).toFloat(),
                pitchDegrees = Math.toDegrees(wrapRadians(current[1] - reference[1]).toDouble()).toFloat(),
                rollDegrees = Math.toDegrees(wrapRadians(current[2] - reference[2]).toDouble()).toFloat()
            )
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun wrapRadians(value: Float): Float {
        val fullCircle = (2.0 * PI).toFloat()
        val halfCircle = PI.toFloat()
        var wrapped = (value + halfCircle) % fullCircle
        if (wrapped < 0f) wrapped += fullCircle
        return wrapped - halfCircle
    }
}
