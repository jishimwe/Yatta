package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.HeroKind
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.HeroSubjects
import com.jpishimwe.yatta.model.Series

/**
 * Selects and groups recently added comics by their series, preserving the recency order.
 */
fun selectRecentlyAddedSeries(
    recentlyAdded: List<ComicWithProgress>,
    series: List<Series>,
): List<Series> {
    val recentSeriesIds = recentlyAdded.map { it.comic.seriesId }.distinct()
    val seriesById = series.associateBy { it.id }
    return recentSeriesIds.mapNotNull { seriesById[it] }
}

/**
 * Selects hero subjects from the three library lists using the fallback chain:
 * in-progress tomes → recently-added-deduped-to-series → full series list → null.
 *
 * Metadata is *not* a parameter: `fetched_json` has to be read from Room, which a pure selector
 * can't do, so the ViewModel layers it on afterwards via [HeroSubjects.withMetadata] — one pass of
 * this chain per emission instead of one before the decode and one after.
 */
fun selectHeroSubjects(
    continueReading: List<ComicWithProgress>,
    recentlyAdded: List<ComicWithProgress>,
    series: List<Series>,
): HeroSubjects? {
    if (continueReading.isNotEmpty()) {
        return HeroSubjects(
            subjects = continueReading.map { HeroSubject.Tome(it) },
            kind = HeroKind.ContinueReading,
        )
    }

    val recentSeries = selectRecentlyAddedSeries(recentlyAdded, series)
    if (recentSeries.isNotEmpty()) {
        // The just-added volume of each series, taken straight from the recency-ordered list the
        // rung was built from — free, and it's the right target twice over: it's what the primary
        // button should open, and it's the numeral the marquee ghosts behind the name. Without it
        // a Collection hero has no numeral at all, which is the whole hook of the marquee.
        val newestBySeries = recentlyAdded.associateBy { it.comic.seriesId }
        return HeroSubjects(
            subjects = recentSeries.map { HeroSubject.Collection(it, newestBySeries[it.id]) },
            kind = HeroKind.RecentlyAdded,
        )
    }

    if (series.isNotEmpty()) {
        // Reachable only when the library has series but no comics at all (a scan that found
        // folders and nothing else), so there is no volume to nominate and no numeral to show —
        // the primary action opens the series page.
        return HeroSubjects(
            subjects = series.map { HeroSubject.Collection(it, next = null) },
            kind = HeroKind.Library,
        )
    }

    return null
}
