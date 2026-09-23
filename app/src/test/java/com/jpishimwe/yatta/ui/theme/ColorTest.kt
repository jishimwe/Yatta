package com.jpishimwe.yatta.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Guards #101: system high contrast must re-derive from the brand accent (orange), not the leftover
 * blue ramp, and must keep AAA (>=7:1) contrast for its primary family. Pure-Kotlin `luminance()` and
 * manual sRGB→hue math only — no `android.graphics.Color`/`ColorUtils` calls, so this runs on the JVM
 * without Robolectric (this module stubs those to return 0 under `unitTests.isReturnDefaultValues`,
 * see `CoverSeedColorTest`).
 */
class ColorTest {
    private fun contrastRatio(
        a: Color,
        b: Color,
    ): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return if (la > lb) la / lb else lb / la
    }

    /** sRGB → hue in degrees `[0, 360)`. Red/orange sits near 0-60; blue sits near 210-250. */
    private fun hueDegrees(color: Color): Float {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        if (delta < 1e-4f) return 0f
        val rawHue =
            when (max) {
                r -> ((g - b) / delta).mod(6f)
                g -> (b - r) / delta + 2f
                else -> (r - g) / delta + 4f
            } * 60f
        return if (rawHue < 0f) rawHue + 360f else rawHue
    }

    @Test
    fun `dark high-contrast primary is orange-hued, not blue`() {
        val hue = hueDegrees(DarkHighContrastColorScheme.primary)
        assertTrue(
            hue in 0f..60f,
            "expected an orange/red-orange hue (0-60 degrees) for the brand accent, got $hue degrees",
        )
    }

    @Test
    fun `dark high-contrast primary family clears AAA against background`() {
        val background = DarkHighContrastColorScheme.background
        val primaryRatio = contrastRatio(DarkHighContrastColorScheme.primary, background)
        val primaryContainerRatio =
            contrastRatio(DarkHighContrastColorScheme.primaryContainer, background)

        assertTrue(
            primaryRatio >= 7f,
            "primary must clear AAA (7:1) against background, was $primaryRatio",
        )
        assertTrue(
            primaryContainerRatio >= 7f,
            "primaryContainer must clear AAA (7:1) against background, was $primaryContainerRatio",
        )
    }

    @Test
    fun `dark high-contrast onPrimary family clears AAA against its own fill`() {
        val onPrimaryRatio =
            contrastRatio(
                DarkHighContrastColorScheme.onPrimary,
                DarkHighContrastColorScheme.primary,
            )
        val onPrimaryContainerRatio =
            contrastRatio(
                DarkHighContrastColorScheme.onPrimaryContainer,
                DarkHighContrastColorScheme.primaryContainer,
            )

        assertTrue(
            onPrimaryRatio >= 7f,
            "onPrimary must clear AAA (7:1) against primary, was $onPrimaryRatio",
        )
        assertTrue(
            onPrimaryContainerRatio >= 7f,
            "onPrimaryContainer must clear AAA (7:1) against primaryContainer, was $onPrimaryContainerRatio",
        )
    }
}
