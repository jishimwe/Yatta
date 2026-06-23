package com.jpishimwe.yatta.model

import androidx.compose.ui.unit.IntSize
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FitModeTest {
    @Test
    fun `Width resolves to Width regardless of size`() {
        assertEquals(FitMode.Width, FitMode.Width.resolveForSize(IntSize(800, 600)))
        assertEquals(FitMode.Width, FitMode.Width.resolveForSize(null))
    }

    @Test
    fun `Height resolves to Height regardless of size`() {
        assertEquals(FitMode.Height, FitMode.Height.resolveForSize(IntSize(800, 600)))
        assertEquals(FitMode.Height, FitMode.Height.resolveForSize(null))
    }

    @Test
    fun `Screen resolves to Screen regardless of size`() {
        assertEquals(FitMode.Screen, FitMode.Screen.resolveForSize(IntSize(800, 600)))
        assertEquals(FitMode.Screen, FitMode.Screen.resolveForSize(null))
    }

    @Test
    fun `Smart with null intrinsic size falls back to Screen`() {
        assertEquals(FitMode.Screen, FitMode.Smart.resolveForSize(null))
    }

    @Test
    fun `Smart with tall page resolves to Width`() {
        val tall = IntSize(width = 800, height = 1200)
        assertEquals(FitMode.Width, FitMode.Smart.resolveForSize(tall))
    }

    @Test
    fun `Smart with wide page resolves to Height`() {
        val wide = IntSize(width = 1200, height = 800)
        assertEquals(FitMode.Height, FitMode.Smart.resolveForSize(wide))
    }

    @Test
    fun `Smart with square page resolves to Height`() {
        val square = IntSize(width = 800, height = 800)
        assertEquals(FitMode.Height, FitMode.Smart.resolveForSize(square))
    }
}
