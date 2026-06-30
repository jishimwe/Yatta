package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/**
 * Returns a seed [Color] extracted from the cover thumbnail at [coverPath], or the theme primary
 * while loading or if extraction fails. Backed by [CoverPaletteCache] so each path is analyzed
 * at most once per process.
 */
@Composable
fun rememberCoverSeedColor(
    coverPath: String?,
    paletteCache: CoverPaletteCache,
): Color {
    val fallback = MaterialTheme.colorScheme.primary
    var color by remember(coverPath) { mutableStateOf(fallback) }

    LaunchedEffect(coverPath, paletteCache) {
        if (coverPath != null) {
            val extracted = paletteCache.seedColorFor(coverPath)
            if (extracted != null) color = extracted
        }
    }

    return color
}

/**
 * Tastefully clamps the seed color's HSL parameters to reject neon or muddy tones,
 * and ensures a minimum contrast ratio of 4.5:1 against the [onColor] background.
 */
fun clampSeed(
    color: Color,
    onColor: Color = Color.Black,
): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)

    // Clamp saturation/lightness into a tasteful band (no neon, no mud)
    hsl[1] = hsl[1].coerceIn(0.35f, 0.85f)
    hsl[2] = hsl[2].coerceIn(0.40f, 0.75f)

    val adjustedInt = ColorUtils.HSLToColor(hsl)
    val contrast = ColorUtils.calculateContrast(adjustedInt, onColor.toArgb())
    if (contrast >= 4.5) {
        return Color(adjustedInt)
    }

    // Fall back to brand accent (#FF6B35) if contrast >= 4.5:1 on onColor, otherwise onCanvas (#F2F3F5)
    val accentInt = android.graphics.Color.parseColor("#FF6B35")
    if (ColorUtils.calculateContrast(accentInt, onColor.toArgb()) >= 4.5) {
        return Color(accentInt)
    }

    return Color(0xFFF2F3F5)
}
