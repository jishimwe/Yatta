package com.jpishimwe.yatta.model

import androidx.compose.ui.graphics.ColorMatrix
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val DELTA = 1e-4f

class PageFilterSpecTest {
    @Test
    fun `identity spec has no color filter`() {
        assertNull(PageFilterSpec.None.toColorFilter())
        assertNull(PageFilterSpec().toColorFilter())
    }

    @Test
    fun `a spec equal to None returns no color filter even when constructed explicitly`() {
        val explicit =
            PageFilterSpec(
                grayscale = false,
                sepia = false,
                brightness = 0f,
                contrast = 0f,
                saturation = 0f,
                denoise = 0f,
                sharpen = false,
            )
        assertNull(explicit.toColorFilter())
    }

    @Test
    fun `grayscale hits Rec709 luma weights`() {
        val expected = ColorMatrix().apply { setToSaturation(0f) }
        val actual = PageFilterSpec(grayscale = true).toColorMatrixOrNull()

        assertArrayEquals(expected.values, actual!!.values, DELTA)
        // Spelled out so a regression in setToSaturation's own weights still fails this test.
        assertEquals(0.213f, actual[0, 0], DELTA)
        assertEquals(0.715f, actual[0, 1], DELTA)
        assertEquals(0.072f, actual[0, 2], DELTA)
    }

    @Test
    fun `saturation of negative one is identical to grayscale`() {
        val viaSaturation = PageFilterSpec(saturation = -1f).toColorMatrixOrNull()
        val viaGrayscale = PageFilterSpec(grayscale = true).toColorMatrixOrNull()

        assertArrayEquals(viaGrayscale!!.values, viaSaturation!!.values, DELTA)
    }

    @Test
    fun `saturation zero is identity`() {
        val matrix = PageFilterSpec(saturation = 0f).toColorMatrixOrNull()
        assertNull(matrix) // saturation = 0 is the default, i.e. still PageFilterSpec.None
    }

    @Test
    fun `brightness plus one offsets toward white`() {
        val matrix = PageFilterSpec(brightness = 1f).toColorMatrixOrNull()!!
        assertEquals(255f, matrix[0, 4], DELTA)
        assertEquals(255f, matrix[1, 4], DELTA)
        assertEquals(255f, matrix[2, 4], DELTA)
        // Scale is untouched — brightness is a pure offset.
        assertEquals(1f, matrix[0, 0], DELTA)
    }

    @Test
    fun `brightness minus one offsets toward black`() {
        val matrix = PageFilterSpec(brightness = -1f).toColorMatrixOrNull()!!
        assertEquals(-255f, matrix[0, 4], DELTA)
        assertEquals(-255f, matrix[1, 4], DELTA)
        assertEquals(-255f, matrix[2, 4], DELTA)
    }

    @Test
    fun `contrast pivots about mid-grey`() {
        val matrix = PageFilterSpec(contrast = 0.5f).toColorMatrixOrNull()!!
        val expectedScale = 1.5f
        val expectedOffset = (1f - expectedScale) * 127.5f

        assertEquals(expectedScale, matrix[0, 0], DELTA)
        assertEquals(expectedScale, matrix[1, 1], DELTA)
        assertEquals(expectedScale, matrix[2, 2], DELTA)
        assertEquals(expectedOffset, matrix[0, 4], DELTA)

        // Applying the matrix to mid-grey (127.5, 127.5, 127.5) must return mid-grey unchanged.
        val midGrey = 127.5f
        assertEquals(midGrey, expectedScale * midGrey + expectedOffset, DELTA)
    }

    @Test
    fun `sepia tint is warmer in red than blue`() {
        val matrix = PageFilterSpec(sepia = true).toColorMatrixOrNull()!!
        // Every row shares the same grayscale mixing weights (sepia forces desaturation first), so
        // comparing one column across rows 0/1/2 isolates the tint's per-channel scale: a warm cast
        // means the red row outweighs green, which outweighs blue.
        assertTrue(matrix[0, 0] > matrix[1, 0])
        assertTrue(matrix[1, 0] > matrix[2, 0])
    }

    @Test
    fun `sepia forces full desaturation regardless of the saturation field`() {
        val withSaturation = PageFilterSpec(sepia = true, saturation = 1f).toColorMatrixOrNull()
        val withoutSaturation = PageFilterSpec(sepia = true).toColorMatrixOrNull()

        assertArrayEquals(withoutSaturation!!.values, withSaturation!!.values, DELTA)
    }

    @Test
    fun `needsRenderEffect is false for color-only specs`() {
        assertFalse(PageFilterSpec.None.needsRenderEffect())
        assertFalse(PageFilterSpec(grayscale = true, brightness = 0.5f).needsRenderEffect())
    }

    @Test
    fun `needsRenderEffect is true when denoise or sharpen is on`() {
        assertTrue(PageFilterSpec(denoise = 0.1f).needsRenderEffect())
        assertTrue(PageFilterSpec(sharpen = true).needsRenderEffect())
    }

    @Test
    fun `shouldApplyRenderEffect matches needsRenderEffect when settled`() {
        assertFalse(PageFilterSpec.None.shouldApplyRenderEffect(isScrolling = false))
        assertFalse(
            PageFilterSpec(grayscale = true, brightness = 0.5f)
                .shouldApplyRenderEffect(isScrolling = false),
        )
        assertTrue(PageFilterSpec(denoise = 0.5f).shouldApplyRenderEffect(isScrolling = false))
        assertTrue(PageFilterSpec(sharpen = true).shouldApplyRenderEffect(isScrolling = false))
        assertTrue(
            PageFilterSpec(denoise = 0.5f, sharpen = true)
                .shouldApplyRenderEffect(isScrolling = false),
        )
    }

    @Test
    fun `shouldApplyRenderEffect is false while scrolling even with spatial filters on`() {
        assertFalse(PageFilterSpec(denoise = 0.75f).shouldApplyRenderEffect(isScrolling = true))
        assertFalse(PageFilterSpec(sharpen = true).shouldApplyRenderEffect(isScrolling = true))
        assertFalse(
            PageFilterSpec(denoise = 0.75f, sharpen = true)
                .shouldApplyRenderEffect(isScrolling = true),
        )
    }
}
