package com.jpishimwe.yatta.model

/**
 * EXIF orientation of a page, applied as a render-time display transform — **not** baked into the
 * cached file. telephoto's tiling path (`BitmapRegionDecoder`) does not auto-orient tiles, so the
 * orientation is carried on [PageImage] and applied by the display surface.
 */
enum class ExifOrientation(
    val exifValue: Int,
) {
    Normal(1),
    FlipHorizontal(2),
    Rotate180(3),
    FlipVertical(4),
    Transpose(5),
    Rotate90(6),
    Transverse(7),
    Rotate270(8),
    ;

    /** True when the transform swaps width and height (90°/270° rotations and the transposes). */
    val swapsDimensions: Boolean
        get() = this == Rotate90 || this == Rotate270 || this == Transpose || this == Transverse

    companion object {
        fun fromExifValue(value: Int): ExifOrientation =
            entries.firstOrNull { it.exifValue == value } ?: Normal
    }
}
