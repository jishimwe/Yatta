package com.jpishimwe.yatta.reader.decode

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stitches two adjacent page cache files into a single landscape PNG that telephoto tile-decodes as
 * one surface — giving "one gesture drives the whole spread" without a custom
 * [me.saket.telephoto.subsamplingimage.SubSamplingImageSource] implementation.
 *
 * **Phase 1c upgrade path:** replace this stitch-to-cache approach with a custom
 * `SubSamplingImageSource` that dispatches tile requests to the appropriate half-page file so that no
 * full-page decode is ever required. For Phase 1b the stitch is correct and is fast because:
 * 1. Each page is already extracted to the disk cache by the time [stitch] is called.
 * 2. We decode at half the [MemoryBudget.maxPageDimensionPx] to keep the combined bitmap in budget.
 * 3. The combined PNG is cached under a spread key so subsequent visits are instant.
 *
 * Android-coupled (uses `Bitmap` / `Canvas` / `BitmapFactory`); tests are instrumented or use
 * MockK static mocking.
 */
@Singleton
class SpreadCompositor
    @Inject
    constructor(
        private val cache: PageExtractionCache,
        private val budget: MemoryBudget,
        private val sourceFactory: SubSamplingSourceFactory,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        /**
         * Returns a [PageResult] for a two-page spread. Either [leftFile] or [rightFile] may be
         * `null` (cover-alone or odd-count final page), in which case only the present half is
         * rendered. Both null is an error.
         *
         * The result is cached under a composite key so subsequent visits bypass the stitch.
         */
        suspend fun stitch(
            comicId: String,
            leftIndex: Int,
            rightIndex: Int,
            leftFile: File?,
            rightFile: File?,
        ): PageResult {
            if (leftFile == null && rightFile == null) {
                return PageResult.Failed(0, PageError.MissingEntry)
            }
            val spreadKey = "${comicId}_sp_${leftIndex}_$rightIndex"
            return withContext(ioDispatcher) {
                try {
                    val file =
                        cache.getOrPutRaw(spreadKey) { dest ->
                            stitchFiles(leftFile, rightFile, dest)
                        }
                    PageResult.Image(
                        PageImage(
                            index = leftIndex.coerceAtLeast(0),
                            source = sourceFactory.create(file),
                            intrinsicSize = null,
                            orientation = ExifOrientation.Normal,
                        ),
                    )
                } catch (e: Exception) {
                    PageResult.Failed(leftIndex.coerceAtLeast(0), PageError.Corrupt)
                }
            }
        }

        private fun stitchFiles(
            leftFile: File?,
            rightFile: File?,
            dest: File,
        ) {
            // Half the per-page budget per side, so the combined stays within budget.
            val maxSideH = budget.maxPageDimensionPx / 2
            val leftBmp = leftFile?.let { decodeScaled(it, maxSideH) }
            val rightBmp = rightFile?.let { decodeScaled(it, maxSideH) }

            val totalW = (leftBmp?.width ?: 0) + (rightBmp?.width ?: 0)
            val totalH = maxOf(leftBmp?.height ?: 0, rightBmp?.height ?: 0)
            check(totalW > 0 && totalH > 0) { "spread has no renderable content" }

            val combined = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(combined)
                canvas.drawColor(Color.BLACK)
                leftBmp?.let {
                    canvas.drawBitmap(it, 0f, 0f, null)
                    it.recycle()
                }
                rightBmp?.let {
                    canvas.drawBitmap(it, (leftBmp?.width ?: 0).toFloat(), 0f, null)
                    it.recycle()
                }
                dest.outputStream().use { out ->
                    combined.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } finally {
                combined.recycle()
            }
        }

        /** Decodes [file] scaled down so its longest edge fits within [maxLongestEdge]. */
        private fun decodeScaled(
            file: File,
            maxLongestEdge: Int,
        ): Bitmap? {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, opts)
            val longestEdge = maxOf(opts.outWidth, opts.outHeight)
            if (longestEdge <= 0) return null
            val sampleSize =
                if (longestEdge > maxLongestEdge) {
                    Integer.highestOneBit(longestEdge / maxLongestEdge)
                } else {
                    1
                }
            return BitmapFactory.decodeFile(
                file.path,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            )
        }
    }
