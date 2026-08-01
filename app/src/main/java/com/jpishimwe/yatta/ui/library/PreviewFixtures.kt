package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series

internal fun fakeComic(index: Int) =
    Comic(
        id = index.toLong(),
        seriesId = 1L,
        fileUri = "file:///comics/issue$index.cbz",
        comicHash = "hash$index",
        format = "CBZ",
        pageCount = 120,
        coverThumbPath = null,
        title = "Issue ${index + 1}",
        seriesName = "Fake Series",
        issueNumber = (index + 1).toFloat(),
        addedAt = 0L,
    )

internal fun fakeComicWithProgress(index: Int) = ComicWithProgress(fakeComic(index), null)

/** A [ComicWithProgress] mid-read at [page], or completed — for previewing the series-detail
 * volume card's busiest overlay combo (badge + progress + read-check). */
internal fun fakeComicWithReadState(
    index: Int,
    page: Int,
    completed: Boolean = false,
) = ComicWithProgress(
    fakeComic(index),
    ReadProgress(
        comicHash = "hash$index",
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        completed = completed,
        lastReadAt = 0L,
    ),
)

internal fun fakeSeries(index: Int) =
    Series(
        id = index.toLong(),
        libraryId = 1L,
        name = "Series ${index + 1}",
        coverThumbPath = null,
        readingDirection = ReadingDirection.Ltr,
        comicCount = 6,
        readingStatus = ReadingStatus.Unread,
    )

internal fun fakeLibrary() =
    Library(
        id = 1L,
        rootUri = "content://com.android.externalstorage.documents/tree/primary%3AComics",
        displayName = "Comics",
        addedAt = 0L,
    )

/**
 * `heroSubjects`/`heroSubject` (below) are separate, ViewModel-computed fields — `LibraryUiState
 * .Loaded`/`SeriesDetailUiState.Loaded` don't derive them from `series`/`comics` themselves, the
 * real view models do (`selectHeroSubjects` composed with `HeroSubjects.withMetadata`;
 * `SeriesDetailViewModel`'s inline `HeroSubject.Collection` construction). Both default to `null`,
 * and until the test-layer work's device-qualifier goldens (test-layer-plan.md Task 1) that gap was
 * invisible: `LibraryScreenContent`/`SeriesDetailScreenContent`'s hero occupies the top ~45% of a
 * real screen, and at the preview sweep's 320x470 wrap-content crop almost none of that was ever
 * visible anyway. Building these fixtures with the same pure selectors the real view models use
 * keeps them honest instead of leaving the hero permanently blank in every screen-level golden.
 */
internal fun fakeLibraryUiStateLoaded(): LibraryUiState.Loaded {
    val series = List(6) { fakeSeries(it) }
    val continueReading = List(3) { fakeComicWithProgress(it) }
    // Each recently-added comic in a *different* series (fakeComic's own seriesId is fixed at 1L
    // for every index — fine for continueReading/reader fixtures, which never group by series, but
    // it would collapse this rail to one card via selectRecentlyAddedSeries's de-dup-by-series, the
    // one thing this list exists to lay out). Reuses fakeComicWithProgress rather than duplicating
    // its construction, just re-pointing `comic.seriesId` at one of the six series above so each
    // resolves to a real card.
    val recentlyAdded =
        List(5) { index ->
            val withProgress = fakeComicWithProgress(index + 3)
            withProgress.copy(comic = withProgress.comic.copy(seriesId = index.toLong()))
        }
    return LibraryUiState.Loaded(
        libraries = listOf(fakeLibrary()),
        series = series,
        scanState = null,
        continueReading = continueReading,
        recentlyAdded = recentlyAdded,
        heroSubjects = selectHeroSubjects(continueReading, recentlyAdded, series),
    )
}

internal fun fakeSeriesDetailUiStateLoaded(): SeriesDetailUiState.Loaded {
    val series = fakeSeries(0)
    val comics = List(8) { fakeComicWithProgress(it) }
    return SeriesDetailUiState.Loaded(
        series = series,
        comics = comics,
        heroSubject = HeroSubject.Collection(series = series, next = selectReadTarget(comics)),
    )
}
