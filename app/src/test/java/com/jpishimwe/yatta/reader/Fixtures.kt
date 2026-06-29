package com.jpishimwe.yatta.reader

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets.US_ASCII
import java.util.zip.CRC32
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

    private fun le32(v: Int) =
        byteArrayOf(
            (v and 0xFF).toByte(),
            ((v ushr 8) and 0xFF).toByte(),
            ((v ushr 16) and 0xFF).toByte(),
            ((v ushr 24) and 0xFF).toByte(),
        )

    /** CRC16/ARC (polynomial 0x8005, reflected = 0xA001, init 0x0000) used for RAR4 block headers. */
    private fun crc16(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            var byte = b.toInt() and 0xFF
            repeat(8) {
                val mix = (crc xor byte) and 1
                crc = crc ushr 1
                if (mix != 0) crc = crc xor 0xA001
                byte = byte ushr 1
            }
        }
        return crc and 0xFFFF
    }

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

    /**
     * Writes [entries] (name → bytes) into a CB7 (7z) at [target] and returns it.
     * Uses [SevenZOutputFile] from Commons Compress (default LZMA2 compression).
     */
    fun sevenZ(
        target: File,
        entries: List<Pair<String, ByteArray>>,
    ): File {
        SevenZOutputFile(target).use { szof ->
            for ((name, data) in entries) {
                val entry = SevenZArchiveEntry().apply { this.name = name }
                szof.putArchiveEntry(entry)
                szof.write(data)
                szof.closeArchiveEntry()
            }
        }
        return target
    }

    /**
     * Writes [entries] (name → bytes) into a CBT (TAR) at [target] and returns it.
     * Uses [TarArchiveOutputStream] from Commons Compress.
     */
    fun tar(
        target: File,
        entries: List<Pair<String, ByteArray>>,
    ): File {
        TarArchiveOutputStream(target.outputStream()).use { taos ->
            for ((name, data) in entries) {
                val entry = TarArchiveEntry(name)
                entry.size = data.size.toLong()
                taos.putArchiveEntry(entry)
                taos.write(data)
                taos.closeArchiveEntry()
            }
        }
        return target
    }

    /**
     * Builds a minimal but valid RAR4 archive at [target] using STORE (no compression).
     *
     * RAR4 block headers contain CRC16/ARC checksums that junrar validates on open; this builder
     * computes them correctly using [crc16]. Each entry is stored uncompressed so the FILE_CRC
     * (a standard CRC32) covers the raw bytes unchanged.
     */
    fun rar4(
        target: File,
        entries: List<Pair<String, ByteArray>>,
    ): File {
        val baos = ByteArrayOutputStream()

        // Signature
        baos.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00))

        // Archive header (HEAD_TYPE = 0x73, HEAD_SIZE = 13)
        writeBlock(baos) {
            write(byteArrayOf(0x73)) // HEAD_TYPE
            write(byteArrayOf(0x00, 0x00)) // HEAD_FLAGS (no special flags)
            write(le16(13)) // HEAD_SIZE = 2(CRC)+1(TYPE)+2(FLAGS)+2(SIZE)+2(RES1)+4(RES2)
            write(byteArrayOf(0x00, 0x00)) // RESERVED1
            write(byteArrayOf(0x00, 0x00, 0x00, 0x00)) // RESERVED2
        }

        // File entries (HEAD_TYPE = 0x74, METHOD = 0x30 = STORE)
        for ((name, data) in entries) {
            val nameBytes = name.toByteArray(US_ASCII)
            val fileCrc32 = CRC32().also { it.update(data) }.value.toInt()
            val headSize = 32 + nameBytes.size

            writeBlock(baos) {
                write(byteArrayOf(0x74)) // HEAD_TYPE
                write(byteArrayOf(0x00, 0x00)) // HEAD_FLAGS
                write(le16(headSize)) // HEAD_SIZE
                write(le32(data.size)) // PACK_SIZE
                write(le32(data.size)) // UNP_SIZE
                write(byteArrayOf(0x00)) // HOST_OS (DOS)
                write(le32(fileCrc32)) // FILE_CRC
                write(byteArrayOf(0x00, 0x00, 0x00, 0x00)) // FTIME
                write(byteArrayOf(0x14)) // UNP_VER (2.0)
                write(byteArrayOf(0x30)) // METHOD (STORE)
                write(le16(nameBytes.size)) // NAME_SIZE
                write(byteArrayOf(0x20, 0x00, 0x00, 0x00)) // ATTR (archive bit)
                write(nameBytes) // NAME
            }
            baos.write(data) // file data follows the header
        }

        // End of archive — junrar validates HEAD_CRC==0x3DC4, HEAD_FLAGS==0x4000, HEAD_SIZE==7
        // by hardcoded check in EndArcHeader.isValid(); write the canonical 7-byte sequence.
        baos.write(byteArrayOf(0xC4.toByte(), 0x3D, 0x7B, 0x00, 0x40, 0x07, 0x00))

        target.writeBytes(baos.toByteArray())
        return target
    }

    /** Writes a CRC16-prefixed block. The [build] lambda writes the block body (starting at HEAD_TYPE). */
    private fun writeBlock(
        out: ByteArrayOutputStream,
        build: ByteArrayOutputStream.() -> Unit,
    ) {
        val body = ByteArrayOutputStream().apply(build).toByteArray()
        out.write(le16(crc16(body)))
        out.write(body)
    }
}
