package com.jpishimwe.yatta.data.scan

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * The bug this guards: a `.cbz` that is actually a RAR/7z scanlation repack was stored as
 * `Comic.format = "CBZ"` (extension-only detection), so metadata write-back later opened it as a
 * ZIP and crashed. [formatStringForMagic] is the pure byte→format-string half of the fix — the
 * Android-coupled read lives in [sniffArchiveFormat], exercised on-device only.
 */
class ArchiveFormatDetectorTest {
    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `PK header maps to CBZ`() {
        assertEquals("CBZ", formatStringForMagic(bytes(0x50, 0x4B, 0x03, 0x04)))
    }

    @Test
    fun `RAR4 header maps to CBR`() {
        assertEquals(
            "CBR",
            formatStringForMagic(bytes(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)),
        )
    }

    @Test
    fun `RAR5 header also maps to CBR — unreadable in-app but still not a ZIP`() {
        assertEquals(
            "CBR",
            formatStringForMagic(bytes(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)),
        )
    }

    @Test
    fun `7z header maps to CB7`() {
        assertEquals(
            "CB7",
            formatStringForMagic(bytes(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)),
        )
    }

    @Test
    fun `PDF header maps to PDF`() {
        assertEquals("PDF", formatStringForMagic(bytes(0x25, 0x50, 0x44, 0x46, 0x2D)))
    }

    @Test
    fun `unrecognised or too-short header returns null so the caller falls back to extension`() {
        assertNull(formatStringForMagic(bytes(0x00, 0x01, 0x02, 0x03)))
        assertNull(formatStringForMagic(bytes(0x50, 0x4B)))
        assertNull(formatStringForMagic(null))
    }
}
