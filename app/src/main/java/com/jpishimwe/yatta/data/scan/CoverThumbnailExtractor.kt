package com.jpishimwe.yatta.data.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.jpishimwe.yatta.di.ThumbnailsDir
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Maximum width in pixels for cover thumbnails stored to disk. */
private const val THUMB_TARGET_PX = 256

/** JPEG quality for cover thumbnails. */
private const val THUMB_JPEG_QUALITY = 85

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

        private fun downscaleToJpeg(
            src: File,
            dest: File,
        ): Boolean =
            runCatching {
                // Pass 1: read dimensions without decoding pixels
                val opts =
                    BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                BitmapFactory.decodeFile(src.absolutePath, opts)
                val srcWidth = opts.outWidth.takeIf { it > 0 } ?: return@runCatching false

                // Compute inSampleSize so the decoded width is just above THUMB_TARGET_PX
                var sampleSize = 1
                var halfWidth = srcWidth
                while (halfWidth / 2 >= THUMB_TARGET_PX) {
                    halfWidth /= 2
                    sampleSize *= 2
                }

                // Pass 2: decode at reduced resolution
                val decodeOpts =
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                    }
                val decoded =
                    BitmapFactory.decodeFile(src.absolutePath, decodeOpts)
                        ?: return@runCatching false

                val scaled =
                    if (decoded.width > THUMB_TARGET_PX) {
                        val h =
                            (decoded.height.toLong() * THUMB_TARGET_PX / decoded.width)
                                .toInt()
                                .coerceAtLeast(
                                    1,
                                )
                        val s = Bitmap.createScaledBitmap(decoded, THUMB_TARGET_PX, h, true)
                        decoded.recycle()
                        s
                    } else {
                        decoded
                    }

                dest.parentFile?.mkdirs()
                dest.outputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
                }
                scaled.recycle()
                true
            }.getOrDefault(false)
    }
