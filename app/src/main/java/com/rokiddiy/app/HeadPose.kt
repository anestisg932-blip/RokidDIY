package com.rokiddiy.app

data class HeadPose(
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f
)

/** A replaceable source so phone-sensor preview and a future glasses IMU use the same renderer. */
interface HeadPoseSource {
    val isRunning: Boolean

    fun start(onPoseChanged: (HeadPose) -> Unit): Boolean
    fun stop()
    fun recenter()
}
