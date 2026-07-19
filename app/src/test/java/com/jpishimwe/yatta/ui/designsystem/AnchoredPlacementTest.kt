package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The full placement matrix the anchored-modals plan's Stage 0 calls for: anchor centre / each
 * edge / each corner; an anchor larger than the panel; a partly off-screen anchor; an absent
 * anchor; a fully off-screen anchor; and a window narrower/shorter than the panel's minimum.
 *
 * One shared window/content/margin geometry (300x600 window, 100x150 content, 20 margin) so every
 * case's numbers were computed by hand once against [AnchoredPlacement.solve]'s documented
 * align/flip/clamp algorithm, rather than re-deriving the same formula under test.
 */
class AnchoredPlacementTest {
    private val windowSize = Size(300f, 600f)
    private val contentSize = Size(100f, 150f)
    private val margin = 20f
    private val originDelta = 0.0001f

    private fun solve(anchor: Rect?) =
        AnchoredPlacement.solve(anchor, contentSize, windowSize, margin)

    private fun assertOrigin(
        expected: Offset,
        actual: Offset,
    ) {
        assertEquals(expected.x, actual.x, originDelta)
        assertEquals(expected.y, actual.y, originDelta)
    }

    @Test
    fun `anchor at centre aligns without flip or clamp`() {
        val result = solve(Rect(100f, 200f, 150f, 250f))
        assertEquals(Rect(100f, 200f, 200f, 350f), result.rect)
        assertOrigin(Offset(0.25f, 0.16666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor near top edge clamps top without flipping`() {
        val result = solve(Rect(100f, 5f, 150f, 25f))
        assertEquals(Rect(100f, 20f, 200f, 170f), result.rect)
        assertOrigin(Offset(0.25f, -0.03333333f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor near bottom edge flips then clamps back into the window`() {
        val result = solve(Rect(100f, 560f, 150f, 590f))
        assertEquals(Rect(100f, 430f, 200f, 580f), result.rect)
        assertOrigin(Offset(0.25f, 0.96666667f), result.transformOrigin)
        assertTrue(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor near left edge clamps left`() {
        val result = solve(Rect(5f, 200f, 55f, 250f))
        assertEquals(Rect(20f, 200f, 120f, 350f), result.rect)
        assertOrigin(Offset(0.1f, 0.16666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor near right edge clamps right`() {
        val result = solve(Rect(260f, 200f, 290f, 250f))
        assertEquals(Rect(180f, 200f, 280f, 350f), result.rect)
        assertOrigin(Offset(0.95f, 0.16666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor in top-left corner clamps both axes`() {
        val result = solve(Rect(5f, 5f, 35f, 35f))
        assertEquals(Rect(20f, 20f, 120f, 170f), result.rect)
        assertOrigin(Offset(0f, 0f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor in top-right corner clamps both axes`() {
        val result = solve(Rect(270f, 5f, 295f, 30f))
        assertEquals(Rect(180f, 20f, 280f, 170f), result.rect)
        assertOrigin(Offset(1.025f, -0.01666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor in bottom-left corner flips and clamps both axes`() {
        val result = solve(Rect(5f, 560f, 35f, 590f))
        assertEquals(Rect(20f, 430f, 120f, 580f), result.rect)
        assertOrigin(Offset(0f, 0.96666667f), result.transformOrigin)
        assertTrue(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor in bottom-right corner flips and clamps both axes`() {
        val result = solve(Rect(260f, 560f, 290f, 590f))
        assertEquals(Rect(180f, 430f, 280f, 580f), result.rect)
        assertOrigin(Offset(0.95f, 0.96666667f), result.transformOrigin)
        assertTrue(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor larger than the panel pushes the transform origin outside 0 to 1`() {
        val result = solve(Rect(-50f, -50f, 350f, 650f))
        assertEquals(Rect(20f, 20f, 120f, 170f), result.rect)
        assertOrigin(Offset(1.3f, 1.86666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `anchor partly off-screen still clamps rather than centering`() {
        val result = solve(Rect(-30f, 200f, 20f, 250f))
        assertEquals(Rect(20f, 200f, 120f, 350f), result.rect)
        assertOrigin(Offset(-0.25f, 0.16666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `absent anchor centers in the window`() {
        val result = solve(null)
        assertEquals(Rect(100f, 225f, 200f, 375f), result.rect)
        assertOrigin(Offset(0.5f, 0.5f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertTrue(result.centered)
    }

    @Test
    fun `anchor entirely off-screen centers same as an absent anchor`() {
        val result = solve(Rect(-200f, -200f, -100f, -100f))
        assertEquals(Rect(100f, 225f, 200f, 375f), result.rect)
        assertOrigin(Offset(0.5f, 0.5f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertTrue(result.centered)
    }

    @Test
    fun `window narrower than the panel's minimum width centers that axis only`() {
        val result =
            AnchoredPlacement.solve(
                anchor = Rect(10f, 200f, 40f, 250f),
                contentSize = contentSize,
                windowSize = Size(100f, 600f),
                margin = margin,
            )
        assertEquals(Rect(0f, 200f, 100f, 350f), result.rect)
        assertOrigin(Offset(0.25f, 0.16666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }

    @Test
    fun `window shorter than the panel's minimum height centers vertically and rejects the flip`() {
        val result =
            AnchoredPlacement.solve(
                anchor = Rect(100f, 30f, 150f, 60f),
                contentSize = contentSize,
                windowSize = Size(300f, 100f),
                margin = margin,
            )
        assertEquals(Rect(100f, -25f, 200f, 125f), result.rect)
        assertOrigin(Offset(0.25f, 0.46666667f), result.transformOrigin)
        assertFalse(result.flippedVertically)
        assertFalse(result.centered)
    }
}
