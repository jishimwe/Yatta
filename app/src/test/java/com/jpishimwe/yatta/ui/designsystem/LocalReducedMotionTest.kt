package com.jpishimwe.yatta.ui.designsystem

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalReducedMotionTest {
    @Test
    fun `system on always reduces regardless of override`() {
        assertTrue(effectiveReducedMotion(system = true, override = null))
        assertTrue(effectiveReducedMotion(system = true, override = false))
        assertTrue(effectiveReducedMotion(system = true, override = true))
    }

    @Test
    fun `system off with no override passes system through`() {
        assertFalse(effectiveReducedMotion(system = false, override = null))
    }

    @Test
    fun `app override can add reduction the system doesn't have`() {
        assertTrue(effectiveReducedMotion(system = false, override = true))
    }

    @Test
    fun `app override can never turn off reduction the system already forces`() {
        // The OR is one-directional: override = false must not fight a true system read.
        assertTrue(effectiveReducedMotion(system = true, override = false))
    }

    @Test
    fun `both off stays off`() {
        assertFalse(effectiveReducedMotion(system = false, override = false))
    }
}
