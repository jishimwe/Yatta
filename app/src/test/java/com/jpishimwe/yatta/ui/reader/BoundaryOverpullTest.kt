package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.geometry.Offset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Pure geometry behind [BoundaryOverpull]'s peek panels — edge side, slide and reduce motion. */
class BoundaryOverpullTest {
    private val panel = 200f

    @Test
    fun `ltr puts previous on the left and next on the right`() {
        assertTrue(overpullFromLeftEdge(AdjacentDirection.Previous, isRtl = false))
        assertFalse(overpullFromLeftEdge(AdjacentDirection.Next, isRtl = false))
    }

    @Test
    fun `rtl mirrors both edges so next emerges from the left where the pull happens`() {
        assertFalse(overpullFromLeftEdge(AdjacentDirection.Previous, isRtl = true))
        assertTrue(overpullFromLeftEdge(AdjacentDirection.Next, isRtl = true))
    }

    @Test
    fun `a left-edge panel starts fully off-screen left and slides right`() {
        val hidden =
            overpullTranslation(AdjacentDirection.Previous, 0f, panel, false, false, false)
        val shown =
            overpullTranslation(AdjacentDirection.Previous, panel, panel, false, false, false)
        assertEquals(Offset(-panel, 0f), hidden)
        assertEquals(Offset(0f, 0f), shown)
    }

    @Test
    fun `rtl next slides in from the left, not the far right edge`() {
        val partial = overpullTranslation(AdjacentDirection.Next, 50f, panel, true, false, false)
        assertEquals(Offset(50f - panel, 0f), partial)
    }

    @Test
    fun `vertical mode slides on the y axis only`() {
        val next = overpullTranslation(AdjacentDirection.Next, 50f, panel, false, true, false)
        assertEquals(Offset(0f, panel - 50f), next)
    }

    @Test
    fun `reduce motion never translates the panel`() {
        AdjacentDirection.entries.forEach { dir ->
            listOf(false, true).forEach { rtl ->
                assertEquals(
                    Offset.Zero,
                    overpullTranslation(dir, 120f, panel, rtl, false, reducedMotion = true),
                )
            }
        }
    }
}
