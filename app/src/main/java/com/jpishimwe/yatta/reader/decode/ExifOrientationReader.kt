package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.model.ExifOrientation
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream

/**
 * Minimal, pure-JVM reader for the JPEG EXIF `Orientation` tag (0x0112). Non-JPEG inputs and JPEGs
 * without EXIF return [ExifOrientation.Normal]. Self-contained (no `androidx` `ExifInterface`) so
 * the engine is unit-testable without Android.
 *
 * Telephoto's `FileImageSource` auto-orients tiled decode via `ExifInterface` and `ImageDecoder`
 * auto-orients decoded bitmaps; this reader supplies orientation for oriented header sizing
 * ([ImageHeaderReader.readOriented], `PageResolution`, `ComicSource.pageDimensions`) and for the
 * legacy `BitmapFactory` fallback in `BitmapDownscaler`.
 */
object ExifOrientationReader {
    fun read(file: File): ExifOrientation = file.inputStream().buffered().use { read(it) }

    fun read(input: InputStream): ExifOrientation {
        val s = input as? BufferedInputStream ?: BufferedInputStream(input)
        if (read16(s) != 0xFFD8) return ExifOrientation.Normal // not a JPEG SOI
        while (true) {
            val b = s.read()
            if (b < 0) return ExifOrientation.Normal
            if (b != 0xFF) continue // resync to next marker
            var id = s.read()
            while (id == 0xFF) id = s.read() // skip fill bytes
            when {
                id < 0 -> {
                    return ExifOrientation.Normal
                }

                // SOS/EOI: image data begins, no EXIF beyond here.
                id == 0xDA || id == 0xD9 -> {
                    return ExifOrientation.Normal
                }

                id in 0xD0..0xD7 || id == 0x01 -> {
                    Unit
                }

                // standalone markers, no length
                else -> {
                    val len = read16(s)
                    if (len < 2) return ExifOrientation.Normal
                    val segLen = len - 2
                    if (id == 0xE1) {
                        val data = ByteArray(segLen)
                        if (!readFully(s, data)) return ExifOrientation.Normal
                        // A non-Exif APP1 (e.g. XMP) returns null here; keep scanning later segments.
                        parseExifApp1(data)?.let { return it }
                    } else {
                        skipFully(s, segLen.toLong())
                    }
                }
            }
        }
    }

    // The 6-byte EXIF identifier: ASCII "Exif" followed by two NUL bytes.
    private val EXIF_HEADER = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0x00, 0x00)

    private fun parseExifApp1(data: ByteArray): ExifOrientation? {
        if (data.size < 14 || !data.startsWith(EXIF_HEADER)) return null
        val tiff = 6
        val little =
            when {
                data[tiff].toInt() == 0x49 && data[tiff + 1].toInt() == 0x49 -> true

                // "II"
                data[tiff].toInt() == 0x4D && data[tiff + 1].toInt() == 0x4D -> false

                // "MM"
                else -> return null
            }
        if (u16(data, tiff + 2, little) != 0x002A) return null
        val ifdOffset = u32(data, tiff + 4, little)
        val ifd = tiff + ifdOffset
        if (ifd + 2 > data.size) return null
        val count = u16(data, ifd, little)
        for (i in 0 until count) {
            val entry = ifd + 2 + i * 12
            if (entry + 12 > data.size) break
            if (u16(data, entry, little) == 0x0112) {
                return ExifOrientation.fromExifValue(u16(data, entry + 8, little))
            }
        }
        return ExifOrientation.Normal
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        for (i in prefix.indices) if (this[i] != prefix[i]) return false
        return true
    }

    private fun read16(s: InputStream): Int {
        val a = s.read()
        val b = s.read()
        return if (a < 0 || b < 0) -1 else (a shl 8) or b
    }

    private fun u16(
        d: ByteArray,
        off: Int,
        little: Boolean,
    ): Int {
        val a = d[off].toInt() and 0xFF
        val b = d[off + 1].toInt() and 0xFF
        return if (little) (b shl 8) or a else (a shl 8) or b
    }

    private fun u32(
        d: ByteArray,
        off: Int,
        little: Boolean,
    ): Int {
        val a = d[off].toInt() and 0xFF
        val b = d[off + 1].toInt() and 0xFF
        val c = d[off + 2].toInt() and 0xFF
        val e = d[off + 3].toInt() and 0xFF
        return if (little) {
            (e shl 24) or (c shl 16) or (b shl 8) or a
        } else {
            (a shl 24) or (b shl 16) or (c shl 8) or e
        }
    }

    private fun readFully(
        s: InputStream,
        buf: ByteArray,
    ): Boolean {
        var read = 0
        while (read < buf.size) {
            val n = s.read(buf, read, buf.size - read)
            if (n < 0) return false
            read += n
        }
        return true
    }

    private fun skipFully(
        s: InputStream,
        count: Long,
    ) {
        var remaining = count
        while (remaining > 0) {
            val skipped = s.skip(remaining)
            if (skipped <= 0) {
                if (s.read() < 0) return
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }
}
