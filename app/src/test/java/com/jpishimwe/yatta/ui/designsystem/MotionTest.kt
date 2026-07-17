package com.jpishimwe.yatta.ui.designsystem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The typed variants (motion-grounding §0/Task 1) exist so no call site has a reason to hand-roll
 * a spring — that only holds if they actually share stiffness/damping with their Float parent.
 */
class MotionTest {
    @Test
    fun `spatialRect and spatialIntOffset share stiffness and damping with spatial`() {
        assertEquals(Motion.spatial.stiffness, Motion.spatialRect.stiffness)
        assertEquals(Motion.spatial.dampingRatio, Motion.spatialRect.dampingRatio)

        assertEquals(Motion.spatial.stiffness, Motion.spatialIntOffset.stiffness)
        assertEquals(Motion.spatial.dampingRatio, Motion.spatialIntOffset.dampingRatio)
    }

    @Test
    fun `effectsIntSize and effectsColor share stiffness and damping with effects`() {
        assertEquals(Motion.effects.stiffness, Motion.effectsIntSize.stiffness)
        assertEquals(Motion.effects.dampingRatio, Motion.effectsIntSize.dampingRatio)

        assertEquals(Motion.effects.stiffness, Motion.effectsColor.stiffness)
        assertEquals(Motion.effects.dampingRatio, Motion.effectsColor.dampingRatio)
    }

    @Test
    fun `fastDp shares stiffness and damping with fast`() {
        assertEquals(Motion.fast.stiffness, Motion.fastDp.stiffness)
        assertEquals(Motion.fast.dampingRatio, Motion.fastDp.dampingRatio)
    }

    @Test
    fun `spatial and effects are tuned to different stiffness`() {
        assertEquals(300f, Motion.spatial.stiffness)
        assertEquals(400f, Motion.effects.stiffness)
    }
}
