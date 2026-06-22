package com.jpishimwe.yatta.model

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
