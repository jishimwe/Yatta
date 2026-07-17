package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/**
 * Returns a seed [Color] extracted from the cover thumbnail at [coverPath], or the theme primary
 * while loading or if extraction fails. Backed by [CoverPaletteCache] so each path is analyzed
 * at most once per process.
 *
 * Seeds synchronously from [CoverPaletteCache.peek] so a warm cover (already analyzed once this
 * process — returning to the library, paging the hero) is correct on the very first frame rather
 * than snapping from the theme primary once the async extraction lands (motion-grounding §4). The
 * async path still runs for cold covers, and any change in the target — cold arrival or a hero
 * page change — settles via [Motion.effectsColor] instead of a hard cut, so glow/dots/CTA slide
 * through color space together.
 */
@Composable
fun rememberCoverSeedColor(
    coverPath: String?,
    paletteCache: CoverPaletteCache,
): Color {
    val fallback = MaterialTheme.colorScheme.primary
    var target by
        remember(coverPath) {
            mutableStateOf(coverPath?.let(paletteCache::peek) ?: fallback)
        }

    LaunchedEffect(coverPath, paletteCache) {
        if (coverPath != null) {
            val extracted = paletteCache.seedColorFor(coverPath)
            if (extracted != null) target = extracted
        }
    }

    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = Motion.effectsColor,
        label = "coverSeedColor",
    )
    return animated
}

/**
 * Clamps a seed for use as **ink** — a colored mark (text, chip, dot, progress fill) drawn *on* the
 * [onColor] background. Rejects neon/muddy tones, then guarantees ≥4.5:1 against [onColor], falling
 * back to the accent and finally to near-white.
 *
 * **Only valid when the seed is the foreground.** For a seed used as a *fill that bears text* (the
 * hero CTA), use [clampSeedFill] + [onSeedColor] instead: this function's fallback chain resolves to
 * near-white `#F2F3F5`, which as a fill under a white label is invisible. See [clampSeedFill].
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

/**
 * Clamps a seed for use as a **fill** — the hero's Resume CTA, where the seed is the background and
 * a label is drawn on top. De-neons into the same tasteful band as [clampSeed] (§2) but deliberately
 * has **no contrast fallback**, because a fill has no fixed on-color to test against: legibility is
 * instead guaranteed by pairing this with [onSeedColor], which can never fail.
 *
 * This split exists because §2's stated fill rule ("enforce ≥4.5:1 against its on-color; if it
 * fails, fall back to `accent` or `onCanvas`") is unsatisfiable for a white label: the accent is
 * only 2.84:1 against white, so the chain resolves to `onCanvas` `#F2F3F5` — a near-white button
 * under white text. Choosing the label from the fill is both correct and strictly stronger.
 */
fun clampSeedFill(color: Color): Color {
    val hsl = color.toHsl()
    return hslToColor(
        hue = hsl[0],
        saturation = hsl[1].coerceIn(0.35f, 0.85f),
        lightness = hsl[2].coerceIn(0.40f, 0.75f),
    )
}

/**
 * The label color to draw on [fill] — black or white, whichever contrasts more.
 *
 * **Provably ≥4.58:1 for any opaque [fill].** Contrast against black rises with the fill's luminance
 * while contrast against white falls; the two curves cross at 4.58:1, so taking the better of the
 * two can never drop below that. Picking the label this way therefore always clears WCAG AA, which
 * pinning a fixed white label does not — on a pastel seed that lands near 1.4:1.
 */
fun onSeedColor(fill: Color): Color =
    if (contrastRatio(Color.Black, fill) >= contrastRatio(Color.White, fill)) {
        Color.Black
    } else {
        Color.White
    }

/**
 * WCAG relative-contrast ratio between two opaque colors, in `[1, 21]`. Symmetric.
 *
 * Pure Kotlin on [androidx.compose.ui.graphics.luminance] rather than `ColorUtils.calculateContrast`
 * so it is meaningfully unit-testable: `ColorUtils` reaches into `android.graphics.Color`, and this
 * module sets `unitTests.isReturnDefaultValues = true`, so under test those calls would silently
 * return 0 and every assertion would pass against garbage.
 */
internal fun contrastRatio(
    a: Color,
    b: Color,
): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

/** Pure-Kotlin sRGB → HSL, returning `[hue 0..1, saturation 0..1, lightness 0..1]`. */
internal fun Color.toHsl(): FloatArray {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val lightness = (max + min) / 2f
    val delta = max - min

    if (delta < 1e-4f) return floatArrayOf(0f, 0f, lightness)

    val saturation =
        if (lightness > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val hue =
        when (max) {
            red -> (green - blue) / delta + if (green < blue) 6f else 0f
            green -> (blue - red) / delta + 2f
            else -> (red - green) / delta + 4f
        } / 6f

    return floatArrayOf(hue, saturation, lightness)
}

/** Pure-Kotlin HSL → sRGB, the inverse of [toHsl]. */
internal fun hslToColor(
    hue: Float,
    saturation: Float,
    lightness: Float,
): Color {
    if (saturation < 1e-4f) return Color(lightness, lightness, lightness)

    val q =
        if (lightness <
            0.5f
        ) {
            lightness * (1f + saturation)
        } else {
            lightness + saturation - lightness * saturation
        }
    val p = 2f * lightness - q

    fun channel(offset: Float): Float {
        var t = hue + offset
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }

    return Color(channel(1f / 3f), channel(0f), channel(-1f / 3f))
}
