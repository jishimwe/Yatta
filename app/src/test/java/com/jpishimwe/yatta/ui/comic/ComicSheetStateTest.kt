package com.jpishimwe.yatta.ui.comic

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import org.junit.jupiter.api.Assertions.assertEquals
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

    // --- comicSheetReadState (task 4) ---

    @Test
    fun `comicSheetReadState is Read with no progress`() {
        val cwp = ComicWithProgress(fakeComic, null)

        assertEquals(ComicSheetReadState.Read, comicSheetReadState(cwp))
    }

    @Test
    fun `comicSheetReadState is Continue with the resume page for in-progress reads`() {
        val cwp = ComicWithProgress(fakeComic, progress(page = 12, completed = false))

        assertEquals(ComicSheetReadState.Continue(page = 13), comicSheetReadState(cwp))
    }

    @Test
    fun `comicSheetReadState is ReadAgain once completed`() {
        val cwp = ComicWithProgress(fakeComic, progress(page = 99, completed = true))

        assertEquals(ComicSheetReadState.ReadAgain, comicSheetReadState(cwp))
    }

    private fun progress(
        page: Int,
        completed: Boolean,
    ) = ReadProgress(
        comicHash = "hash1",
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        completed = completed,
        lastReadAt = 0L,
    )

    // --- splitGenres (task 7) ---

    @Test
    fun `splitGenres is empty for null or blank`() {
        assertTrue(splitGenres(null).isEmpty())
        assertTrue(splitGenres("   ").isEmpty())
    }

    @Test
    fun `splitGenres trims and drops blank entries`() {
        assertEquals(
            listOf("Action", "Comedy", "Drama", "School Life", "Sports"),
            splitGenres("Action, Comedy,  Drama ,,School Life, Sports"),
        )
    }

    @Test
    fun `splitGenres returns a single entry unsplit`() {
        assertEquals(listOf("Action"), splitGenres("Action"))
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
