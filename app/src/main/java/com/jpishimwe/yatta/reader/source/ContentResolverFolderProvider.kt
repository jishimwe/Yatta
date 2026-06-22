package com.jpishimwe.yatta.reader.source

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * Enumerates the image children of a SAF tree URI via a single `ContentResolver` query (not the slow
 * `DocumentFile` API). Maps display name → child document URI once, so [open] is a direct PFD open.
 * Top-level children only in Phase 1 (nested-folder recursion is a later concern).
 */
class ContentResolverFolderProvider(
    private val context: Context,
    private val treeUri: Uri,
) : FolderPageProvider {
    private val nameToUri: Map<String, Uri> by lazy { queryChildren() }

    override fun listNames(): List<String> = nameToUri.keys.toList()

    override fun open(name: String): InputStream {
        val uri = nameToUri[name] ?: throw FileNotFoundException(name)
        return context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(name)
    }

    private fun queryChildren(): Map<String, Uri> {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        val result = LinkedHashMap<String, Uri>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol =
                cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                )
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val name = cursor.getString(nameCol) ?: continue
                val docId = cursor.getString(idCol) ?: continue
                result[name] = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            }
        }
        return result
    }
}
