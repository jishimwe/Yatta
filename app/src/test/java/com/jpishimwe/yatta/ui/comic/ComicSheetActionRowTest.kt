package com.jpishimwe.yatta.ui.comic

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ComicSheetActionRowTest {
    private val fakeComic =
        Comic(
            id = 1L,
            seriesId = 1L,
            fileUri = "content://x/1",
            comicHash = "hash1",
            format = "CBZ",
            pageCount = 100,
            coverThumbPath = null,
            title = "Comic 1",
            seriesName = "Series",
            issueNumber = 1f,
            addedAt = 0L,
        )

    private fun progress(completed: Boolean) =
        ReadProgress(
            comicHash = "hash1",
            page = 10,
            readingMode = ReadingMode.Single,
            direction = ReadingDirection.Ltr,
            fitMode = FitMode.Screen,
            completed = completed,
            lastReadAt = 0L,
        )

    private fun loadedState(
        progress: ReadProgress? = null,
        isConvertible: Boolean = false,
    ) = ComicSheetUiState.Loaded(
        cwp = ComicWithProgress(fakeComic, progress),
        seriesName = "Series",
        metadata = null,
        isConvertible = isConvertible,
    )

    @Test
    fun `tray always includes the read-state toggle and set-as-series-cover`() {
        val events =
            comicSheetTrayEvents(loadedState(), hasMatchMetadata = false, hasOpenSeries = false)

        assertEquals(
            listOf(ComicSheetEvent.MarkRead, ComicSheetEvent.SetAsSeriesCover),
            events,
        )
    }

    @Test
    fun `read-state toggle flips to MarkUnread once completed`() {
        val events =
            comicSheetTrayEvents(
                loadedState(progress = progress(completed = true)),
                hasMatchMetadata = false,
                hasOpenSeries = false,
            )

        assertEquals(ComicSheetEvent.MarkUnread, events.first())
    }

    @Test
    fun `Convert appears only when convertible`() {
        val notConvertible =
            comicSheetTrayEvents(
                loadedState(isConvertible = false),
                hasMatchMetadata = false,
                hasOpenSeries = false,
            )
        val convertible =
            comicSheetTrayEvents(
                loadedState(isConvertible = true),
                hasMatchMetadata = false,
                hasOpenSeries = false,
            )

        assertFalse(notConvertible.contains(ComicSheetEvent.Convert))
        assertTrue(convertible.contains(ComicSheetEvent.Convert))
    }

    @Test
    fun `MatchMetadata appears only when the caller wires onMatchMetadata`() {
        val without =
            comicSheetTrayEvents(loadedState(), hasMatchMetadata = false, hasOpenSeries = false)
        val with =
            comicSheetTrayEvents(loadedState(), hasMatchMetadata = true, hasOpenSeries = false)

        assertFalse(without.contains(ComicSheetEvent.MatchMetadata))
        assertTrue(with.contains(ComicSheetEvent.MatchMetadata))
    }

    @Test
    fun `OpenSeries appears only when the caller wires onOpenSeries`() {
        val without =
            comicSheetTrayEvents(loadedState(), hasMatchMetadata = false, hasOpenSeries = false)
        val with =
            comicSheetTrayEvents(loadedState(), hasMatchMetadata = false, hasOpenSeries = true)

        assertFalse(without.contains(ComicSheetEvent.OpenSeries))
        assertTrue(with.contains(ComicSheetEvent.OpenSeries))
    }

    @Test
    fun `full tray orders read-toggle, cover, convert, match metadata, then open series`() {
        val events =
            comicSheetTrayEvents(
                loadedState(isConvertible = true),
                hasMatchMetadata = true,
                hasOpenSeries = true,
            )

        assertEquals(
            listOf(
                ComicSheetEvent.MarkRead,
                ComicSheetEvent.SetAsSeriesCover,
                ComicSheetEvent.Convert,
                ComicSheetEvent.MatchMetadata,
                ComicSheetEvent.OpenSeries,
            ),
            events,
        )
    }
}
