package com.rokiddiy.app

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

internal data class ImuVector(val x: Float, val y: Float, val z: Float) {
    operator fun plus(other: ImuVector) = ImuVector(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: ImuVector) = ImuVector(x - other.x, y - other.y, z - other.z)
    operator fun times(scale: Float) = ImuVector(x * scale, y * scale, z * scale)

    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun normalized(): ImuVector {
        val magnitude = length()
        return if (magnitude > 1e-8f) this * (1f / magnitude) else ZERO
    }

    fun cross(other: ImuVector) = ImuVector(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    companion object {
        val ZERO = ImuVector(0f, 0f, 0f)
        val WORLD_UP = ImuVector(0f, 1f, 0f)
    }
}

internal data class Max2ImuSample(
    val timestampNs: Long,
    val accelerationMetersPerSecondSquared: ImuVector,
    val angularRateRadiansPerSecond: ImuVector
)

internal data class GyroCalibrationState(
    val active: Boolean,
    val remainingSeconds: Int,
    val stationary: Boolean
)

internal data class PoseUpdate(
    val pose: HeadPose,
    val calibration: GyroCalibrationState,
    val calibrationCompleted: Boolean
)

/** Quaternion-based 3DoF filter for the Max-family raw accelerometer and gyro reports. */
internal class Max2OrientationFilter {
    private var orientation = Quaternion.IDENTITY
    private var reference = Quaternion.IDENTITY
    private var gyroBias = ImuVector.ZERO
    private var lastTimestampNs = 0L
    private var initialised = false
    private var stationarySeconds = 0f
    private var calibrationRemainingSeconds = 0f
    private var stationary = false

    @Synchronized
    fun resetSession() {
        orientation = Quaternion.IDENTITY
        reference = Quaternion.IDENTITY
        lastTimestampNs = 0L
        initialised = false
        stationarySeconds = 0f
        calibrationRemainingSeconds = 0f
        stationary = false
    }

    /** Keeps the current pose and makes it the new forward direction. */
    @Synchronized
    fun recenter() {
        if (initialised) reference = orientation
    }

    /** Starts a stillness-only calibration. The glasses should be set down for this period. */
    @Synchronized
    fun beginCalibration(seconds: Float = CALIBRATION_SECONDS) {
        calibrationRemainingSeconds = seconds.coerceIn(1f, 30f)
        stationarySeconds = 0f
    }

    @Synchronized
    fun calibrationState(): GyroCalibrationState = GyroCalibrationState(
        active = calibrationRemainingSeconds > 0f,
        remainingSeconds = ceil(calibrationRemainingSeconds.toDouble()).toInt(),
        stationary = stationary
    )

    @Synchronized
    fun update(sample: Max2ImuSample): PoseUpdate {
        val acceleration = sample.accelerationMetersPerSecondSquared
        val accelerationMagnitude = acceleration.length()

        if (!initialised) {
            if (accelerationMagnitude > MIN_ACCELERATION_FOR_SEED) {
                orientation = Quaternion.fromTo(acceleration.normalized(), ImuVector.WORLD_UP)
                reference = orientation
                lastTimestampNs = sample.timestampNs
                initialised = true
            }
            return result(calibrationCompleted = false)
        }

        val elapsedNs = sample.timestampNs - lastTimestampNs
        if (elapsedNs <= 0L) return result(calibrationCompleted = false)
        lastTimestampNs = sample.timestampNs
        val dt = elapsedNs / NANOS_PER_SECOND
        if (dt !in MIN_SAMPLE_INTERVAL_SECONDS..MAX_SAMPLE_INTERVAL_SECONDS) {
            stationary = false
            stationarySeconds = 0f
            return result(calibrationCompleted = false)
        }

        val gyroResidual = sample.angularRateRadiansPerSecond - gyroBias
        val accelerationIsStable =
            abs(accelerationMagnitude - GRAVITY_METERS_PER_SECOND_SQUARED) < STATIONARY_ACCEL_TOLERANCE
        val passivelyStationary = gyroResidual.length() < STATIONARY_GYRO_THRESHOLD && accelerationIsStable
        val calibrationStationary =
            gyroResidual.length() < EXPLICIT_CALIBRATION_GYRO_LIMIT && accelerationIsStable
        val explicitCalibrationActive = calibrationRemainingSeconds > 0f
        stationary = if (explicitCalibrationActive) calibrationStationary else passivelyStationary
        stationarySeconds = if (passivelyStationary) stationarySeconds + dt else 0f

        var calibrationCompleted = false
        if (explicitCalibrationActive && calibrationStationary) {
            gyroBias += gyroResidual * smoothingAlpha(dt, EXPLICIT_BIAS_TIME_CONSTANT_SECONDS)
            val remaining = calibrationRemainingSeconds - dt
            calibrationRemainingSeconds = if (remaining <= CALIBRATION_COMPLETION_EPSILON_SECONDS) 0f else remaining
            calibrationCompleted = calibrationRemainingSeconds == 0f
        } else if (calibrationRemainingSeconds == 0f && stationarySeconds >= STATIONARY_DWELL_SECONDS) {
            gyroBias += gyroResidual * smoothingAlpha(dt, PASSIVE_BIAS_TIME_CONSTANT_SECONDS)
        }

        var correctedRate = sample.angularRateRadiansPerSecond - gyroBias

        // Gravity corrects pitch and roll. Ignore acceleration that is far from 1 g.
        if (abs(accelerationMagnitude - GRAVITY_METERS_PER_SECOND_SQUARED) < ACCEL_FUSION_TOLERANCE &&
            accelerationMagnitude > MIN_ACCELERATION_FOR_SEED
        ) {
            val measuredUp = acceleration * (1f / accelerationMagnitude)
            val expectedUp = orientation.inverse().rotate(ImuVector.WORLD_UP)
            correctedRate += measuredUp.cross(expectedUp) * ACCELERATION_CORRECTION_GAIN
        }

        // A manually requested calibration is started only after the glasses are set down.
        // Do not turn the offset being measured into an apparent head rotation.
        val speed = if (explicitCalibrationActive && calibrationStationary) 0f else correctedRate.length()
        if (speed > MIN_ANGULAR_RATE) {
            val halfAngle = speed * dt * 0.5f
            val axis = correctedRate * (1f / speed)
            val delta = Quaternion(
                x = axis.x * sin(halfAngle),
                y = axis.y * sin(halfAngle),
                z = axis.z * sin(halfAngle),
                w = cos(halfAngle)
            )
            orientation = (orientation * delta).normalized()
        }

        return result(calibrationCompleted)
    }

    private fun result(calibrationCompleted: Boolean): PoseUpdate {
        val relative = (reference.inverse() * orientation).normalized()
        return PoseUpdate(relative.toHeadPose(), calibrationState(), calibrationCompleted)
    }

    private fun smoothingAlpha(dt: Float, timeConstant: Float): Float =
        (1f - exp((-dt / timeConstant).toDouble()).toFloat()).coerceIn(0f, 1f)

    private fun Quaternion.toHeadPose(): HeadPose {
        // The Max-family sensor frame maps X to pitch, Y to yaw, and Z to roll.
        val r02 = 2f * (x * z + w * y)
        val r12 = 2f * (y * z - w * x)
        val r22 = 1f - 2f * (x * x + y * y)
        val r10 = 2f * (x * y + w * z)
        val r11 = 1f - 2f * (x * x + z * z)
        val pitch = asin((-r12).coerceIn(-1f, 1f))
        val yaw = atan2(r02, r22)
        val roll = atan2(r10, r11)
        return HeadPose(
            yawDegrees = Math.toDegrees(yaw.toDouble()).toFloat(),
            pitchDegrees = Math.toDegrees(pitch.toDouble()).toFloat(),
            rollDegrees = Math.toDegrees(roll.toDouble()).toFloat()
        )
    }

    private data class Quaternion(val x: Float, val y: Float, val z: Float, val w: Float) {
        operator fun times(other: Quaternion) = Quaternion(
            x = w * other.x + x * other.w + y * other.z - z * other.y,
            y = w * other.y - x * other.z + y * other.w + z * other.x,
            z = w * other.z + x * other.y - y * other.x + z * other.w,
            w = w * other.w - x * other.x - y * other.y - z * other.z
        )

        fun inverse(): Quaternion {
            val normSquared = x * x + y * y + z * z + w * w
            if (normSquared < 1e-12f) return IDENTITY
            return Quaternion(-x / normSquared, -y / normSquared, -z / normSquared, w / normSquared)
        }

        fun normalized(): Quaternion {
            val norm = sqrt(x * x + y * y + z * z + w * w)
            if (norm < 1e-8f) return IDENTITY
            return Quaternion(x / norm, y / norm, z / norm, w / norm)
        }

        fun rotate(vector: ImuVector): ImuVector {
            val rotated = this * Quaternion(vector.x, vector.y, vector.z, 0f) * inverse()
            return ImuVector(rotated.x, rotated.y, rotated.z)
        }

        companion object {
            val IDENTITY = Quaternion(0f, 0f, 0f, 1f)

            fun fromTo(from: ImuVector, to: ImuVector): Quaternion {
                val a = from.normalized()
                val b = to.normalized()
                val dot = (a.x * b.x + a.y * b.y + a.z * b.z).coerceIn(-1f, 1f)
                if (dot > 0.999999f) return IDENTITY
                if (dot < -0.999999f) {
                    val candidate = if (abs(a.x) < 0.8f) ImuVector(1f, 0f, 0f) else ImuVector(0f, 0f, 1f)
                    val axis = a.cross(candidate).normalized()
                    return Quaternion(axis.x, axis.y, axis.z, 0f)
                }
                val cross = a.cross(b)
                return Quaternion(cross.x, cross.y, cross.z, 1f + dot).normalized()
            }
        }
    }

    companion object {
        private const val GRAVITY_METERS_PER_SECOND_SQUARED = 9.81f
        private const val MIN_ACCELERATION_FOR_SEED = 1f
        private const val ACCEL_FUSION_TOLERANCE = 1.5f
        private const val STATIONARY_ACCEL_TOLERANCE = 0.25f
        private const val STATIONARY_GYRO_THRESHOLD = 0.03f
        private const val EXPLICIT_CALIBRATION_GYRO_LIMIT = 0.25f
        private const val STATIONARY_DWELL_SECONDS = 1f
        private const val EXPLICIT_BIAS_TIME_CONSTANT_SECONDS = 1f
        private const val PASSIVE_BIAS_TIME_CONSTANT_SECONDS = 20f
        private const val ACCELERATION_CORRECTION_GAIN = 1f
        private const val CALIBRATION_SECONDS = 6f
        private const val CALIBRATION_COMPLETION_EPSILON_SECONDS = 0.001f
        private const val MIN_ANGULAR_RATE = 1e-6f
        private const val MIN_SAMPLE_INTERVAL_SECONDS = 0.0001f
        private const val MAX_SAMPLE_INTERVAL_SECONDS = 0.1f
        private const val NANOS_PER_SECOND = 1_000_000_000f
    }
}
