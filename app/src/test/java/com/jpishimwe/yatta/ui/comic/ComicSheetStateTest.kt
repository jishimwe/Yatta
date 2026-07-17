package com.jpishimwe.yatta.ui.comic

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ComicSheetStateTest {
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

    @Test
    fun `changedFields is empty with no snapshot`() {
        assertTrue(changedFields(ComicMetadataForm(title = "New"), null).isEmpty())
    }

    @Test
    fun `changedFields is empty when the form matches the snapshot`() {
        val form = ComicMetadataForm(title = "Same", writer = "Same writer")

        assertTrue(changedFields(form, form.copy()).isEmpty())
    }

    @Test
    fun `changedFields reports only the fields that differ`() {
        val snapshot = ComicMetadataForm(title = "Old", writer = "Old writer", genre = "Action")
        val form = snapshot.copy(title = "New", genre = "Action")

        assertEquals(setOf(MetadataField.Title), changedFields(form, snapshot))
    }

    @Test
    fun `changedFields reports every differing field`() {
        val snapshot = ComicMetadataForm()
        val form =
            snapshot.copy(
                title = "T",
                series = "S",
                issueNumber = "1",
                volume = "1",
                summary = "Sum",
                writer = "W",
                penciller = "P",
                genre = "G",
                publisher = "Pub",
                year = "2020",
            )

        assertEquals(MetadataField.entries.toSet(), changedFields(form, snapshot))
    }

    @Test
    fun `isDirty is false outside edit mode`() {
        val state = loadedState(form = ComicMetadataForm(title = "X"), formSnapshot = null)

        assertTrue(!state.isDirty)
    }

    @Test
    fun `isDirty is false when the form and locks match the snapshot`() {
        val form = ComicMetadataForm(title = "X")
        val state =
            loadedState(
                form = form,
                formSnapshot = form.copy(),
                lockedFields = setOf(MetadataField.Writer),
                lockedFieldsSnapshot = setOf(MetadataField.Writer),
            )

        assertTrue(!state.isDirty)
    }

    @Test
    fun `isDirty is true when only the form text changed`() {
        val snapshot = ComicMetadataForm(title = "X")
        val state = loadedState(form = snapshot.copy(title = "Y"), formSnapshot = snapshot)

        assertTrue(state.isDirty)
    }

    @Test
    fun `isDirty is true when only the locked set changed`() {
        val form = ComicMetadataForm(title = "X")
        val state =
            loadedState(
                form = form,
                formSnapshot = form.copy(),
                lockedFields = setOf(MetadataField.Writer),
                lockedFieldsSnapshot = emptySet(),
            )

        assertTrue(state.isDirty)
    }

    // --- fetchedFieldValues (D4) ---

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

    private fun loadedState(
        form: ComicMetadataForm,
        formSnapshot: ComicMetadataForm?,
        lockedFields: Set<MetadataField> = emptySet(),
        lockedFieldsSnapshot: Set<MetadataField>? = null,
    ) = ComicSheetUiState.Loaded(
        cwp = ComicWithProgress(fakeComic, null),
        seriesName = "Series",
        metadata = null,
        isConvertible = false,
        form = form,
        formSnapshot = formSnapshot,
        lockedFields = lockedFields,
        lockedFieldsSnapshot = lockedFieldsSnapshot,
    )
}
