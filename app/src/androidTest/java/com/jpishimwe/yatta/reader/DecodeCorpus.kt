package com.jpishimwe.yatta.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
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

    /**
     * A bitmap with a **real, varying alpha channel** — every other fixture in this file is fully
     * opaque. Alpha ramps left-to-right (0 at the left edge to 255 at the right) over a fixed RGB, so
     * a decode that drops or flattens alpha is visually and numerically detectable (e.g. via
     * `bitmap.getPixel(x, y)`'s alpha component). Paired with [writePng] — Skia's PNG encoder writes
     * a real RGBA (colour type 6) stream for an [Bitmap.Config.ARGB_8888] source with non-uniform
     * alpha.
     */
    fun alphaGradient(
        width: Int,
        height: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val lastX = (width - 1).coerceAtLeast(1)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val alpha = x * 255 / lastX
                bmp.setPixel(x, y, Color.argb(alpha, 200, 80, 160))
            }
        }
        return bmp
    }

    /**
     * A real JPEG (genuine encoded pixel data via [writeJpeg]) carrying a **genuine EXIF
     * `Orientation` tag**, written by `androidx.exifinterface` — unlike the JVM `Fixtures.jpeg`,
     * which hand-builds a minimal APP1 segment around no real pixel data. Backs
     * `ExifOrientationReaderAndroidTest`, which cross-validates the app's hand-rolled
     * `ExifOrientationReader` against a real encoder's EXIF bytes rather than a synthetic header —
     * the JVM suite proves the parser; this proves it agrees with what cameras/scan tools actually
     * write. [orientation] is the raw EXIF tag value (1/3/6/8, etc. — see
     * [com.jpishimwe.yatta.model.ExifOrientation.exifValue]).
     */
    fun writeJpegWithExifOrientation(
        bitmap: Bitmap,
        dest: File,
        orientation: Int,
    ): File {
        writeJpeg(bitmap, dest)
        ExifInterface(dest.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return dest
    }

    /**
     * A **genuinely progressive-encoded JPEG** (SOF2, multiple DC/AC scans) — real-world manga scan
     * tools sometimes emit these, and the app's decode path has never been exercised against one.
     *
     * The one fixture in this file **not** produced by an on-device Android encoder at test time:
     * `Bitmap.compress(Bitmap.CompressFormat.JPEG, ...)` has no public API to request progressive
     * output — Skia's encoder always writes baseline (SOF0). Generated once via Pillow, a real JPEG
     * encoder, and inlined below as base64 so the exact bytes are auditable in a diff rather than an
     * opaque binary blob committed to git:
     * ```python
     * from PIL import Image
     * img = Image.new("RGB", (64, 48))
     * for y in range(48):
     *     for x in range(64):
     *         img.putpixel((x, y), ((x * 4) % 256, (y * 5) % 256, ((x + y) * 3) % 256))
     * img.save("progressive.jpg", format="JPEG", progressive=True, quality=90)
     * ```
     * Confirmed genuinely progressive by scanning markers in the output: `0xFFC2` (SOF2), not
     * `0xFFC0` (SOF0).
     */
    fun writeProgressiveJpeg(dest: File): File {
        val bytes = Base64.decode(PROGRESSIVE_JPEG_BASE64, Base64.DEFAULT)
        dest.writeBytes(bytes)
        return dest
    }

    /**
     * A **16-bit-per-channel grayscale PNG** (colour type 0, bit depth 16) — a real edge case
     * `BitmapFactory`/`ImageDecoder` must downsample to the app's working bit depth. Hand-rolled
     * because [Bitmap]/[Bitmap.compress] have no config that round-trips as 16-bit grayscale; the
     * IDAT stream is genuine deflate output (real, standards-compliant, decodable), just assembled
     * without an intermediate [Bitmap]. A horizontal gradient spans the full 16-bit range so a
     * decode that silently truncates to 8-bit is distinguishable from one that doesn't.
     */
    fun writeGrayscale16Png(
        dest: File,
        width: Int = 256,
        height: Int = 256,
    ): File {
        val lastX = (width - 1).coerceAtLeast(1)
        val row = ByteArray(width * 2)
        for (x in 0 until width) {
            val v = x.toLong() * 65535 / lastX
            row[x * 2] = (v.toInt() ushr 8).toByte()
            row[x * 2 + 1] = (v.toInt() and 0xFF).toByte()
        }
        return writeRawPng(
            dest,
            width,
            height,
            colorType = 0,
            bitDepth = 16,
            bytesPerPixel = 2,
        ) { _ -> row }
    }

    /**
     * A huge (default ~8000×8000) but **highly compressible** PNG — the subsample/OOM probe. Built
     * with a hand-rolled streaming PNG encoder rather than [Bitmap]/[writePng] on purpose: a real
     * 8000×8000 [Bitmap.Config.ARGB_8888] is ~244 MB, which risks OOM-ing the *fixture generator*
     * itself before the app's own downscaler (the thing actually under test) ever runs. This writes
     * one scanline at a time straight into a [Deflater] — only a handful of small row buffers (one
     * per colour band, reused thousands of times) are ever live — and the four flat-colour horizontal
     * bands compress to a tiny file, so decode is fast even though the pixel dimensions are enormous.
     * Still a real, fully valid, fully decodable PNG: the same [BitmapFactory]/`ImageDecoder` path the
     * app uses reads it like any other file.
     */
    fun writeHugeCompressiblePng(
        dest: File,
        width: Int = 8000,
        height: Int = 8000,
    ): File {
        val bandColors =
            listOf(
                Triple(40, 44, 64),
                Triple(196, 155, 224),
                Triple(20, 20, 24),
                Triple(240, 240, 235),
            )
        val bandRows =
            bandColors.map { (r, g, b) ->
                ByteArray(width * 3).also { row ->
                    for (x in 0 until width) {
                        row[x * 3] = r.toByte()
                        row[x * 3 + 1] = g.toByte()
                        row[x * 3 + 2] = b.toByte()
                    }
                }
            }
        return writeRawPng(
            dest,
            width,
            height,
            colorType = 2,
            bitDepth = 8,
            bytesPerPixel = 3,
        ) { y ->
            bandRows[(y * bandRows.size / height).coerceIn(0, bandRows.size - 1)]
        }
    }

    /**
     * Minimal hand-rolled PNG encoder writing straight to [dest] without ever holding a full-size
     * [Bitmap] in memory: signature + IHDR + one streamed IDAT ([Deflater]-compressed, one scanline
     * at a time via [pixelRow]) + IEND. [pixelRow] returns the raw pixel bytes for scanline [y]
     * (excluding the leading filter-type byte, always written as 0/"None").
     */
    private fun writeRawPng(
        dest: File,
        width: Int,
        height: Int,
        colorType: Int,
        bitDepth: Int,
        bytesPerPixel: Int,
        pixelRow: (y: Int) -> ByteArray,
    ): File {
        FileOutputStream(dest).use { fos ->
            fos.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
            val ihdr =
                ByteArrayOutputStream()
                    .apply {
                        write(beInt(width))
                        write(beInt(height))
                        write(bitDepth)
                        write(colorType)
                        write(0) // compression method
                        write(0) // filter method
                        write(0) // interlace method
                    }.toByteArray()
            writePngChunk(fos, "IHDR", ihdr)

            val compressed = ByteArrayOutputStream()
            val deflater = Deflater(Deflater.BEST_SPEED)
            DeflaterOutputStream(compressed, deflater, 8192).use { dos ->
                for (y in 0 until height) {
                    val row = pixelRow(y)
                    require(row.size == width * bytesPerPixel) {
                        "pixelRow($y) returned ${row.size} bytes, expected ${width * bytesPerPixel}"
                    }
                    dos.write(0) // filter type: None
                    dos.write(row)
                }
            }
            deflater.end()
            writePngChunk(fos, "IDAT", compressed.toByteArray())
            writePngChunk(fos, "IEND", ByteArray(0))
        }
        return dest
    }

    private fun writePngChunk(
        out: FileOutputStream,
        type: String,
        data: ByteArray,
    ) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        out.write(beInt(data.size))
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        out.write(typeBytes)
        out.write(data)
        out.write(beInt(crc.value.toInt()))
    }

    private fun beInt(v: Int) =
        byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    private const val PROGRESSIVE_JPEG_BASE64 =
        "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAMCAgMCAgMDAwMEAwMEBQgFBQQEBQoHBwYIDAoMDAsK" +
            "CwsNDhIQDQ4RDgsLEBYQERMUFRUVDA8XGBYUGBIUFRT/2wBDAQMEBAUEBQkFBQkUDQsNFBQUFBQU" +
            "FBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBT/wgARCAAwAEADASIA" +
            "AhEBAxEB/8QAGQABAAIDAAAAAAAAAAAAAAAABQIEBgcI/8QAGQEBAQADAQAAAAAAAAAAAAAABgUD" +
            "BAgH/9oADAMBAAIQAxAAAAHmtBJHNhMRSRpJTEUkaSYxBNCil1eikiH5dMRSRpJTEUkKKY1BKtpq" +
            "sJRSRi8sGIpI0UxiCVbTVGzTQ8Sdf//EABgQAAMBAQAAAAAAAAAAAAAAAAACAyMR/9oACAEBAAEF" +
            "AkgJASAkBICQEgJASAkBICQEgJASAkBICQEgJASAkBICREgJASAkBICQEiU0EgJASAkBICR4U0Eg" +
            "JASAkBICR4U0EgJA/8QAGREBAQEBAQEAAAAAAAAAAAAABAABAwIR/9oACAEDAQE/ATqjqjqjqjqj" +
            "qjqh9997HVHVD7702KjPOfMv/8QAIBEAAgECBwEAAAAAAAAAAAAAAAMBBAUCERMhMVHh8P/aAAgB" +
            "AgEBPwFcixYuRYsWXO8JtCdRm+KeI78FyLLneE2hOozfFPEd+FTWur3S985zP2UH/8QAGRAAAgMB" +
            "AAAAAAAAAAAAAAAAAREQIDJA/9oACAEBAAY/Au9DN0M3QzP/xAAbEAEBAQEBAQEBAAAAAAAAAAAA" +
            "YQERITGxof/aAAgBAQABPyGaaaaaaaaaaaaaaaaaaaaaabHM7vmJpppppsczu+ZjrXz/AGmmmmmx" +
            "x3fMda+ef6mmmmmxx3fMda+f7TTf/9oADAMBAAIAAwAAABAquheum42mqxX/xAAYEQADAQEAAAAA" +
            "AAAAAAAAAAAAASExQf/aAAgBAwEBPxDGmNMaY0xpjTGiEk51mNMaICTnWJT4f//EAB8RAQACAQMF" +
            "AAAAAAAAAAAAAAEAQREhMcEQYXGBof/aAAgBAgEBPxCCi6Ciinaot1XAtrYyoMFPNReq4FtbGVB+" +
            "P9BQUFHtyqz/xAAbEAADAQADAQAAAAAAAAAAAAAAATERIVFh8P/aAAgBAQABPxCAgICAgICAgICA" +
            "gICAgICAgICAgICAgGtCQtbfCSICAgICAgMUJDW3wkh8Q0PrG/b88+UBAQEBAYgSFrb4SQ+IbHWN" +
            "+3558oCAgICAaEJC1t8JIfENDsb9vzz5QEB//9k="
}
