package com.jpishimwe.yatta.domain.comic

import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// --- fetchedFieldValues (D4) — moved from ui.comic.ComicSheetStateTest with the function itself
// (match-review-diff plan Stage 1: ComicSheetViewModel's Room-tier loads, including this mapping,
// now live behind ComicDetailLoader so the match review can reuse the same picture). ---
class ComicDetailTest {
    @Test
    fun `fetchedFieldValues is empty when the series was never fetched`() {
        assertTrue(fetchedFieldValues(null).isEmpty())
    }

    @Test
    fun `fetchedFieldValues maps the fields MetadataApplier itself overlays`() {
        val series =
            SeriesMetadata(
                id = "manga-1",
                title = "Monster",
                coverUrl = null,
                year = 1994,
                author = "Naoki Urasawa",
                artist = "Naoki Urasawa",
                status = "completed",
                demographic = "seinen",
                summary = "A gripping thriller.",
                genres = listOf("Psychological", "Thriller"),
            )

        val values = fetchedFieldValues(series)

        assertEquals("Monster", values[MetadataField.Series])
        assertEquals("A gripping thriller.", values[MetadataField.Summary])
        assertEquals("Naoki Urasawa", values[MetadataField.Writer])
        assertEquals("Naoki Urasawa", values[MetadataField.Penciller])
        assertEquals("Psychological, Thriller", values[MetadataField.Genre])
        assertEquals("1994", values[MetadataField.Year])
        // Not modeled by MetadataApplier's fetch overlay — no reset affordance for these (§8).
        assertNull(values[MetadataField.Title])
        assertNull(values[MetadataField.Volume])
        assertNull(values[MetadataField.Publisher])
    }

    @Test
    fun `fetchedFieldValues omits fields the provider has no opinion about`() {
        val sparse =
            SeriesMetadata(
                id = "manga-1",
                title = "Monster",
                coverUrl = null,
                year = null,
                author = null,
                artist = null,
                status = null,
                demographic = null,
                summary = null,
                genres = emptyList(),
            )

        val values = fetchedFieldValues(sparse)

        assertEquals("Monster", values[MetadataField.Series])
        assertNull(values[MetadataField.Summary])
        assertNull(values[MetadataField.Writer])
        assertNull(values[MetadataField.Penciller])
        assertNull(values[MetadataField.Genre])
        assertNull(values[MetadataField.Year])
    }
}
