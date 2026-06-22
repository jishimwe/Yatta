package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.reader.Fixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ExifOrientationReaderTest {
    @Test
    fun `reads normal orientation`() {
        assertEquals(
            ExifOrientation.Normal,
            ExifOrientationReader.read(Fixtures.jpeg(orientation = 1)),
        )
    }

    @Test
    fun `reads rotate-90 orientation`() {
        assertEquals(
            ExifOrientation.Rotate90,
            ExifOrientationReader.read(Fixtures.jpeg(orientation = 6)),
        )
    }

    @Test
    fun `reads rotate-270 orientation`() {
        assertEquals(
            ExifOrientation.Rotate270,
            ExifOrientationReader.read(Fixtures.jpeg(orientation = 8)),
        )
    }

    @Test
    fun `non-JPEG returns normal`() {
        assertEquals(ExifOrientation.Normal, ExifOrientationReader.read(Fixtures.png(10, 10)))
    }

    private fun ExifOrientationReader.read(bytes: ByteArray) = read(bytes.inputStream())
}
