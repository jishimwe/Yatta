package com.jpishimwe.yatta.model

/** How the reader lays out and advances pages. */
enum class ReadingMode {
    /** One page at a time, swiped horizontally. */
    Single,

    /** Two adjacent pages composed into a single zoom canvas (landscape tablet spreads). */
    Spread,

    /** Vertically scrolling strip (webtoon); a `LazyColumn` of subsampled images. */
    WebtoonVertical,

    /** Horizontally scrolling continuous strip. */
    ContinuousHorizontal,
}
