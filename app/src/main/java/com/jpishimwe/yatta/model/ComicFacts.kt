package com.jpishimwe.yatta.model

/**
 * The comic-level facts a comic states about itself: its on-disk format, page count, formatted
 * volume/issue number (the raw number "Vol. NN" wraps, per [ComicDisplayName.formatIssueNumber]),
 * and reading progress. See [SeriesFacts]'s doc for why this holds data rather than pre-rendered
 * text.
 */
data class ComicFacts(
    val format: String,
    val pageCount: Int,
    val volumeNumberText: String?,
    val progressFraction: Float,
)

/** Pure extraction from a [ComicWithProgress]. */
fun comicFacts(cwp: ComicWithProgress): ComicFacts =
    ComicFacts(
        format = cwp.comic.format,
        pageCount = cwp.comic.pageCount,
        volumeNumberText = cwp.comic.issueNumber?.let { ComicDisplayName.formatIssueNumber(it) },
        progressFraction = cwp.progressFraction,
    )
