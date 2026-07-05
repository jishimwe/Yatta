package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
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

internal fun fakeLibraryUiStateLoaded() =
    LibraryUiState.Loaded(
        libraries = listOf(fakeLibrary()),
        series = List(6) { fakeSeries(it) },
        scanState = null,
        continueReading = List(3) { fakeComicWithProgress(it) },
        recentlyAdded = List(5) { fakeComicWithProgress(it + 3) },
    )

internal fun fakeSeriesDetailUiStateLoaded() =
    SeriesDetailUiState.Loaded(
        series = fakeSeries(0),
        comics = List(8) { fakeComicWithProgress(it) },
    )
