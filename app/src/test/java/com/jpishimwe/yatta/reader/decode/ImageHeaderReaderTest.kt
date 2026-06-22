package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.reader.Fixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ImageHeaderReaderTest {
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
}
