package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.ReadingDirection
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
        library = fakeLibrary(),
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
