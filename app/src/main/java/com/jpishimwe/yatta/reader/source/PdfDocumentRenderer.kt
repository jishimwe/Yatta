package com.jpishimwe.yatta.reader.source

import android.graphics.Bitmap
import androidx.compose.ui.unit.IntSize
import java.io.Closeable

/**
 * Abstraction over `android.graphics.pdf.PdfRenderer` that keeps [PdfComicSource] unit-testable.
 * The production implementation ([AndroidPdfDocumentRenderer]) wraps Android's `PdfRenderer`; tests
 * inject a mock or fake via MockK.
 *
 * Implementations must serialise page access internally — Android's `PdfRenderer` allows only one
 * [android.graphics.pdf.PdfRenderer.Page] open at a time.
 */
interface PdfDocumentRenderer : Closeable {
    /** Total number of pages in the document. */
    val pageCount: Int

    /**
     * Width and height of page [index] in PDF user-space units (points, where 1 pt = 1/72 inch).
     * Used to compute the target render bitmap dimensions.
     */
    fun pageDimensions(index: Int): IntSize

    /**
     * Renders page [index] into [bitmap], which must be pre-allocated at the target pixel size and
     * in `ARGB_8888` config. The white background fill is the caller's responsibility if needed;
     * most implementations render with a white background by default (display mode).
     */
    fun render(
        index: Int,
        bitmap: Bitmap,
    )
}
