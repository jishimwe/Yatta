package com.jpishimwe.yatta.data.scan

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContentResolverSafDocumentSourceTest {
    private lateinit var source: ContentResolverSafDocumentSource

    private val authority = "com.jpishimwe.yatta.test.saf"
    private val treeUri: Uri = DocumentsContract.buildTreeDocumentUri(authority, "primary:Comics")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        source = ContentResolverSafDocumentSource(context)
        StubSafProvider.nextCursor = null
        Robolectric.buildContentProvider(StubSafProvider::class.java).create(authority)
    }

    @Test
    fun rootAndChildUriBuildersMatchDocumentsContract() {
        assertEquals("primary:Comics", source.rootDocumentId(treeUri))
        assertEquals(
            DocumentsContract.buildDocumentUriUsingTree(treeUri, "primary:Comics/a.cbz"),
            source.childDocumentUri(treeUri, "primary:Comics/a.cbz"),
        )
        assertEquals(
            DocumentsContract.buildTreeDocumentUri(authority, "primary:Comics/Ch1"),
            source.folderDocumentUri(treeUri, "primary:Comics/Ch1"),
        )
    }

    @Test
    fun listChildrenMapsDirectoriesFilesAndSizes() {
        StubSafProvider.nextCursor =
            MatrixCursor(FULL_COLUMNS).apply {
                addRow(
                    arrayOf<Any?>(
                        "primary:Comics/Series",
                        "Series",
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        0L,
                    ),
                )
                addRow(
                    arrayOf<Any?>(
                        "primary:Comics/Vol01.cbz",
                        "Vol01.cbz",
                        "application/vnd.comicbook+zip",
                        4096L,
                    ),
                )
            }

        val children = source.listChildren(treeUri, "primary:Comics")

        assertEquals(2, children.size)
        assertEquals(
            SafChild("primary:Comics/Series", "Series", isDirectory = true, size = 0L),
            children[0],
        )
        assertEquals(
            SafChild("primary:Comics/Vol01.cbz", "Vol01.cbz", isDirectory = false, size = 4096L),
            children[1],
        )
    }

    @Test
    fun listChildrenReturnsEmptyWhenCursorIsNull() {
        StubSafProvider.nextCursor = null

        val children = source.listChildren(treeUri, "primary:Comics")

        assertTrue(children.isEmpty())
    }

    @Test
    fun listChildrenReturnsEmptyWhenRequiredColumnIsMissing() {
        // Missing COLUMN_MIME_TYPE
        StubSafProvider.nextCursor =
            MatrixCursor(
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
            ).apply {
                addRow(arrayOf<Any?>("doc1", "Vol01.cbz"))
            }

        val children = source.listChildren(treeUri, "primary:Comics")

        assertTrue(children.isEmpty())
    }

    @Test
    fun listChildrenDefaultsNullOrMissingSizeToZeroAndSkipsNullIdOrNameRows() {
        StubSafProvider.nextCursor =
            MatrixCursor(FULL_COLUMNS).apply {
                addRow(arrayOf<Any?>(null, "missing-id.cbz", "application/zip", 100L))
                addRow(arrayOf<Any?>("doc-no-name", null, "application/zip", 100L))
                addRow(arrayOf<Any?>("doc-null-size", "ok.cbz", "application/zip", null))
            }

        val children = source.listChildren(treeUri, "primary:Comics")

        assertEquals(1, children.size)
        assertEquals("doc-null-size", children.single().docId)
        assertEquals("ok.cbz", children.single().displayName)
        assertFalse(children.single().isDirectory)
        assertEquals(0L, children.single().size)
    }

    class StubSafProvider : ContentProvider() {
        companion object {
            var nextCursor: Cursor? = null
        }

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = nextCursor

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }

    private companion object {
        val FULL_COLUMNS =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )
    }
}
