package com.jpishimwe.yatta.ui.designsystem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HeroGroundTest {
    @Test
    fun `crossfades normally when reduced motion and inspection mode are off`() {
        assertEquals(
            HERO_GROUND_CROSSFADE_MS,
            heroGroundCrossfadeMillis(reducedMotion = false, inspectionMode = false),
        )
    }

    @Test
    fun `disables crossfade when reduced motion is on`() {
        assertEquals(
            0,
            heroGroundCrossfadeMillis(reducedMotion = true, inspectionMode = false),
        )
    }

    @Test
    fun `disables crossfade in inspection mode`() {
        assertEquals(
            0,
            heroGroundCrossfadeMillis(reducedMotion = false, inspectionMode = true),
        )
    }

    @Test
    fun `disables crossfade when both reduced motion and inspection mode are on`() {
        assertEquals(
            0,
            heroGroundCrossfadeMillis(reducedMotion = true, inspectionMode = true),
        )
    }
}
