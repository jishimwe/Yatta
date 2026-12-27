package com.jpishimwe.yatta.model

/**
 * EXIF orientation of a page, matching the TIFF/EXIF 2.32 `Orientation` tag (0x0112).
 *
 * Telephoto's `FileImageSource` auto-orients tiled decode via `ExifInterface`, and `ImageDecoder`
 * auto-orients decoded bitmaps, so display surfaces must **not** re-apply this transform. The
 * pure-JVM [com.jpishimwe.yatta.reader.decode.ExifOrientationReader] extracts this enum for
 * oriented header sizing (`ImageHeaderReader.readOriented`, `PageResolution`,
 * `ComicSource.pageDimensions`) and for the legacy `BitmapFactory` fallback path in
 * `BitmapDownscaler`.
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

    /**
     * Clockwise rotation in degrees applied *after* [isFlippedHorizontally], matching
     * `androidx.exifinterface.media.ExifInterface.getRotationDegrees()` and telephoto's
     * `ExifAwareBitmapPainter`.
     */
    val rotationDegrees: Int
        get() =
            when (this) {
                Normal, FlipHorizontal -> 0
                Rotate90, Transverse -> 90
                Rotate180, FlipVertical -> 180
                Rotate270, Transpose -> 270
            }

    /**
     * Whether the image is flipped horizontally *before* applying [rotationDegrees], matching
     * `androidx.exifinterface.media.ExifInterface.isFlipped()`.
     */
    val isFlippedHorizontally: Boolean
        get() =
            this == FlipHorizontal ||
                this == FlipVertical ||
                this == Transpose ||
                this == Transverse

    companion object {
        fun fromExifValue(value: Int): ExifOrientation =
            entries.firstOrNull { it.exifValue == value } ?: Normal
    }
}
