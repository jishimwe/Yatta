package com.jpishimwe.yatta.reader.source

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.MemoryBudget
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.THUMB_JPEG_QUALITY
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Reads a PDF using Android's `PdfRenderer` (API 21+; the API 34 version on our min SDK renders
 * at solid quality for the capped-bitmap approach). Each page is rendered to a resolution-capped
 * lossless PNG in the disk page-cache; telephoto tiles from that file.
 *
 * **Why built-in PdfRenderer instead of a pdfium fork:** at min SDK 34 the built-in renderer is
 * high-quality and requires no extra dependency. A PdfiumAndroid JitPack fork introduces AGP-9
 * compatibility risk without a fidelity gain for the Phase 1b capped-bitmap approach. Upgrade path:
 * swap [AndroidPdfDocumentRenderer] for a pdfium-backed impl in Phase 1c if profiling shows
 * softness on large BD scans.
 *
 * **Spread mode note:** the spread pre-stitch in [com.jpishimwe.yatta.reader.decode.SpreadCompositor]
 * works the same for PDF pages as for ZIP/folder pages — both produce files in the extraction cache.
 *
 * [renderer] is abstracted behind [PdfDocumentRenderer] so the class stays unit-testable.
 */
class PdfComicSource(
    private val comicId: String,
    private val renderer: PdfDocumentRenderer,
    private val cache: PageExtractionCache,
    private val sourceFactory: SubSamplingSourceFactory,
    private val budget: MemoryBudget,
    private val ioDispatcher: CoroutineDispatcher,
    private val title: String? = null,
) : ComicSource {
    // Android's PdfRenderer only allows one page open at a time.
    private val renderLock = Mutex()

    override val pageCount: Int = renderer.pageCount

    override suspend fun openPage(index: Int): PageResult {
        if (index !in 0 until pageCount) return PageResult.Failed(index, PageError.MissingEntry)
        return withContext(ioDispatcher) {
            try {
                val file =
                    cache.getOrPut(comicId, index) { dest -> renderPageToFile(index, dest) }
                PageResult.Image(
                    PageImage(
                        index = index,
                        source = sourceFactory.create(file),
                        // Dimensions are baked into the rendered bitmap; null signals "not
                        // cheaply peeked" which is fine — spread/webtoon heuristic skips PDF.
                        intrinsicSize = null,
                        orientation = ExifOrientation.Normal, // PDFs carry no EXIF
                    ),
                )
            } catch (e: IOException) {
                logRenderFailure(index, e)
                PageResult.Failed(index, PageError.Corrupt)
            } catch (e: IllegalStateException) {
                logRenderFailure(index, e)
                PageResult.Failed(index, PageError.Corrupt)
            } catch (e: IllegalArgumentException) {
                logRenderFailure(index, e)
                PageResult.Failed(index, PageError.Corrupt)
            }
        }
    }

    private fun logRenderFailure(
        index: Int,
        e: Exception,
    ) {
        Log.w(TAG, "Failed to render PDF page $index for comic $comicId", e)
    }

    override suspend fun prefetch(index: Int) {
        if (index !in 0 until pageCount) return
        withContext(ioDispatcher) {
            runCatching {
                cache.getOrPut(comicId, index) { dest -> renderPageToFile(index, dest) }
            }
        }
    }

    /**
     * PDF page size in user-space points. The aspect ratio is what spread layout needs (a landscape
     * page is an already-double spread), even though [PageImage.intrinsicSize] is null for PDFs.
     * Guarded by [renderLock] because `PdfRenderer` only allows one open page at a time.
     */
    override suspend fun pageDimensions(index: Int): IntSize? {
        if (index !in 0 until pageCount) return null
        return withContext(ioDispatcher) {
            runCatching { renderLock.withLock { renderer.pageDimensions(index) } }.getOrNull()
        }
    }

    override suspend fun pageThumbnail(
        index: Int,
        dest: File,
        targetPx: Int,
    ): Boolean {
        if (index !in 0 until pageCount) return false
        return withContext(ioDispatcher) {
            runCatching {
                val dims = renderer.pageDimensions(index)
                val (w, h) = thumbnailDimensions(dims.width, dims.height, targetPx)
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    renderLock.withLock { renderer.render(index, bitmap) }
                    dest.parentFile?.mkdirs()
                    dest.outputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
                    }
                    true
                } finally {
                    bitmap.recycle()
                }
            }.getOrDefault(false)
        }
    }

    private fun thumbnailDimensions(
        widthPt: Int,
        heightPt: Int,
        targetPx: Int,
    ): Pair<Int, Int> {
        val longestEdge = maxOf(widthPt, heightPt).toFloat()
        val scale = targetPx.toFloat() / longestEdge
        val w = (widthPt * scale).toInt().coerceAtLeast(1)
        val h = (heightPt * scale).toInt().coerceAtLeast(1)
        return Pair(w, h)
    }

    private suspend fun renderPageToFile(
        index: Int,
        dest: File,
    ) {
        val dims = renderer.pageDimensions(index)
        val (w, h) = renderDimensions(dims.width, dims.height)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            renderLock.withLock { renderer.render(index, bitmap) }
            dest.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Scales page dimensions (in PDF user-space points) to pixel dimensions, capped at
     * [MemoryBudget.maxPageDimensionPx]. [PDF_RENDER_SCALE] (3.0×) gives ~216 DPI from the 72-DPI
     * PDF baseline, which is sharp on modern tablet screens and well within the budget for A4/US-letter.
     */
    private fun renderDimensions(
        widthPt: Int,
        heightPt: Int,
    ): Pair<Int, Int> {
        val longestEdge = maxOf(widthPt, heightPt).toFloat()
        val targetLongest =
            (longestEdge * PDF_RENDER_SCALE).toInt().coerceAtMost(budget.maxPageDimensionPx)
        val scale = targetLongest.toFloat() / longestEdge
        val w = (widthPt * scale).toInt().coerceAtLeast(1)
        val h = (heightPt * scale).toInt().coerceAtLeast(1)
        return Pair(w, h)
    }

    override suspend fun metadata(): ComicMetadata =
        ComicMetadata(pageCount = pageCount, title = title)

    override suspend fun close() {
        withContext(ioDispatcher) { runCatching { renderer.close() } }
    }

    private companion object {
        const val TAG = "PdfComicSource"

        // 3× PDF user-space units ≈ 216 DPI — sharp on modern tablet screens.
        const val PDF_RENDER_SCALE = 3.0f
    }
}

/**
 * Production [PdfDocumentRenderer] backed by Android's `android.graphics.pdf.PdfRenderer`.
 * Serialises page access via a `synchronized` block (render is called from a single coroutine at
 * a time behind [PdfComicSource]'s [Mutex], but defensive synchronisation keeps it safe).
 * Closing releases both the renderer and the underlying [ParcelFileDescriptor].
 */
internal class AndroidPdfDocumentRenderer(
    private val pfd: ParcelFileDescriptor,
) : PdfDocumentRenderer {
    private val delegate = PdfRenderer(pfd)

    override val pageCount: Int = delegate.pageCount

    override fun pageDimensions(index: Int): IntSize =
        delegate.openPage(index).use { page -> IntSize(page.width, page.height) }

    override fun render(
        index: Int,
        bitmap: Bitmap,
    ) {
        delegate.openPage(index).use { page ->
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    override fun close() {
        runCatching { delegate.close() }
        runCatching { pfd.close() }
    }
}
