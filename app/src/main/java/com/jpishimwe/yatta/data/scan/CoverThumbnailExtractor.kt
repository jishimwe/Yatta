package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.di.ThumbnailsDir
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.downscaleToJpeg
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts a JPEG cover thumbnail from page 0 of a [ComicSource] and writes it to the thumbnails
 * directory. Uses the [PageExtractionCache] as the decode seam: after [ComicSource.openPage] runs,
 * the raw page bytes are in the cache file; we then downscale with two-pass [BitmapFactory] decode.
 */
@Singleton
class CoverThumbnailExtractor
    @Inject
    constructor(
        private val cache: PageExtractionCache,
        @ThumbnailsDir private val thumbsDir: File,
    ) {
        /** Extracts the cover from [source] and writes a JPEG to [destFile]. Returns false on failure. */
        suspend fun extractTo(
            source: ComicSource,
            comicId: String,
            destFile: File,
        ): Boolean {
            val result = source.openPage(0)
            if (result is PageResult.Failed) return false
            val pageFile = cache.fileFor(comicId, 0).takeIf { it.exists() } ?: return false
            return downscaleToJpeg(pageFile, destFile)
        }

        /** Returns the canonical thumbnail file path for a [comicHash]. */
        fun thumbFileFor(comicHash: String): File = File(thumbsDir, "$comicHash.jpg")
    }
