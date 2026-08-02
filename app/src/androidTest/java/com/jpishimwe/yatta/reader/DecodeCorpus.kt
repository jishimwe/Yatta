package com.jpishimwe.yatta.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The on-device decode corpus: **genuinely decodable** images produced by the real Android encoders
 * at test time.
 *
 * This is the deliberate counterpart to the JVM `Fixtures.kt`, whose own KDoc admits it writes image
 * *headers* with "no decodable pixel data … because decode is telephoto's job and is mocked". That
 * makes the JVM suite fast but means no test in this project had ever pushed a real pixel through
 * `BitmapFactory`, `PdfRenderer`, or the downscaler — for a product whose stated identity is
 * fidelity. These fixtures close that gap.
 *
 * Generated rather than committed: binaries in git can't be diffed or audited, and "where did this
 * JPEG come from" is unanswerable a year later. Everything here is reproducible from source, and
 * round-trips through the same platform encoders the app decodes with.
 */
object DecodeCorpus {
    /**
     * A 1-pixel checkerboard — the discriminator for resampling quality.
     *
     * Downscaled through any real filter (box or bilinear) adjacent black/white pairs average toward
     * mid-grey, so the result is near-uniform and its luminance **variance collapses**. Downscaled by
     * nearest-neighbour the pixels stay pure black and white and the variance stays enormous. That
     * difference is what [BitmapDownscalerAndroidTest] asserts on, and it is why the source must be
     * PNG (lossless): a JPEG source would smuggle in intermediate values via compression ringing and
     * the test would pass for the wrong reason.
     */
    fun checkerboard(
        width: Int,
        height: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                bmp.setPixel(x, y, if ((x + y) % 2 == 0) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    /** A flat, single-colour bitmap — used where only geometry matters, not pixel content. */
    fun solid(
        width: Int,
        height: Int,
        color: Int = Color.RED,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(color)
        return bmp
    }

    fun writePng(
        bitmap: Bitmap,
        dest: File,
    ): File =
        dest.also { f ->
            FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

    fun writeJpeg(
        bitmap: Bitmap,
        dest: File,
        quality: Int = 95,
    ): File =
        dest.also { f ->
            FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        }

    fun writeWebp(
        bitmap: Bitmap,
        dest: File,
    ): File =
        dest.also { f ->
            FileOutputStream(
                f,
            ).use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, it) }
        }

    /**
     * A real PDF built with `android.graphics.pdf.PdfDocument`, so `PdfRenderer` reads a document the
     * platform itself produced. Each page is filled with its own colour from [pageColors] so a render
     * assertion can prove actual page content came back rather than a blank bitmap.
     *
     * Dimensions are in PDF points (1 pt = 1/72"), matching `PdfDocumentRenderer.pageDimensions`.
     */
    fun writePdf(
        dest: File,
        widthPt: Int = 200,
        heightPt: Int = 300,
        pageColors: List<Int> = listOf(Color.RED, Color.BLUE),
    ): File {
        val doc = PdfDocument()
        pageColors.forEachIndexed { index, color ->
            val page =
                doc.startPage(
                    PdfDocument.PageInfo.Builder(widthPt, heightPt, index).create(),
                )
            page.canvas.drawColor(color)
            doc.finishPage(page)
        }
        FileOutputStream(dest).use { doc.writeTo(it) }
        doc.close()
        return dest
    }

    /** A real CBZ: a ZIP whose entries are the given files, stored under their supplied names. */
    fun writeCbz(
        dest: File,
        entries: List<Pair<String, File>>,
    ): File {
        ZipOutputStream(FileOutputStream(dest)).use { zip ->
            entries.forEach { (name, file) ->
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return dest
    }

    /** Lops the tail off a file, producing genuinely corrupt input for failure-path assertions. */
    fun truncate(
        file: File,
        keepBytes: Long,
    ): File =
        file.also {
            RandomAccessFile(it, "rw").use { raf -> raf.setLength(keepBytes) }
        }

    /** Mean and standard deviation of per-pixel luminance — the resampling-quality probe. */
    fun luminanceStats(bitmap: Bitmap): Pair<Double, Double> {
        val n = bitmap.width * bitmap.height
        val pixels = IntArray(n)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val lum =
            DoubleArray(n) { i ->
                val p = pixels[i]
                0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
            }
        val mean = lum.average()
        val sd = kotlin.math.sqrt(lum.sumOf { (it - mean) * (it - mean) } / n)
        return mean to sd
    }

    /** Drawn-on bitmap helper for tests that need a recognisable non-uniform image. */
    fun banded(
        width: Int,
        height: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        canvas.drawColor(Color.WHITE)
        paint.color = Color.BLACK
        var y = 0
        while (y < height) {
            canvas.drawRect(0f, y.toFloat(), width.toFloat(), (y + height / 8f), paint)
            y += height / 4
        }
        return bmp
    }
}
