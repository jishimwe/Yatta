package com.jpishimwe.yatta.reader

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets.US_ASCII
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-JVM fixtures for the engine corpus: minimal-but-valid image **headers** (enough for dimension
 * and EXIF reading; no decodable pixel data is required because decode is telephoto's job and is
 * mocked) and CBZ archives. Lets the 1a-i gate run without Android.
 */
object Fixtures {
    private fun be(v: Int) =
        byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    private fun le16(v: Int) = byteArrayOf((v and 0xFF).toByte(), ((v ushr 8) and 0xFF).toByte())

    private fun le24(v: Int) =
        byteArrayOf(
            (v and 0xFF).toByte(),
            ((v ushr 8) and 0xFF).toByte(),
            ((v ushr 16) and 0xFF).toByte(),
        )

    /** Minimal PNG: signature + IHDR carrying [width]/[height]. */
    fun png(
        width: Int,
        height: Int,
    ): ByteArray =
        ByteArrayOutputStream()
            .apply {
                write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
                write(be(13))
                write("IHDR".toByteArray(US_ASCII))
                write(be(width))
                write(be(height))
                write(byteArrayOf(8, 2, 0, 0, 0))
            }.toByteArray()

    /** Minimal GIF89a header carrying logical-screen [width]/[height]. */
    fun gif(
        width: Int,
        height: Int,
    ): ByteArray =
        ByteArrayOutputStream()
            .apply {
                write("GIF89a".toByteArray(US_ASCII))
                write(le16(width))
                write(le16(height))
                write(byteArrayOf(0, 0, 0))
            }.toByteArray()

    /** Minimal extended-WebP (VP8X) header carrying canvas [width]/[height]. */
    fun webp(
        width: Int,
        height: Int,
    ): ByteArray =
        ByteArrayOutputStream()
            .apply {
                write("RIFF".toByteArray(US_ASCII))
                write(be(0)) // file size — ignored by the header reader
                write("WEBP".toByteArray(US_ASCII))
                write("VP8X".toByteArray(US_ASCII))
                write(be(10)) // chunk size
                write(byteArrayOf(0, 0, 0, 0)) // flags + reserved
                write(le24(width - 1))
                write(le24(height - 1))
            }.toByteArray()

    /** The 6-byte EXIF identifier "Exif" + two NUL bytes that precedes the TIFF block in APP1. */
    private val EXIF_ID = "Exif".toByteArray(US_ASCII) + byteArrayOf(0x00, 0x00)

    /**
     * Minimal JPEG: SOI + an EXIF APP1 segment carrying [orientation] + an SOF0 carrying
     * [width]/[height] + EOI. Big-endian ("MM") TIFF.
     */
    fun jpeg(
        orientation: Int,
        width: Int = 100,
        height: Int = 150,
    ): ByteArray =
        ByteArrayOutputStream()
            .apply {
                write(byteArrayOf(0xFF.toByte(), 0xD8.toByte())) // SOI

                val tiff =
                    ByteArrayOutputStream()
                        .apply {
                            write("MM".toByteArray(US_ASCII)) // big-endian
                            write(byteArrayOf(0x00, 0x2A))
                            write(be(8)) // IFD0 at offset 8
                            write(byteArrayOf(0x00, 0x01)) // one entry
                            write(byteArrayOf(0x01, 0x12)) // tag: Orientation
                            write(byteArrayOf(0x00, 0x03)) // type: SHORT
                            write(be(1)) // count
                            // value field: big-endian SHORT in the first two bytes
                            write(byteArrayOf(0x00, orientation.toByte(), 0x00, 0x00))
                            write(be(0)) // next IFD
                        }.toByteArray()
                val payload = EXIF_ID + tiff
                write(byteArrayOf(0xFF.toByte(), 0xE1.toByte())) // APP1
                write(be(payload.size + 2).copyOfRange(2, 4)) // 2-byte big-endian length
                write(payload)

                write(byteArrayOf(0xFF.toByte(), 0xC0.toByte())) // SOF0
                write(byteArrayOf(0x00, 0x11)) // length 17
                write(byteArrayOf(0x08)) // precision
                write(byteArrayOf((height ushr 8).toByte(), height.toByte()))
                write(byteArrayOf((width ushr 8).toByte(), width.toByte()))
                write(byteArrayOf(0x03)) // components
                write(ByteArray(9)) // component data

                write(byteArrayOf(0xFF.toByte(), 0xD9.toByte())) // EOI
            }.toByteArray()

    /** Writes [entries] (name → bytes) into a CBZ (ZIP) at [target] and returns it. */
    fun cbz(
        target: File,
        entries: List<Pair<String, ByteArray>>,
    ): File {
        ZipOutputStream(target.outputStream()).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return target
    }
}
