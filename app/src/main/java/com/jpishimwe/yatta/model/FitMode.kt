package com.jpishimwe.yatta.model

import androidx.compose.ui.unit.IntSize

/** How a page is initially scaled to the viewport (before user zoom). */
enum class FitMode {
    /** Fit page width to viewport width. */
    Width,

    /** Fit page height to viewport height. */
    Height,

    /** Fit the whole page within the viewport (contain), no cropping. */
    Screen,

    /** Per-page choice by aspect ratio: tall pages fit width, wide/spread pages fit height. */
    Smart,
}

/**
 * Resolves [FitMode.Smart] to a concrete fit mode using the page's intrinsic size.
 * All other modes pass through unchanged. This is a pure function so it can be unit-tested
 * without a Compose runtime.
 */
fun FitMode.resolveForSize(intrinsicSize: IntSize?): FitMode =
    when (this) {
        FitMode.Smart ->
            when {
                intrinsicSize == null -> FitMode.Screen
                intrinsicSize.height > intrinsicSize.width -> FitMode.Width
                else -> FitMode.Height
            }
        else -> this
    }
