package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.COVER_THUMB_TARGET_PX
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.downscaleToJpeg
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts a JPEG cover thumbnail from page 0 of a [ComicSource] and writes it to the thumbnails
 * directory. Uses the [PageExtractionCache] as the decode seam: after [ComicSource.openPage] runs,
 * the raw page bytes are in the cache file; we then downscale with two-pass [BitmapFactory] decode.
 * Path logic (where a comic's thumbnail lives) is delegated to [CoverThumbnailStore] rather than
 * duplicated here.
 */
@Singleton
class CoverThumbnailExtractor
    @Inject
    constructor(
        private val cache: PageExtractionCache,
        private val coverThumbnailStore: CoverThumbnailStore,
    ) {
        /**
         * Extracts the cover from [source] page [pageIndex] (default 0) and writes a JPEG to
         * [destFile]. Returns false on failure. Callers that regenerate the cover from a specific
         * page (e.g. the set-as-cover action) pass a non-zero [pageIndex].
         */
        suspend fun extractTo(
            source: ComicSource,
            comicId: String,
            destFile: File,
            pageIndex: Int = 0,
        ): Boolean {
            val result = source.openPage(pageIndex)
            if (result is PageResult.Failed) return false
            val pageFile = cache.fileFor(comicId, pageIndex).takeIf { it.exists() } ?: return false
            return downscaleToJpeg(pageFile, destFile, targetPx = COVER_THUMB_TARGET_PX)
        }

        /** Returns the canonical thumbnail file path for a [comicHash]. */
        fun thumbFileFor(comicHash: String): File = coverThumbnailStore.thumbFileFor(comicHash)
    }
