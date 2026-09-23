package com.jpishimwe.yatta.ui.series

import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SeriesSheetActionRowTest {
    private fun series(status: ReadingStatus) =
        Series(
            id = 1L,
            libraryId = 1L,
            name = "Berserk",
            coverThumbPath = null,
            readingDirection = null,
            comicCount = 6,
            readingStatus = status,
        )

    @Test
    fun `tray offers mark-read toggle, match metadata, then rescan for an unread series`() {
        val events = seriesSheetTrayEvents(series(ReadingStatus.Unread))

        assertEquals(
            listOf(
                SeriesSheetEvent.MarkRead,
                SeriesSheetEvent.MatchMetadata,
                SeriesSheetEvent.RescanSeries,
            ),
            events,
        )
    }

    @Test
    fun `an in-progress series still offers MarkRead, not MarkUnread`() {
        val events = seriesSheetTrayEvents(series(ReadingStatus.InProgress))

        assertEquals(SeriesSheetEvent.MarkRead, events.first())
    }

    @Test
    fun `a fully-read series offers RequestMarkUnread instead`() {
        val events = seriesSheetTrayEvents(series(ReadingStatus.Read))

        assertEquals(SeriesSheetEvent.RequestMarkUnread, events.first())
    }

    @Test
    fun `only the four ships verbs ever appear — action-parity table, modal-grammar plan`() {
        // Read/Continue ships as the primary button (ReadNext, dispatched outside the tray, see
        // SeriesSheetEvent.ReadNext's doc); Open series is deliberately absent. The tray itself
        // only ever emits the read-state toggle (#81: unreading fires RequestMarkUnread, not
        // MarkUnread — that stays behind the inline confirm strip), Match metadata, and Rescan.
        val allowed =
            setOf(
                SeriesSheetEvent.MarkRead,
                SeriesSheetEvent.RequestMarkUnread,
                SeriesSheetEvent.MatchMetadata,
                SeriesSheetEvent.RescanSeries,
            )
        val events = ReadingStatus.entries.flatMap { seriesSheetTrayEvents(series(it)) }.toSet()

        assertEquals(emptySet<SeriesSheetEvent>(), events - allowed)
    }
}
