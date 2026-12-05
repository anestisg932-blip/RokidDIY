package com.rokiddiy.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class Max2OrientationFilterTest {
    @Test
    fun gyroRotationTracksPitchAndGravityKeepsItLevelled() {
        val filter = Max2OrientationFilter()
        val stepSeconds = 0.01f
        filter.update(sample(1_000_000_000L, up(), ImuVector.ZERO))

        var estimate = PoseUpdate(HeadPose(), GyroCalibrationState(false, 0, false), false)
        repeat(100) { index ->
            val angle = (index + 1) * stepSeconds
            val measuredUp = ImuVector(0f, 9.81f * cos(angle), -9.81f * sin(angle))
            estimate = filter.update(
                sample(
                    timestampNs = 1_000_000_000L + ((index + 1) * 10_000_000L),
                    acceleration = measuredUp,
                    gyro = ImuVector(1f, 0f, 0f)
                )
            )
        }

        assertEquals(57.3f, estimate.pose.pitchDegrees, 0.5f)
        assertEquals(0f, estimate.pose.yawDegrees, 0.5f)
        assertEquals(0f, estimate.pose.rollDegrees, 0.5f)
    }

    @Test
    fun gravityCorrectionRecoversTiltWithoutGyroRotation() {
        val filter = Max2OrientationFilter()
        val targetAngle = Math.toRadians(15.0).toFloat()
        val tiltedUp = ImuVector(0f, 9.81f * cos(targetAngle), -9.81f * sin(targetAngle))
        filter.update(sample(1_000_000_000L, up(), ImuVector.ZERO))

        var estimate = PoseUpdate(HeadPose(), GyroCalibrationState(false, 0, false), false)
        repeat(300) { index ->
            estimate = filter.update(
                sample(1_000_000_000L + ((index + 1) * 10_000_000L), tiltedUp, ImuVector.ZERO)
            )
        }

        assertTrue("gravity correction should pull pitch toward the measured 15°", estimate.pose.pitchDegrees > 12f)
        assertTrue(estimate.pose.pitchDegrees < 16f)
    }

    @Test
    fun recenterMakesTheCurrentOrientationTheNewOrigin() {
        val filter = Max2OrientationFilter()
        filter.update(sample(1_000_000_000L, up(), ImuVector.ZERO))
        repeat(100) { index ->
            filter.update(
                sample(
                    1_000_000_000L + ((index + 1) * 10_000_000L),
                    up(),
                    ImuVector(0f, 0.2f, 0f)
                )
            )
        }

        filter.recenter()
        val centered = filter.update(sample(2_010_000_000L, up(), ImuVector.ZERO)).pose
        assertEquals(0f, centered.yawDegrees, 0.1f)

        val turned = filter.update(sample(2_110_000_000L, up(), ImuVector(0f, 0.2f, 0f))).pose
        assertEquals(1.15f, turned.yawDegrees, 0.2f)
    }

    @Test
    fun manualCalibrationLearnsAStationaryGyroBias() {
        val filter = Max2OrientationFilter()
        filter.update(sample(1_000_000_000L, up(), ImuVector.ZERO))
        filter.beginCalibration(seconds = 2f)

        var estimate = PoseUpdate(HeadPose(), GyroCalibrationState(true, 2, true), false)
        repeat(200) { index ->
            estimate = filter.update(
                sample(
                    1_000_000_000L + ((index + 1) * 10_000_000L),
                    up(),
                    ImuVector(0.1f, 0f, 0f)
                )
            )
        }

        assertTrue(estimate.calibrationCompleted)
        assertTrue(!estimate.calibration.active)
        assertEquals(0, estimate.calibration.remainingSeconds)
        assertTrue("stationary calibration should keep the estimated pose close to zero", kotlin.math.abs(estimate.pose.pitchDegrees) < 0.5f)
    }

    @Test
    fun manualCalibrationWaitsWhileTheGlassesAreMoving() {
        val filter = Max2OrientationFilter()
        filter.update(sample(1_000_000_000L, up(), ImuVector.ZERO))
        filter.beginCalibration(seconds = 1f)

        val estimate = filter.update(
            sample(1_010_000_000L, up(), ImuVector(0.5f, 0f, 0f))
        )

        assertTrue(estimate.calibration.active)
        assertTrue(!estimate.calibration.stationary)
        assertEquals(1, estimate.calibration.remainingSeconds)
    }

    private fun up() = ImuVector(0f, 9.81f, 0f)

    private fun sample(timestampNs: Long, acceleration: ImuVector, gyro: ImuVector) =
        Max2ImuSample(timestampNs, acceleration, gyro)
}
