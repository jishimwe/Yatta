package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.jpishimwe.yatta.model.CropBounds
import kotlin.math.roundToInt

// Auto-crop expressed as a (ContentScale, Alignment) pair rather than a viewport transform.
//
// Why not the obvious route: telephoto exposes no crop API on SubSamplingImage or
// SubSamplingImageSource, so the tempting fix is to wrap the page in
// `graphicsLayer { scaleX = 1/cropWidth; ... }`. That magnifies tiles telephoto has *already*
// decoded at the un-cropped scale — a blurry page, which is the one thing the reader must never
// ship (CLAUDE.md: "never nearest-neighbor scale; fidelity is the product").
//
// Why this route works instead, verified against telephoto 0.19.0's sources:
//
//  1. RealZoomableState computes `baseZoomFactor = contentScale.computeScaleFactor(contentSize,
//     viewportSize)`. A ContentScale is free to return a factor that makes the content larger than
//     the viewport — telephoto supports exactly that today for `ContentScale.Crop` (its ZoomRange
//     even carries a note about the case).
//  2. `baseOffset` comes from `contentAlignment.align(scaledContentSize, viewportSize)`, and an
//     Alignment is likewise free to return an offset that places content outside the viewport.
//  3. SubSamplingImageState drives its tile grid from `zoomableState.contentTransformation`, whose
//     scale is baseZoom × userZoom. So a larger baseZoomFactor means a *smaller* sample size —
//     tiles decode at the cropped resolution. That is the whole point: sharp, not magnified.
//  4. telephoto clamps panning via `Rect.calculateTopLeftToOverlapWith`, which — when the content
//     is larger than the viewport — coerces the content to always cover it. A crop box satisfies
//     that invariant *by construction* (see CropTransformTest's clamp-range assertions), so the
//     clamp never fights the crop back to centre.

/**
 * A [ContentScale] that scales the page so [bounds] — not the whole page — fills the viewport.
 *
 * Delegates to [base] with the *crop box's* size as the source, so the wrapped scale's own
 * semantics carry over: wrapping [ContentScale.Fit] fits the crop box (letterboxing the short
 * axis), wrapping [ContentScale.Crop] fills it. The returned factor still applies to the whole
 * page, which therefore overflows the viewport — that overflow is the crop.
 */
class CroppedContentScale(
    private val bounds: CropBounds,
    private val base: ContentScale,
) : ContentScale {
    override fun computeScaleFactor(
        srcSize: Size,
        dstSize: Size,
    ): ScaleFactor =
        base.computeScaleFactor(
            srcSize = Size(srcSize.width * bounds.width, srcSize.height * bounds.height),
            dstSize = dstSize,
        )
}

/**
 * An [Alignment] that positions the page so [bounds] lands where [base] would have put the page.
 *
 * [align] receives the *scaled whole page* as `size`, so the crop box's size and offset inside it
 * are just `size × bounds`. Align the crop box first, then shift back by its offset within the
 * page — the page moves, the crop box lands.
 */
class CropAlignment(
    private val bounds: CropBounds,
    private val base: Alignment = Alignment.Center,
) : Alignment {
    override fun align(
        size: IntSize,
        space: IntSize,
        layoutDirection: LayoutDirection,
    ): IntOffset {
        val cropSize =
            IntSize(
                width = (size.width * bounds.width).roundToInt(),
                height = (size.height * bounds.height).roundToInt(),
            )
        val cropOffsetInPage =
            IntOffset(
                x = (size.width * bounds.left).roundToInt(),
                y = (size.height * bounds.top).roundToInt(),
            )
        return base.align(cropSize, space, layoutDirection) - cropOffsetInPage
    }
}
