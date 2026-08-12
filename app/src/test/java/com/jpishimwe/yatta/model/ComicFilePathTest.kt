package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ComicFilePathTest {
    @Test
    fun `decodes a real SAF document uri to its folders`() {
        // The exact URI the actions sheet was printing raw, captured on device.
        val uri =
            "content://com.android.externalstorage.documents/tree/primary%3ABooks/document/" +
                "primary%3ABooks%2FClaymore%20%5BDigital%5D%20%5BVIZ%20Media%5D%2F" +
                "Claymore%20-%20c001-004%20(v01)%20%5BDigital%5D%20%5BVIZ%20Media%5D.cbz"

        assertEquals("Books / Claymore [Digital] [VIZ Media]", ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `keeps only the last two folders`() {
        val uri =
            "content://authority/tree/primary%3ABooks/document/" +
                "primary%3ABooks%2FManga%2FShounen%2FClaymore%2FVol%201.cbz"

        assertEquals("Shounen / Claymore", ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `drops the filename, since the sheet title already names it`() {
        val uri = "content://authority/document/primary%3ABooks%2FClaymore%2FVol%201.cbz"

        assertEquals("Books / Claymore", ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `matches the document half, not the tree half it repeats`() {
        // "/tree/primary%3ABooks" precedes the document part; taking the first match would report
        // the root instead of the comic's own folder.
        val uri =
            "content://authority/tree/primary%3ABooks/document/primary%3ABooks%2FKingdom%2Fv1.cbz"

        assertEquals("Books / Kingdom", ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `falls back to the tree part for a folder-backed comic`() {
        val uri = "content://authority/tree/primary%3ABooks%2FClaymore%2FVolume%2001"

        assertEquals("Books / Claymore", ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `treats a literal plus as a plus, not a space`() {
        val uri = "content://authority/document/primary%3ABooks%2FBerserk+Extras%2Fv1.cbz"

        assertEquals("Books / Berserk+Extras", ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `returns null for a file at the volume root`() {
        val uri = "content://authority/document/primary%3AClaymore.cbz"

        assertNull(ComicFilePath.folderLabel(uri))
    }

    @Test
    fun `returns null when there is no document or tree part`() {
        assertNull(ComicFilePath.folderLabel("file:///storage/emulated/0/Books/v1.cbz"))
        assertNull(ComicFilePath.folderLabel(""))
    }

    // -- rootLabels: set-aware disambiguation (issue #19) --------------------------------------

    @Test
    fun `disambiguates two roots at the volume root by volume, since there is no third segment`() {
        val primary = "content://authority/tree/primary%3ABooks"
        val sdCard = "content://authority/tree/1A2B-3C4D%3ABooks"

        val labels = ComicFilePath.rootLabels(listOf(primary, sdCard))

        assertEquals(ComicFilePath.RootLabel("Books", volume = "primary"), labels[0])
        assertEquals(ComicFilePath.RootLabel("Books", volume = "1A2B-3C4D"), labels[1])
    }

    @Test
    fun `resolves same-volume same-leaf roots with a third segment, no volume needed`() {
        val shounen = "content://authority/tree/primary%3AX%2FAlpha%2FComics%2FBooks"
        val seinen = "content://authority/tree/primary%3AX%2FBeta%2FComics%2FBooks"

        val labels = ComicFilePath.rootLabels(listOf(shounen, seinen))

        assertEquals(ComicFilePath.RootLabel("Alpha / Comics / Books", volume = null), labels[0])
        assertEquals(ComicFilePath.RootLabel("Beta / Comics / Books", volume = null), labels[1])
    }

    @Test
    fun `leaves a non-colliding set exactly as rootLabel would report each one`() {
        val a = "content://authority/tree/primary%3ABooks%2FClaymore"
        val b = "content://authority/tree/primary%3AManga%2FShounen%2FKingdom"

        val labels = ComicFilePath.rootLabels(listOf(a, b))

        assertEquals(
            ComicFilePath.RootLabel(ComicFilePath.rootLabel(a)!!, volume = null),
            labels[0],
        )
        assertEquals(
            ComicFilePath.RootLabel(ComicFilePath.rootLabel(b)!!, volume = null),
            labels[1],
        )
    }

    @Test
    fun `a single root is unchanged, no volume`() {
        val uri = "content://authority/tree/primary%3ABooks%2FClaymore"

        val labels = ComicFilePath.rootLabels(listOf(uri))

        assertEquals(ComicFilePath.RootLabel("Books / Claymore", volume = null), labels[0])
    }

    @Test
    fun `an unrelated root in the set is untouched by a collision elsewhere`() {
        val primary = "content://authority/tree/primary%3ABooks"
        val sdCard = "content://authority/tree/1A2B-3C4D%3ABooks"
        val unrelated = "content://authority/tree/primary%3AManga%2FShounen%2FKingdom"

        val labels = ComicFilePath.rootLabels(listOf(primary, sdCard, unrelated))

        assertEquals(
            ComicFilePath.RootLabel(ComicFilePath.rootLabel(unrelated)!!, volume = null),
            labels[2],
        )
    }

    @Test
    fun `an unparseable uri in the set becomes a null entry without disturbing the rest`() {
        val primary = "content://authority/tree/primary%3ABooks"
        val sdCard = "content://authority/tree/1A2B-3C4D%3ABooks"
        val unparseable = "file:///storage/emulated/0/Books"

        val labels = ComicFilePath.rootLabels(listOf(primary, unparseable, sdCard))

        assertNull(labels[1])
        assertEquals(ComicFilePath.RootLabel("Books", volume = "primary"), labels[0])
        assertEquals(ComicFilePath.RootLabel("Books", volume = "1A2B-3C4D"), labels[2])
    }
}
