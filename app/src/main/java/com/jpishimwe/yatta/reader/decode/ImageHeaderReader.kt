package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.model.ExifOrientation
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** Pixel dimensions of an image, read cheaply from its header without a full decode. */
data class ImageSize(
    val width: Int,
    val height: Int,
) {
    val pixels: Long get() = width.toLong() * height
    val longestEdge: Int get() = maxOf(width, height)

    /** Returns display-oriented dimensions, swapping width and height when [orientation] does. */
    fun oriented(orientation: ExifOrientation): ImageSize =
        if (orientation.swapsDimensions) ImageSize(width = height, height = width) else this
}

/**
 * Reads image dimensions from header bytes for the formats Phase 1 can size cheaply (JPEG, PNG, GIF,
 * WebP). Used for intrinsic sizing (fit/aspect before decode) and giant-page detection. Returns
 * `null` for formats it can't parse (e.g. AVIF) — callers treat unknown size as "let telephoto tile
 * it". Pure JVM, so it is unit-testable without Android.
 */
object ImageHeaderReader {
    /** Leading bytes read by default; enough to reach the dimension fields of any supported format. */
    const val DEFAULT_HEADER_BYTES = 64

    /**
     * Larger window for the spread-layout scan. A JPEG can carry an EXIF/APP1 block (up to ~64 KB)
     * before its SOF marker, so reading more bytes reliably sizes such files — still header-only,
     * never a full decode.
     */
    const val SCAN_HEADER_BYTES = 64 * 1024

    /**
     * Reads enough leading bytes to size any supported format, including JPEGs whose EXIF/APP1
     * segment pushes the SOF marker past [DEFAULT_HEADER_BYTES].
     */
    fun read(file: File): ImageSize? {
        val cap =
            file
                .length()
                .takeIf { it > 0L }
                ?.coerceAtMost(SCAN_HEADER_BYTES.toLong())
                ?.toInt()
                ?: SCAN_HEADER_BYTES
        return file.inputStream().use { read(it, cap) }
    }

    /**
     * Reads display-oriented image dimensions from a single pass over at most [maxBytes] leading
     * bytes (critical for single-cursor archive streams). Returns `null` if the format is unknown
     * or truncated before its dimension header.
     */
    fun readOriented(
        input: InputStream,
        maxBytes: Int = SCAN_HEADER_BYTES,
    ): ImageSize? {
        val head = ByteArray(maxBytes)
        val n = input.readNBytesCompat(head)
        if (n < 24) return null
        return readOriented(head, n)
    }

    /** Reads display-oriented image dimensions from the first [len] bytes of [d]. */
    fun readOriented(
        d: ByteArray,
        len: Int = d.size,
    ): ImageSize? {
        val raw = read(d, len) ?: return null
        val orientation = ExifOrientationReader.read(ByteArrayInputStream(d, 0, len))
        return raw.oriented(orientation)
    }

    /** Reads image dimensions from a stream, consuming at most [maxBytes] leading bytes. */
    fun read(
        input: InputStream,
        maxBytes: Int = DEFAULT_HEADER_BYTES,
    ): ImageSize? {
        val head = ByteArray(maxBytes)
        val n = input.readNBytesCompat(head)
        if (n < 24) return null
        return read(head, n)
    }

    fun read(
        d: ByteArray,
        len: Int = d.size,
    ): ImageSize? =
        when {
            len >= 4 && d[0] == 0xFF.toByte() && d[1] == 0xD8.toByte() -> jpeg(d, len)
            len >= 24 && d.matches(PNG_SIG) -> png(d)
            len >= 10 && (d.matches(GIF87) || d.matches(GIF89)) -> gif(d)
            len >= 30 && d.matches(RIFF) && d.matchesAt(8, WEBP) -> webp(d, len)
            else -> null
        }

    // JPEG: scan for an SOFn marker; height/width follow the 1-byte precision.
    private fun jpeg(
        d: ByteArray,
        len: Int,
    ): ImageSize? {
        var i = 2
        while (i + 4 < len) {
            if (d[i].toInt() and 0xFF != 0xFF) {
                i++
                continue
            }
            var marker = d[i + 1].toInt() and 0xFF
            var j = i + 1
            while (marker == 0xFF && j + 1 < len) {
                j++
                marker = d[j].toInt() and 0xFF
            }
            val segStart = j + 1
            if (marker == 0xD8 ||
                marker == 0xD9 ||
                marker == 0x01 ||
                marker in 0xD0..0xD7
            ) {
                i = segStart
                continue
            }
            if (segStart + 2 > len) return null
            val segLen = u16be(d, segStart)
            val isSof = marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC
            if (isSof) {
                if (segStart + 7 > len) return null
                val height = u16be(d, segStart + 3)
                val width = u16be(d, segStart + 5)
                return ImageSize(width, height)
            }
            i = segStart + segLen
        }
        return null
    }

    private fun png(d: ByteArray): ImageSize =
        ImageSize(u32be(d, 16), u32be(d, 20)) // IHDR width@16, height@20

    private fun gif(d: ByteArray): ImageSize =
        ImageSize(u16le(d, 6), u16le(d, 8)) // logical screen width/height, little-endian

    private fun webp(
        d: ByteArray,
        len: Int,
    ): ImageSize? {
        val fourcc = String(d, 12, 4, Charsets.US_ASCII)
        return when (fourcc) {
            "VP8X" -> { // extended: 24-bit (value-1) canvas dims at offset 24/27
                if (len < 30) null else ImageSize(u24le(d, 24) + 1, u24le(d, 27) + 1)
            }
            "VP8L" -> { // lossless: 14-bit (value-1) packed after the 0x2F signature
                if (len < 25 || d[20].toInt() and 0xFF != 0x2F) {
                    null
                } else {
                    val b = d
                    val w = ((b[21].toInt() and 0xFF) or ((b[22].toInt() and 0x3F) shl 8)) + 1
                    val h =
                        (
                            ((b[22].toInt() and 0xC0) shr 6) or ((b[23].toInt() and 0xFF) shl 2) or
                                ((b[24].toInt() and 0x0F) shl 10)
                        ) + 1
                    ImageSize(w, h)
                }
            }
            "VP8 " -> { // lossy simple: 14-bit dims after the 3-byte start code
                if (len < 30) null else ImageSize(u16le(d, 26) and 0x3FFF, u16le(d, 28) and 0x3FFF)
            }
            else -> null
        }
    }

    private val PNG_SIG = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    private val GIF87 = "GIF87a".toByteArray(Charsets.US_ASCII)
    private val GIF89 = "GIF89a".toByteArray(Charsets.US_ASCII)
    private val RIFF = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP = "WEBP".toByteArray(Charsets.US_ASCII)

    private fun ByteArray.matches(sig: ByteArray): Boolean = matchesAt(0, sig)

    private fun ByteArray.matchesAt(
        off: Int,
        sig: ByteArray,
    ): Boolean {
        if (off + sig.size > size) return false
        for (i in sig.indices) if (this[off + i] != sig[i]) return false
        return true
    }

    private fun u16be(
        d: ByteArray,
        o: Int,
    ) = ((d[o].toInt() and 0xFF) shl 8) or (d[o + 1].toInt() and 0xFF)

    private fun u16le(
        d: ByteArray,
        o: Int,
    ) = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)

    private fun u24le(
        d: ByteArray,
        o: Int,
    ) = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or
        ((d[o + 2].toInt() and 0xFF) shl 16)

    private fun u32be(
        d: ByteArray,
        o: Int,
    ) = ((d[o].toInt() and 0xFF) shl 24) or ((d[o + 1].toInt() and 0xFF) shl 16) or
        ((d[o + 2].toInt() and 0xFF) shl 8) or (d[o + 3].toInt() and 0xFF)

    private fun java.io.InputStream.readNBytesCompat(buf: ByteArray): Int {
        var read = 0
        while (read < buf.size) {
            val n = read(buf, read, buf.size - read)
            if (n < 0) break
            read += n
        }
        return read
    }
}
