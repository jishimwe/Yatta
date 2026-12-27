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

    @Test
    fun `transform decomposition matches EXIF 2_32 for all 8 orientations`() {
        // Canonical 2x2 image corners: top-left=1, top-right=2, bottom-left=3, bottom-right=4.
        // Applying horizontal flip first, then clockwise rotation by rotationDegrees, must place
        // each EXIF orientation's origin corner at the expected visual position.
        val expected =
            mapOf(
                ExifOrientation.Normal to listOf(1, 2, 3, 4),
                ExifOrientation.FlipHorizontal to listOf(2, 1, 4, 3),
                ExifOrientation.Rotate180 to listOf(4, 3, 2, 1),
                ExifOrientation.FlipVertical to listOf(3, 4, 1, 2),
                ExifOrientation.Transpose to listOf(1, 3, 2, 4),
                ExifOrientation.Rotate90 to listOf(3, 1, 4, 2),
                ExifOrientation.Transverse to listOf(4, 2, 3, 1),
                ExifOrientation.Rotate270 to listOf(2, 4, 1, 3),
            )
        val expectedSwap =
            setOf(
                ExifOrientation.Transpose,
                ExifOrientation.Rotate90,
                ExifOrientation.Transverse,
                ExifOrientation.Rotate270,
            )

        assertEquals(ExifOrientation.entries.toSet(), expected.keys)
        for ((orientation, expectedGrid) in expected) {
            assertEquals(
                orientation in expectedSwap,
                orientation.swapsDimensions,
                "swapsDimensions mismatch for $orientation",
            )
            assertEquals(
                expectedGrid,
                applyCornerTransform(
                    isFlippedHorizontally = orientation.isFlippedHorizontally,
                    rotationDegrees = orientation.rotationDegrees,
                ),
                "transform mismatch for $orientation",
            )
        }
    }

    private fun applyCornerTransform(
        isFlippedHorizontally: Boolean,
        rotationDegrees: Int,
    ): List<Int> {
        var grid = listOf(1, 2, 3, 4) // [TL, TR, BL, BR]
        if (isFlippedHorizontally) {
            grid = listOf(grid[1], grid[0], grid[3], grid[2])
        }
        repeat(rotationDegrees / 90) {
            // 90° clockwise: new TL = old BL, new TR = old TL, new BL = old BR, new BR = old TR
            grid = listOf(grid[2], grid[0], grid[3], grid[1])
        }
        return grid
    }

    private fun ExifOrientationReader.read(bytes: ByteArray) = read(bytes.inputStream())
}
