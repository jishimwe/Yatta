package com.jpishimwe.yatta.data.metadata.write

import android.net.Uri
import com.jpishimwe.yatta.model.ComicMetadata

sealed interface MetadataWriteResult {
    data object Success : MetadataWriteResult

    data class UnsupportedFormat(
        val format: String,
    ) : MetadataWriteResult

    data class Failed(
        val message: String,
    ) : MetadataWriteResult
}

/**
 * Writes [ComicMetadata] back into a comic file. [CbzMetadataWriter] is the only production
 * implementation in this pass — CBZ only ([format] must be `"CBZ"`; every other format, including
 * `"FOLDER"` (deferred, Decision 3) and `"PDF"`, resolves to [MetadataWriteResult.UnsupportedFormat]
 * rather than failing silently. The seam stays so a folder writer can drop in later.
 */
interface MetadataWriter {
    suspend fun writeMetadata(
        uri: Uri,
        format: String,
        metadata: ComicMetadata,
    ): MetadataWriteResult
}
