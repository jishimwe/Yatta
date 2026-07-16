package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Guards the design-language §2 contrast guardrail. These exercise only the pure-Kotlin half of
 * `CoverSeedColor.kt` ([clampSeedFill] / [onSeedColor] / [contrastRatio]) — `clampSeed` itself
 * routes through `ColorUtils` → `android.graphics.Color`, which this module stubs to return 0 under
 * `unitTests.isReturnDefaultValues = true`, so asserting on it here would test garbage.
 */
class CoverSeedColorTest {
    /** The theoretical floor: the black/white contrast curves cross at 4.58:1. */
    private val guaranteedFloor = 4.58f

    @Test
    fun `onSeedColor clears WCAG AA for any fill across the hue and lightness space`() {
        var worst = Float.MAX_VALUE
        var worstFill = Color.Black

        for (hueStep in 0 until 36) {
            for (satStep in 0..10) {
                for (lightStep in 0..10) {
                    val fill =
                        hslToColor(
                            hue = hueStep / 36f,
                            saturation = satStep / 10f,
                            lightness = lightStep / 10f,
                        )
                    val ratio = contrastRatio(onSeedColor(fill), fill)
                    if (ratio < worst) {
                        worst = ratio
                        worstFill = fill
                    }
                }
            }
        }

        assertTrue(
            worst >= 4.5f,
            "onSeedColor must never fall below 4.5:1; worst was $worst on $worstFill",
        )
        // The floor is the crossover point, not merely "above 4.5" by luck.
        assertTrue(
            worst >= guaranteedFloor - 0.01f,
            "expected the 4.58:1 crossover floor, got $worst",
        )
    }

    @Test
    fun `onSeedColor picks white on dark fills and black on light fills`() {
        assertEquals(Color.White, onSeedColor(Color(0xFF1A1A1A)))
        assertEquals(Color.Black, onSeedColor(Color(0xFFF0F0F0)))
    }

    @Test
    fun `pastel seed under a pinned white label is the V5 bug, and onSeedColor fixes it`() {
        // A pastel cover seed — the exact shape of polish-10 V5.
        val pastel = Color(0xFFFFD9C7)
        val fill = clampSeedFill(pastel)

        val pinnedWhite = contrastRatio(Color.White, fill)
        assertTrue(
            pinnedWhite < 4.5f,
            "expected the old pinned-white label to fail, got $pinnedWhite",
        )

        val derived = contrastRatio(onSeedColor(fill), fill)
        assertTrue(derived >= 4.5f, "onSeedColor must rescue the pastel case, got $derived")
    }

    @Test
    fun `clampSeedFill de-neons into the tasteful band`() {
        // Pure neon green: saturation 1.0, lightness 0.5 -> saturation must come down to 0.85.
        val clamped = clampSeedFill(Color(0xFF00FF00))
        val hsl = clamped.toHsl()

        assertTrue(hsl[1] in 0.35f..0.851f, "saturation ${hsl[1]} outside the band")
        assertTrue(hsl[2] in 0.40f..0.751f, "lightness ${hsl[2]} outside the band")
    }

    @Test
    fun `clampSeedFill lifts a muddy near-black seed out of the floor`() {
        val clamped = clampSeedFill(Color(0xFF0A0A0A))
        val hsl = clamped.toHsl()

        assertTrue(
            hsl[2] >= 0.40f - 0.01f,
            "lightness ${hsl[2]} should be lifted to the band floor",
        )
    }

    @Test
    fun `toHsl and hslToColor round-trip`() {
        val original = Color(0xFF3F6DB5)
        val hsl = original.toHsl()
        val roundTripped = hslToColor(hsl[0], hsl[1], hsl[2])

        assertEquals(original.red, roundTripped.red, 0.01f)
        assertEquals(original.green, roundTripped.green, 0.01f)
        assertEquals(original.blue, roundTripped.blue, 0.01f)
    }

    @Test
    fun `contrastRatio is symmetric and spans the WCAG range`() {
        assertEquals(21f, contrastRatio(Color.Black, Color.White), 0.1f)
        assertEquals(
            contrastRatio(Color.Black, Color.White),
            contrastRatio(Color.White, Color.Black),
            0.001f,
        )
        assertEquals(1f, contrastRatio(Color.White, Color.White), 0.001f)
    }
}
