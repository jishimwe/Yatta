package com.jpishimwe.yatta.reader.source

import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.reader.DecodeCorpus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * Exercises [AndroidPdfDocumentRenderer] against a real `android.graphics.pdf.PdfRenderer`.
 *
 * `PdfComicSourceTest` on the JVM mocks [PdfDocumentRenderer] wholesale — which is the right call
 * for testing `PdfComicSource`'s own logic, but leaves the production implementation, and the
 * platform decoder behind it, completely unexercised. PDF is a Tier 1 format; nothing verified it
 * could open a document at all.
 */
@RunWith(AndroidJUnit4::class)
class AndroidPdfDocumentRendererTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun openRenderer(file: File): AndroidPdfDocumentRenderer =
        AndroidPdfDocumentRenderer(
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
        )

    @Test
    fun readsPageCountFromARealDocument() {
        val pdf =
            DecodeCorpus.writePdf(
                File(temp.root, "three.pdf"),
                pageColors = listOf(Color.RED, Color.GREEN, Color.BLUE),
            )

        openRenderer(pdf).use { renderer ->
            assertEquals(3, renderer.pageCount)
        }
    }

    @Test
    fun reportsPageDimensionsInPdfPoints() {
        val pdf = DecodeCorpus.writePdf(File(temp.root, "sized.pdf"), widthPt = 200, heightPt = 300)

        openRenderer(pdf).use { renderer ->
            assertEquals(IntSize(200, 300), renderer.pageDimensions(0))
        }
    }

    /**
     * Proves real rasterisation rather than a silently blank bitmap: each corpus page is filled with
     * a distinct flat colour, so the rendered pixels must come back as that colour.
     */
    @Test
    fun rendersActualPageContentNotABlankBitmap() {
        val pdf =
            DecodeCorpus.writePdf(
                File(temp.root, "colours.pdf"),
                pageColors = listOf(Color.RED, Color.BLUE),
            )

        openRenderer(pdf).use { renderer ->
            val first = Bitmap.createBitmap(100, 150, Bitmap.Config.ARGB_8888)
            renderer.render(0, first)
            val second = Bitmap.createBitmap(100, 150, Bitmap.Config.ARGB_8888)
            renderer.render(1, second)

            val firstCentre = first.getPixel(50, 75)
            val secondCentre = second.getPixel(50, 75)

            assertTrue(
                "page 0 should rasterise red, got #${Integer.toHexString(firstCentre)}",
                Color.red(firstCentre) > 200 && Color.blue(firstCentre) < 60,
            )
            assertTrue(
                "page 1 should rasterise blue, got #${Integer.toHexString(secondCentre)}",
                Color.blue(secondCentre) > 200 && Color.red(secondCentre) < 60,
            )
            assertNotEquals(
                "distinct pages must not render identically",
                firstCentre,
                secondCentre,
            )
        }
    }

    /** Android's `PdfRenderer` permits only one open page at a time; sequential access must hold. */
    @Test
    fun rendersEveryPageSequentiallyWithoutLeakingAnOpenPage() {
        val pdf =
            DecodeCorpus.writePdf(
                File(temp.root, "many.pdf"),
                pageColors = List(6) { Color.RED },
            )

        openRenderer(pdf).use { renderer ->
            repeat(renderer.pageCount) { index ->
                renderer.pageDimensions(index)
                val bmp = Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888)
                renderer.render(index, bmp)
                bmp.recycle()
            }
        }
    }

    @Test
    fun closeIsIdempotent() {
        val pdf = DecodeCorpus.writePdf(File(temp.root, "close.pdf"))
        val renderer = openRenderer(pdf)

        renderer.close()
        renderer.close()
    }
}
