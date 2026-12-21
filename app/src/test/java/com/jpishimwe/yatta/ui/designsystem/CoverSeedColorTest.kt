package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.graphics.Color
import com.jpishimwe.yatta.ui.theme.OnCanvas
import com.jpishimwe.yatta.ui.theme.YattaAccent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Guards the design-language §2 contrast guardrail across both the ink path ([clampSeed]) and the
 * fill path ([clampSeedFill] + [onSeedColor]), plus their pure-Kotlin color helpers
 * ([contrastRatio], [toHsl], [hslToColor]). Every helper in `CoverSeedColor.kt` is pure Kotlin
 * rather than routing through `ColorUtils` → `android.graphics.Color`, which this module stubs to
 * return 0 under `unitTests.isReturnDefaultValues = true`.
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

    @Test
    fun `clampSeed de-neons a high-contrast seed on black and clears WCAG AA`() {
        // Pure neon green (sat 1.0, light 0.5) clamps saturation to 0.85 and clears 4.5:1.
        val clamped = clampSeed(Color(0xFF00FF00), onColor = Color.Black)
        val hsl = clamped.toHsl()

        assertTrue(hsl[1] in 0.35f..0.851f, "saturation ${hsl[1]} outside the band")
        assertTrue(hsl[2] in 0.40f..0.751f, "lightness ${hsl[2]} outside the band")
        assertTrue(
            contrastRatio(clamped, Color.Black) >= 4.5f,
            "clamped seed must clear 4.5:1 against Color.Black",
        )
        assertEquals(clampSeedFill(Color(0xFF00FF00)), clamped)
    }

    @Test
    fun `clampSeed falls back to YattaAccent when clamped seed fails contrast against onColor`() {
        // Deep blue stays low-luminance (~1.82:1 vs black) even at the 0.40 lightness floor,
        // while YattaAccent clears 4.5:1 (~7.41:1) against Color.Black.
        val deepBlue = Color(0xFF000080)
        assertTrue(contrastRatio(clampSeedFill(deepBlue), Color.Black) < 4.5f)
        assertTrue(contrastRatio(YattaAccent, Color.Black) >= 4.5f)

        assertEquals(YattaAccent, clampSeed(deepBlue, onColor = Color.Black))
    }

    @Test
    fun `clampSeed falls back to OnCanvas when both clamped seed and YattaAccent fail contrast`() {
        // Against Color.DarkGray (#444444), both the clamped deep-blue seed (~1.31:1) and
        // YattaAccent (~3.44:1) fall short of 4.5:1, so clampSeed resolves to OnCanvas (~8.77:1).
        val deepBlue = Color(0xFF000080)
        val onColor = Color.DarkGray
        assertTrue(contrastRatio(clampSeedFill(deepBlue), onColor) < 4.5f)
        assertTrue(contrastRatio(YattaAccent, onColor) < 4.5f)
        assertTrue(contrastRatio(OnCanvas, onColor) >= 4.5f)

        assertEquals(OnCanvas, clampSeed(deepBlue, onColor = onColor))
    }
}
