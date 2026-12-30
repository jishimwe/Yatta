package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SafDocumentSource"

/** A single child entry returned by [SafDocumentSource.listChildren]. */
data class SafChild(
    val docId: String,
    val displayName: String,
    val isDirectory: Boolean,
    val size: Long,
)

/**
 * Thin adapter over Android's `DocumentsContract` / `ContentResolver` SAF tree queries.
 *
 * Production binds [ContentResolverSafDocumentSource]. Extracting this four-method seam lets
 * [LibraryTreeWalker.walkTree] run on the JVM with an in-memory tree and lets
 * [LibraryScanWorker] run end-to-end in instrumented tests against real `file://` archives without
 * hitting `DocumentsProvider`'s `MANAGE_DOCUMENTS` (`signature|privileged`) restriction (#82).
 */
interface SafDocumentSource {
    fun rootDocumentId(treeUri: Uri): String

    fun listChildren(
        treeUri: Uri,
        dirDocId: String,
    ): List<SafChild>

    fun childDocumentUri(
        treeUri: Uri,
        docId: String,
    ): Uri

    fun folderDocumentUri(
        treeUri: Uri,
        dirDocId: String,
    ): Uri
}

@Singleton
class ContentResolverSafDocumentSource
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : SafDocumentSource {
        override fun rootDocumentId(treeUri: Uri): String =
            DocumentsContract.getTreeDocumentId(treeUri)

        override fun listChildren(
            treeUri: Uri,
            dirDocId: String,
        ): List<SafChild> {
            val childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            val projection =
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                )

            Log.d(TAG, "listChildren: querying $childrenUri")
            val children = mutableListOf<SafChild>()
            val cursor =
                context.contentResolver.query(childrenUri, projection, null, null, null)
            Log.d(
                TAG,
                "listChildren: cursor=${cursor?.let {
                    "${it.count} rows, cols=${it.columnNames.toList()}"
                } ?: "null"}",
            )
            cursor?.use {
                val idCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (idCol < 0 || nameCol < 0 || mimeCol < 0) {
                    Log.w(
                        TAG,
                        "listChildren: missing required columns idCol=$idCol nameCol=$nameCol mimeCol=$mimeCol",
                    )
                    return emptyList()
                }
                while (it.moveToNext()) {
                    val name = it.getString(nameCol) ?: continue
                    val docId = it.getString(idCol) ?: continue
                    val mime = it.getString(mimeCol) ?: ""
                    val size =
                        if (sizeCol >= 0 && !it.isNull(sizeCol)) it.getLong(sizeCol) else 0L
                    Log.d(TAG, "listChildren: child name=$name mime=$mime size=$size")
                    children.add(
                        SafChild(
                            docId = docId,
                            displayName = name,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            size = size,
                        ),
                    )
                }
            }
            return children
        }

        override fun childDocumentUri(
            treeUri: Uri,
            docId: String,
        ): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

        override fun folderDocumentUri(
            treeUri: Uri,
            dirDocId: String,
        ): Uri = DocumentsContract.buildTreeDocumentUri(treeUri.authority!!, dirDocId)
    }
