package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.model.CropBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val WHITE = 0xFFFFFFFF.toInt()
private const val BLACK = 0xFF000000.toInt()
private const val INK = 0xFF404040.toInt()
private const val DELTA = 1e-3f

/**
 * Builds a [width] x [height] page filled with [background], with [content] painted into the
 * inclusive rectangle `(l, t)..(r, b)`.
 */
private fun page(
    width: Int,
    height: Int,
    background: Int = WHITE,
    content: Int = INK,
    l: Int = -1,
    t: Int = -1,
    r: Int = -1,
    b: Int = -1,
): IntArray {
    val pixels = IntArray(width * height) { background }
    if (l >= 0) {
        for (y in t..b) {
            for (x in l..r) {
                pixels[y * width + x] = content
            }
        }
    }
    return pixels
}

class CropBoundsAnalyzerTest {
    @Test
    fun `a centred block on white finds the block's bounds`() {
        // 100x100 page, content spanning x 20..79 and y 10..89.
        val pixels = page(100, 100, l = 20, t = 10, r = 79, b = 89)

        val bounds = analyzeCropBounds(pixels, 100, 100)

        assertEquals(0.20f, bounds.left, DELTA)
        assertEquals(0.10f, bounds.top, DELTA)
        assertEquals(0.80f, bounds.right, DELTA)
        assertEquals(0.90f, bounds.bottom, DELTA)
    }

    @Test
    fun `black margins are trimmed as readily as white ones`() {
        // Scanner lids left open produce black borders instead of white; both are margin.
        val pixels = page(100, 100, background = BLACK, l = 25, t = 25, r = 74, b = 74)

        val bounds = analyzeCropBounds(pixels, 100, 100)

        assertEquals(0.25f, bounds.left, DELTA)
        assertEquals(0.75f, bounds.right, DELTA)
    }

    @Test
    fun `a page with no margins crops to nothing`() {
        val pixels = page(50, 50, l = 0, t = 0, r = 49, b = 49)

        assertEquals(CropBounds.Full, analyzeCropBounds(pixels, 50, 50))
    }

    @Test
    fun `an all-white page falls back to the full page`() {
        // No content anywhere. Cropping to an empty box would be both wrong and unrepresentable.
        assertEquals(CropBounds.Full, analyzeCropBounds(page(40, 40), 40, 40))
    }

    @Test
    fun `an all-black page falls back to the full page`() {
        assertEquals(CropBounds.Full, analyzeCropBounds(page(40, 40, background = BLACK), 40, 40))
    }

    @Test
    fun `a speck of dust in the margin does not anchor the crop`() {
        // The tolerance's whole reason for existing: one stray dark pixel out in the white margin
        // would otherwise drag the box out to the page edge and silently disable auto-crop.
        //
        // The block is deliberately 55x55 (30% of the page), not something smaller: a smaller one
        // trips MIN_KEPT_AREA and returns Full, which *looks* like the dust won when it didn't.
        val pixels = page(100, 100, l = 25, t = 25, r = 79, b = 79)
        pixels[2 * 100 + 2] = INK

        val bounds = analyzeCropBounds(pixels, 100, 100)

        assertEquals(0.25f, bounds.left, DELTA, "dust at (2,2) pulled the left edge out")
        assertEquals(0.25f, bounds.top, DELTA, "dust at (2,2) pulled the top edge out")
    }

    @Test
    fun `a crop that would keep too little of the page is rejected`() {
        // A lone small mark on an otherwise blank page: technically a content box, but blowing it
        // up to fill the screen reads as a bug, so the analyser declines.
        val pixels = page(100, 100, l = 48, t = 48, r = 51, b = 51)

        assertEquals(CropBounds.Full, analyzeCropBounds(pixels, 100, 100))
    }

    @Test
    fun `a malformed buffer falls back to the full page`() {
        assertEquals(CropBounds.Full, analyzeCropBounds(IntArray(0), 0, 0))
        assertEquals(CropBounds.Full, analyzeCropBounds(IntArray(10), 100, 100))
    }

    @Test
    fun `bounds are always a valid CropBounds`() {
        // CropBounds' own init{} rejects inverted or out-of-range boxes, so this asserts the
        // analyser can never construct one — an off-by-one on the inclusive/exclusive edges would
        // throw here rather than reaching the reader.
        val pixels = page(64, 96, l = 0, t = 0, r = 40, b = 90)

        val bounds = analyzeCropBounds(pixels, 64, 96)

        assertTrue(bounds.left in 0f..1f && bounds.right in 0f..1f)
        assertTrue(bounds.right > bounds.left && bounds.bottom > bounds.top)
    }
}
