package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode

internal fun fakeReaderStateLoaded() =
    ReaderUiState.Loaded(
        pageCount = 24,
        currentPage = 4,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        chromeVisible = true,
        previous = fakeNeighbourComic("Previous Volume"),
        next = fakeNeighbourComic("Next Volume"),
        seriesVolumeLabel = "Wind Breaker — Vol. 05",
    )

internal fun fakeNeighbourComic(title: String = "Neighbour Vol.") =
    NeighbourComic(
        title = title,
        coverThumbPath = null,
    )
