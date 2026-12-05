package com.rokiddiy.app

import kotlin.math.PI
import kotlin.math.sqrt

/** Adaptive angular smoothing for a steadier preview; this is not Rokid's proprietary Sport mode. */
internal class SpatialPoseStabilizer(
    private val minimumCutoffHz: Float = 1f,
    private val velocityGain: Float = 0.8f
) {
    private var filteredPose: HeadPose? = null
    private var lastTarget: HeadPose? = null
    private var lastTimestampNs = 0L

    @Synchronized
    fun reset(pose: HeadPose? = null, timestampNs: Long = 0L) {
        filteredPose = pose
        lastTarget = pose
        lastTimestampNs = timestampNs
    }

    @Synchronized
    fun update(target: HeadPose, timestampNs: Long): HeadPose {
        val previousTarget = lastTarget
        val current = filteredPose
        if (previousTarget == null || current == null || lastTimestampNs <= 0L) {
            reset(target, timestampNs)
            return target
        }

        val elapsedNs = timestampNs - lastTimestampNs
        if (elapsedNs <= 0L) return current
        val dt = elapsedNs / NANOS_PER_SECOND
        if (dt > MAX_SAMPLE_INTERVAL_SECONDS) {
            reset(target, timestampNs)
            return target
        }

        val yawDelta = angleDeltaDegrees(previousTarget.yawDegrees, target.yawDegrees)
        val pitchDelta = angleDeltaDegrees(previousTarget.pitchDegrees, target.pitchDegrees)
        val rollDelta = angleDeltaDegrees(previousTarget.rollDegrees, target.rollDegrees)
        val angularSpeedRadiansPerSecond = Math.toRadians(
            sqrt(yawDelta * yawDelta + pitchDelta * pitchDelta + rollDelta * rollDelta).toDouble() / dt
        ).toFloat()
        val cutoffHz = minimumCutoffHz + velocityGain * angularSpeedRadiansPerSecond
        val alpha = smoothingAlpha(dt, cutoffHz)

        val result = HeadPose(
            yawDegrees = smoothAngle(current.yawDegrees, target.yawDegrees, alpha),
            pitchDegrees = smoothAngle(current.pitchDegrees, target.pitchDegrees, alpha),
            rollDegrees = smoothAngle(current.rollDegrees, target.rollDegrees, alpha)
        )
        filteredPose = result
        lastTarget = target
        lastTimestampNs = timestampNs
        return result
    }

    private fun smoothAngle(current: Float, target: Float, alpha: Float): Float =
        wrapDegrees(current + angleDeltaDegrees(current, target) * alpha)

    private fun angleDeltaDegrees(from: Float, to: Float): Float = wrapDegrees(to - from)

    private fun wrapDegrees(value: Float): Float {
        var wrapped = (value + 180f) % 360f
        if (wrapped < 0f) wrapped += 360f
        return wrapped - 180f
    }

    private fun smoothingAlpha(dt: Float, cutoffHz: Float): Float {
        val angularCutoff = 2f * PI.toFloat() * cutoffHz.coerceAtLeast(MIN_CUTOFF_HZ)
        val scaledDt = angularCutoff * dt
        return (scaledDt / (1f + scaledDt)).coerceIn(0f, 1f)
    }

    companion object {
        private const val NANOS_PER_SECOND = 1_000_000_000f
        private const val MAX_SAMPLE_INTERVAL_SECONDS = 0.25f
        private const val MIN_CUTOFF_HZ = 0.1f
    }
}
