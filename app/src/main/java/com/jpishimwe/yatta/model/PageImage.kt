package com.jpishimwe.yatta.model

import androidx.compose.ui.unit.IntSize
import me.saket.telephoto.subsamplingimage.SubSamplingImageSource

/**
 * The seam between the reader engine and telephoto. Carries a telephoto-ready **subsampling source**
 * (consumed lazily and tile-decoded — never a whole-page [android.graphics.Bitmap], which would
 * defeat tiling) plus the metadata the UI needs to lay out before pixels arrive.
 *
 * @param index zero-based page index within the comic.
 * @param source telephoto source — file-backed for ZIP/folder/PDF-capped, or a custom PDF tile source.
 * @param intrinsicSize display-oriented page size in px (already swapped when
 *   [ExifOrientation.swapsDimensions] is true) if known cheaply (for fit/aspect before decode);
 *   else `null`.
 * @param orientation EXIF orientation read from the source file (see [ExifOrientation]).
 *   Telephoto's file-backed [SubSamplingImageSource] reads and applies EXIF automatically at tile
 *   decode/draw time, so display surfaces must not re-apply it.
 */
data class PageImage(
    val index: Int,
    val source: SubSamplingImageSource,
    val intrinsicSize: IntSize? = null,
    val orientation: ExifOrientation = ExifOrientation.Normal,
)
