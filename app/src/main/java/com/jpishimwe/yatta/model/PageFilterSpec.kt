package com.jpishimwe.yatta.model

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * A reader page filter: colour-matrix adjustments plus two spatial effects. Persisted per-comic and
 * globally via `FilterSettingsStore`; applied through [toColorFilter] (colour) and
 * `PageFilterSpec.needsRenderEffect`/`ui.reader.PageFilterEffects` (denoise/sharpen).
 *
 * [None] is the identity spec: every colour field at its neutral value and no spatial effect, so
 * [toColorFilter] returns `null` and no `graphicsLayer` is ever attached for it — unfiltered reading
 * stays byte-identical to the pre-5b path.
 */
data class PageFilterSpec(
    /** Forces full desaturation (Rec.709 weights), overriding [saturation]. */
    val grayscale: Boolean = false,
    /** Forces full desaturation, then applies a warm tint on top. Overrides [saturation] like
     * [grayscale] does — sepia only makes sense over an already-desaturated image. */
    val sepia: Boolean = false,
    /** `-1` (black) .. `1` (white), `0` = identity. Offsets RGB by `brightness * 255`. */
    val brightness: Float = 0f,
    /** `-1` (flat mid-grey) .. `1` (max contrast), `0` = identity. Scales RGB about the mid-grey
     * pivot (127.5). */
    val contrast: Float = 0f,
    /** `-1` (fully desaturated) .. `1` (oversaturated), `0` = identity. Ignored when [grayscale] or
     * [sepia] is set. */
    val saturation: Float = 0f,
    /** `0` (off) .. `1` (max blur radius). Gaussian blur, applied via a `graphicsLayer`
     * [androidx.compose.ui.graphics.RenderEffect] — never through the colour matrix. */
    val denoise: Float = 0f,
    /** AGSL unsharp-mask, applied via the same `graphicsLayer` as [denoise], chained after it. */
    val sharpen: Boolean = false,
    /**
     * Trims the page's white/black scanner margins. Unlike every other field here this one is *not*
     * a draw-time effect: it resolves to a [CropBounds] per page
     * ([com.jpishimwe.yatta.reader.decode.analyzeCropBounds]) which telephoto consumes as a
     * `ContentScale`/`Alignment` pair, so the trimmed page is tile-decoded at the cropped
     * resolution rather than magnified after the fact. It therefore leaves [toColorFilter] and
     * `needsRenderEffect` alone.
     */
    val autoCrop: Boolean = false,
) {
    companion object {
        /** The identity spec — see the class KDoc. */
        val None = PageFilterSpec()
    }
}

/** [PageFilterSpec.toString], except [PageFilterSpec.None] — formatted as `"None"` rather than its
 * own ~130-char all-defaults `toString()` — used by the user-report context block
 * (crash-visibility-plan task 15, #41): pure noise on an unfiltered comic, and it eats into the
 * GitHub `ACTION_VIEW` URL's ~8 KB ceiling (task 18's length guard). */
fun PageFilterSpec.toReportString(): String =
    if (this ==
        PageFilterSpec.None
    ) {
        "None"
    } else {
        toString()
    }

/** True when [PageFilterSpec] needs a `graphicsLayer` `RenderEffect` (denoise and/or sharpen).
 * Colour-matrix filters never need this — they go through telephoto's own `colorFilter` parameter,
 * applied per tile with no offscreen compositing. */
fun PageFilterSpec.needsRenderEffect(): Boolean = denoise > 0f || sharpen

/**
 * True when the spatial `RenderEffect` should be active right now: denoise/sharpen is enabled
 * AND the reader is settled ([isScrolling] is false). Dropping the full-bleed offscreen buffer
 * during scroll/fling prevents 120 Hz frame drops on high-res tablets (#80).
 */
fun PageFilterSpec.shouldApplyRenderEffect(isScrolling: Boolean): Boolean =
    !isScrolling && needsRenderEffect()

/**
 * The pure colour half of [PageFilterSpec]: composes saturation/grayscale, sepia, contrast and
 * brightness into one [ColorMatrix], in that order. Returns `null` for [PageFilterSpec.None] so the
 * unfiltered path never attaches a [ColorFilter] at all.
 *
 * Composition order note: [ColorMatrix.timesAssign] right-multiplies (`this = this * other`), and
 * `(A * B) applied to a color` means `B` is applied first, then `A`. To end up with the visual
 * pipeline saturation → sepia → contrast → brightness, the matrix is built by chaining
 * `timesAssign` in the *reverse* order (brightness, then contrast, then the tone step, then
 * saturation) starting from identity — each step right-multiplies the ones already applied, so the
 * final matrix is exactly `Mbrightness * Mcontrast * Mtone * Msaturation`.
 */
fun PageFilterSpec.toColorFilter(): ColorFilter? =
    toColorMatrixOrNull()?.let(ColorFilter::colorMatrix)

/** The composed [ColorMatrix] behind [toColorFilter], exposed separately (internal) so unit tests
 * can assert on the matrix's actual values instead of reaching into an opaque [ColorFilter]. */
internal fun PageFilterSpec.toColorMatrixOrNull(): ColorMatrix? {
    if (this == PageFilterSpec.None) return null

    val matrix = ColorMatrix()
    matrix.timesAssign(brightnessMatrix(brightness))
    matrix.timesAssign(contrastMatrix(contrast))
    matrix.timesAssign(toneMatrix(sepia))
    matrix.timesAssign(saturationMatrix(saturation, grayscale, sepia))
    return matrix
}

/** Rec.709 luma weights (0.213 / 0.715 / 0.072) — [ColorMatrix.setToSaturation]'s own weights, not
 * the older 0.299/0.587/0.114 set. [grayscale] and [sepia] both force full desaturation (`sat = 0`),
 * overriding [saturation] — sepia's warm tint only makes sense over a desaturated base. */
private fun saturationMatrix(
    saturation: Float,
    grayscale: Boolean,
    sepia: Boolean,
): ColorMatrix {
    val matrix = ColorMatrix()
    val sat = if (grayscale || sepia) 0f else 1f + saturation
    matrix.setToSaturation(sat)
    return matrix
}

/** The warm tint applied over an already-grayscaled image for [PageFilterSpec.sepia]. Identity
 * (a no-op scale) when [sepia] is false. */
private fun toneMatrix(sepia: Boolean): ColorMatrix {
    val matrix = ColorMatrix()
    if (sepia) {
        matrix.setToScale(SEPIA_RED_SCALE, SEPIA_GREEN_SCALE, SEPIA_BLUE_SCALE, 1f)
    }
    return matrix
}

/** Scales RGB by `k = 1 + contrast` about the mid-grey pivot (127.5 in 0–255 space) — the offset
 * `(1 - k) * 127.5` keeps mid-grey fixed so contrast never shifts overall brightness. */
private fun contrastMatrix(contrast: Float): ColorMatrix {
    val matrix = ColorMatrix()
    val k = 1f + contrast
    val offset = (1f - k) * MID_GREY
    matrix[0, 0] = k
    matrix[0, 4] = offset
    matrix[1, 1] = k
    matrix[1, 4] = offset
    matrix[2, 2] = k
    matrix[2, 4] = offset
    return matrix
}

/** Offsets RGB by `brightness * 255` — [ColorMatrix]'s fifth column is a 0–255 offset, not 0–1. */
private fun brightnessMatrix(brightness: Float): ColorMatrix {
    val matrix = ColorMatrix()
    val offset = brightness * 255f
    matrix[0, 4] = offset
    matrix[1, 4] = offset
    matrix[2, 4] = offset
    return matrix
}

private const val MID_GREY = 127.5f
private const val SEPIA_RED_SCALE = 1.07f
private const val SEPIA_GREEN_SCALE = 0.94f
private const val SEPIA_BLUE_SCALE = 0.82f
