package com.jpishimwe.yatta.reader.source

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * Enumerates the image children of a SAF tree URI, recursively, via one `ContentResolver` query per
 * directory (not the slow `DocumentFile` API). Maps a `/`-joined relative path → child document URI,
 * so [open] is a direct PFD open regardless of nesting depth. Hidden/system directories
 * ([hasHiddenOrSystemSegment]) are pruned during the walk rather than descended into, so a
 * `.thumbnails` or `__MACOSX` tree never costs a query.
 */
class ContentResolverFolderProvider(
    private val context: Context,
    private val treeUri: Uri,
) : FolderPageProvider {
    private data class Entry(
        val uri: Uri,
        val size: Long,
        val lastModified: Long,
    )

    private val nameToEntry: Map<String, Entry> by lazy { queryChildrenRecursive() }

    override fun listNames(): List<String> = nameToEntry.keys.toList()

    override fun open(name: String): InputStream {
        val entry = nameToEntry[name] ?: throw FileNotFoundException(name)
        return context.contentResolver.openInputStream(entry.uri)
            ?: throw FileNotFoundException(name)
    }

    override fun signature(name: String): String? {
        val entry = nameToEntry[name] ?: return null
        return "${entry.size}-${entry.lastModified}"
    }

    private fun queryChildrenRecursive(): Map<String, Entry> {
        val result = LinkedHashMap<String, Entry>()
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        walk(treeDocId, pathPrefix = "", result)
        return result
    }

    /** Depth-first: recurse into subdirectories eagerly, so [result]'s insertion order is stable. */
    private fun walk(
        dirDocId: String,
        pathPrefix: String,
        result: MutableMap<String, Entry>,
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )

        data class Child(
            val docId: String,
            val name: String,
            val mime: String,
            val size: Long,
            val lastModified: Long,
        )
        val children = mutableListOf<Child>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (idCol < 0 || nameCol < 0 || mimeCol < 0) return
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameCol) ?: continue
                val docId = cursor.getString(idCol) ?: continue
                val mime = cursor.getString(mimeCol) ?: ""
                val size =
                    if (sizeCol >= 0 &&
                        !cursor.isNull(sizeCol)
                    ) {
                        cursor.getLong(sizeCol)
                    } else {
                        0L
                    }
                val modified =
                    if (modifiedCol >= 0 &&
                        !cursor.isNull(modifiedCol)
                    ) {
                        cursor.getLong(modifiedCol)
                    } else {
                        0L
                    }
                children.add(Child(docId, name, mime, size, modified))
            }
        }
        for (child in children) {
            if (hasHiddenOrSystemSegment(child.name)) continue
            val relativeName = if (pathPrefix.isEmpty()) child.name else "$pathPrefix/${child.name}"
            if (child.mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                walk(child.docId, relativeName, result)
            } else {
                result[relativeName] =
                    Entry(
                        uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.docId),
                        size = child.size,
                        lastModified = child.lastModified,
                    )
            }
        }
    }
}
