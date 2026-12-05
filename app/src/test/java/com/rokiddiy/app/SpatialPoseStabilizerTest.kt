package com.rokiddiy.app

import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialPoseStabilizerTest {
    @Test
    fun adaptiveFilterReducesAlternatingYawJitter() {
        val filter = SpatialPoseStabilizer()
        filter.reset(HeadPose(), START_NS)

        var result = HeadPose()
        repeat(30) { index ->
            val yaw = if (index % 2 == 0) 2f else -2f
            result = filter.update(HeadPose(yawDegrees = yaw), START_NS + (index + 1) * STEP_NS)
        }

        assertTrue("the filtered pose should be calmer than the 2° input jitter", kotlin.math.abs(result.yawDegrees) < 1f)
    }

    @Test
    fun filterTracksAndSettlesAfterAFastHeadTurn() {
        val filter = SpatialPoseStabilizer()
        filter.reset(HeadPose(), START_NS)
        filter.update(HeadPose(yawDegrees = 45f), START_NS + STEP_NS)

        var result = HeadPose()
        repeat(60) { index ->
            result = filter.update(HeadPose(yawDegrees = 45f), START_NS + (index + 2) * STEP_NS)
        }

        assertTrue("the preview should settle at the requested 45° turn", result.yawDegrees > 44f)
    }

    @Test
    fun angleSmoothingUsesTheShortPathAcrossYawWrap() {
        val filter = SpatialPoseStabilizer()
        filter.reset(HeadPose(yawDegrees = 179f), START_NS)

        val result = filter.update(HeadPose(yawDegrees = -179f), START_NS + STEP_NS)
        val change = ((result.yawDegrees - 179f + 540f) % 360f) - 180f

        assertTrue("a 2° turn across the wrap must stay a small turn", kotlin.math.abs(change) < 2f)
    }

    private companion object {
        const val START_NS = 1_000_000_000L
        const val STEP_NS = 16_666_667L
    }
}
