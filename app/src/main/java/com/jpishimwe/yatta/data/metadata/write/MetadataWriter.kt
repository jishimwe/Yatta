package com.jpishimwe.yatta.data.metadata.write

import android.net.Uri
import com.jpishimwe.yatta.model.ComicMetadata

sealed interface MetadataWriteResult {
    data object Success : MetadataWriteResult

    /** The user has withdrawn consent (#35, `AppSettings.writeMetadataToFiles`) — the archive was
     * never touched. Callers treat this like [Success] for Room's purposes; the edit still lands in
     * the library, just not on disk. */
    data object SkippedByPreference : MetadataWriteResult

    data class UnsupportedFormat(
        val format: String,
    ) : MetadataWriteResult

    data class Failed(
        val message: String,
    ) : MetadataWriteResult
}

/**
 * Writes [ComicMetadata] back into a comic file. The `MetadataWriter` binding is
 * [GatingMetadataWriter], which checks write consent (#35) before delegating to
 * [CbzMetadataWriter] — the only archive-format implementation in this pass, CBZ only
 * ([format] must be `"CBZ"`; every other format, including `"FOLDER"` (deferred, Decision 3) and
 * `"PDF"`, resolves to [MetadataWriteResult.UnsupportedFormat] rather than failing silently). The
 * seam stays so a folder writer can drop in later, behind the same gate.
 */
interface MetadataWriter {
    suspend fun writeMetadata(
        uri: Uri,
        format: String,
        metadata: ComicMetadata,
    ): MetadataWriteResult
}
