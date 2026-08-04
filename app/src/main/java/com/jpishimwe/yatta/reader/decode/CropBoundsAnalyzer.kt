package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.model.CropBounds
import java.io.File

/** Width the page is downscaled to before analysis — margins need no detail. */
const val CROP_ANALYSIS_TARGET_PX = 128

/** Luminance at or above this reads as a white margin. */
private const val WHITE_THRESHOLD = 0.98f

/** Luminance at or below this reads as a black margin. */
private const val BLACK_THRESHOLD = 0.02f

/**
 * Fraction of a row/column that must be non-margin before it counts as content. Not zero: scans
 * carry dust, JPEG ringing along the page edge, and stray rebinding marks, and a single stray dark
 * pixel in the margin would otherwise anchor the crop to the full page and silently disable the
 * feature on exactly the scruffy scans it exists for.
 *
 * 2% is chosen against the real analysis width: at [CROP_ANALYSIS_TARGET_PX] = 128 it takes **3+**
 * pixels in a line to count, so dust and ringing are ignored while any genuine content — even a
 * hairline rule, which spans the row and so contributes ~128 — clears it by two orders of
 * magnitude. An earlier 0.5% floor was too weak to do anything: it worked out to 0.64 px, so a
 * single speck still passed, which is what `a speck of dust in the margin does not anchor the crop`
 * pins down.
 */
private const val CONTENT_TOLERANCE = 0.02f

/**
 * Reject crops that keep less than this fraction of the page. A near-blank page, or one with a
 * full-bleed dark panel, can produce a technically-correct but useless box; blowing that up to fill
 * the screen looks like a bug. Falling back to [CropBounds.Full] is always safe — it is what the
 * reader does today.
 */
private const val MIN_KEPT_AREA = 0.25f

/**
 * Finds the content box of a page: the tightest rectangle outside which everything is a white or
 * black margin.
 *
 * Deliberately takes raw ARGB [pixels] rather than a `Bitmap` so the analysis is pure and testable
 * on the JVM with no Robolectric and no device. The caller supplies an already-downscaled buffer
 * (see [cropBoundsOf]) — margin detection needs no detail, and a ~128 px scan is two orders of
 * magnitude less work than the full page.
 *
 * Returns [CropBounds.Full] whenever the answer would be untrustworthy: an empty buffer, a page
 * that is margin all the way through, or a box too small to be plausible.
 */
fun analyzeCropBounds(
    pixels: IntArray,
    width: Int,
    height: Int,
): CropBounds {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return CropBounds.Full

    val rowHasContent = BooleanArray(height)
    val colContentCount = IntArray(width)
    val minPerRow = width * CONTENT_TOLERANCE
    val minPerCol = height * CONTENT_TOLERANCE

    for (y in 0 until height) {
        var rowCount = 0
        val rowStart = y * width
        for (x in 0 until width) {
            if (!isMargin(pixels[rowStart + x])) {
                rowCount++
                colContentCount[x]++
            }
        }
        rowHasContent[y] = rowCount > minPerRow
    }

    val top = rowHasContent.indexOfFirst { it }
    if (top < 0) return CropBounds.Full
    val bottom = rowHasContent.indexOfLast { it }
    val left = colContentCount.indexOfFirst { it > minPerCol }
    if (left < 0) return CropBounds.Full
    val right = colContentCount.indexOfLast { it > minPerCol }

    // +1 on the far edges: indices are inclusive, bounds are exclusive.
    val bounds =
        CropBounds(
            left = left.toFloat() / width,
            top = top.toFloat() / height,
            right = (right + 1).toFloat() / width,
            bottom = (bottom + 1).toFloat() / height,
        )
    return if (bounds.width * bounds.height < MIN_KEPT_AREA) CropBounds.Full else bounds
}

/**
 * True for near-white and near-black pixels alike — scanner margins come in both, depending on
 * whether the platen lid was open. Uses the same Rec.709 luma weights as
 * [com.jpishimwe.yatta.model.PageFilterSpec]'s grayscale matrix, so "how bright is this" means one
 * thing across the filter pipeline.
 */
private fun isMargin(argb: Int): Boolean {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val luma = 0.213f * r + 0.715f * g + 0.072f * b
    return luma >= WHITE_THRESHOLD || luma <= BLACK_THRESHOLD
}

/**
 * Decodes [pageFile] small and runs [analyzeCropBounds] over it. The Android half of the analysis,
 * kept apart from the pure function above so the thresholds and the box maths stay unit-testable
 * without a device.
 *
 * Returns [CropBounds.Full] if the page cannot be decoded — auto-crop degrades to no crop, never to
 * an error.
 */
fun cropBoundsOf(pageFile: File): CropBounds {
    val bitmap = decodeScaledBitmap(pageFile, CROP_ANALYSIS_TARGET_PX) ?: return CropBounds.Full
    return try {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        analyzeCropBounds(pixels, width, height)
    } finally {
        bitmap.recycle()
    }
}
