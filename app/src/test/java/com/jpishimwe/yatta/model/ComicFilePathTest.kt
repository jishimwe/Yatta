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
}
