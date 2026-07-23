package com.jpishimwe.yatta.model

/**
 * The ordered facts a series states about itself: how many volumes it has, how many are read,
 * whether it has ever been matched to MangaDex, its fetched status, and its reading direction.
 *
 * Deliberately data, not pre-rendered text — the actual phrases need
 * `stringResource`/`pluralStringResource` for locale-correct pluralization, which this
 * unit-tested, Compose-free extraction cannot call. The render-side companion
 * (`ui.designsystem.seriesFactsStrings`) resolves these fields into the exact wording every
 * adopting surface now shares, collapsing three previously-disagreeing phrasings — the library
 * grid's long-press detail, the series-detail hero, and the "Find metadata" sheet's header — into
 * one (modal-grammar plan, finding 3). See [ComicFacts] for the parallel per-comic shape.
 */
data class SeriesFacts(
    val volumeCount: Int,
    val completedCount: Int,
    val matched: Boolean,
    val status: String?,
    val direction: ReadingDirection?,
)

/** Pure extraction from [Series] — no derived logic beyond naming the fields; the value is in
 * every adopting surface reading through this one function rather than [Series]'s properties
 * directly, so a future field rename or reordering only has one call site to fix. */
fun seriesFacts(series: Series): SeriesFacts =
    SeriesFacts(
        volumeCount = series.comicCount,
        completedCount = series.completedCount,
        matched = series.matched,
        status = series.status,
        direction = series.readingDirection,
    )
