package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.reader.Fixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File

class ImageHeaderReaderTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `reads PNG dimensions`() {
        assertEquals(ImageSize(1280, 1920), ImageHeaderReader.read(Fixtures.png(1280, 1920)))
    }

    @Test
    fun `reads JPEG dimensions from SOF`() {
        assertEquals(
            ImageSize(800, 1200),
            ImageHeaderReader.read(Fixtures.jpeg(1, width = 800, height = 1200)),
        )
    }

    @Test
    fun `reads GIF dimensions`() {
        assertEquals(ImageSize(640, 480), ImageHeaderReader.read(Fixtures.gif(640, 480)))
    }

    @Test
    fun `reads extended WebP dimensions`() {
        assertEquals(ImageSize(2000, 3000), ImageHeaderReader.read(Fixtures.webp(2000, 3000)))
    }

    @Test
    fun `returns null for unknown format`() {
        assertNull(ImageHeaderReader.read(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)))
    }

    @Test
    fun `exposes longest edge and pixel count`() {
        val size = ImageSize(100, 250)
        assertEquals(250, size.longestEdge)
        assertEquals(25_000L, size.pixels)
    }

    @Test
    fun `ImageSize oriented swaps dimensions for all swapping EXIF orientations`() {
        val raw = ImageSize(100, 250)
        val swapped = ImageSize(250, 100)
        for (orientation in ExifOrientation.entries) {
            val expected = if (orientation.swapsDimensions) swapped else raw
            assertEquals(expected, raw.oriented(orientation), "mismatch for $orientation")
        }
    }

    @Test
    fun `readOriented swaps JPEG dimensions according to EXIF orientation`() {
        assertEquals(
            ImageSize(150, 100),
            ImageHeaderReader.readOriented(
                Fixtures.jpeg(orientation = 6, width = 100, height = 150),
            ),
        )
        assertEquals(
            ImageSize(150, 100),
            ImageHeaderReader.readOriented(
                Fixtures.jpeg(orientation = 8, width = 100, height = 150),
            ),
        )
        assertEquals(
            ImageSize(100, 150),
            ImageHeaderReader.readOriented(
                Fixtures.jpeg(orientation = 3, width = 100, height = 150),
            ),
        )
        assertEquals(
            ImageSize(100, 150),
            ImageHeaderReader.readOriented(
                Fixtures.jpeg(orientation = 1, width = 100, height = 150),
            ),
        )
        assertEquals(
            ImageSize(640, 480),
            ImageHeaderReader.readOriented(Fixtures.png(640, 480)),
        )
    }

    @Test
    fun `read file and readOriented handle JPEG whose APP1 segment exceeds 64 bytes`() {
        val base = Fixtures.jpeg(orientation = 6, width = 100, height = 150)
        val paddingPayload = ByteArray(256)
        val segLen = paddingPayload.size + 2
        val padded =
            ByteArrayOutputStream()
                .apply {
                    write(base, 0, 2) // SOI
                    write(byteArrayOf(0xFF.toByte(), 0xE2.toByte())) // APP2 padding before EXIF/SOF
                    write(byteArrayOf((segLen ushr 8).toByte(), segLen.toByte()))
                    write(paddingPayload)
                    write(base, 2, base.size - 2)
                }.toByteArray()
        val file = File(dir, "padded.jpg").apply { writeBytes(padded) }

        assertEquals(ImageSize(100, 150), ImageHeaderReader.read(file))
        assertEquals(
            ImageSize(150, 100),
            padded.inputStream().use { ImageHeaderReader.readOriented(it) },
        )
    }
}
