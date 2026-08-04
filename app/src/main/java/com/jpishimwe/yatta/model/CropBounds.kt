package com.jpishimwe.yatta.model

/**
 * A normalized sub-rectangle of a page — the content box auto-crop keeps, with the scanner's white
 * or black margins outside it. All four values are fractions of the page in `0f..1f`, so bounds
 * stay correct at any page size, window size or zoom level.
 *
 * [Full] is the whole page (the identity crop, cropping nothing).
 */
data class CropBounds(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f) {
            "CropBounds must be normalized to 0..1, got ($left, $top, $right, $bottom)"
        }
        require(right > left && bottom > top) {
            "CropBounds must be non-empty, got ($left, $top, $right, $bottom)"
        }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** True when this crop keeps the whole page, so callers can skip the transform entirely. */
    val isFull: Boolean get() = this == Full

    companion object {
        val Full = CropBounds()
    }
}
