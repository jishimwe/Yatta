package com.jpishimwe.yatta.reader.decode

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.reader.DecodeCorpus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * Cross-validates the app's hand-rolled [ExifOrientationReader] against **real** EXIF bytes written
 * by `androidx.exifinterface` into a **real, decodable** JPEG — the gap the JVM `ExifOrientationReaderTest`
 * leaves open. That suite only proves the parser against hand-built APP1 segments (`reader/Fixtures.kt`),
 * which carry no decodable pixel data by its own KDoc's admission; a hand-built header can silently
 * diverge from what a real encoder emits (segment padding, marker ordering, multi-entry IFDs, etc.)
 * without either suite noticing. This is that missing cross-check.
 */
@RunWith(AndroidJUnit4::class)
class ExifOrientationReaderAndroidTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun jpegWithOrientation(
        orientation: Int,
        name: String = "o$orientation.jpg",
    ): File =
        DecodeCorpus.writeJpegWithExifOrientation(
            DecodeCorpus.banded(200, 300),
            File(temp.root, name),
            orientation,
        )

    @Test
    fun readsNormalOrientationFromARealEncoder() {
        val file = jpegWithOrientation(orientation = 1)
        assertEquals(ExifOrientation.Normal, ExifOrientationReader.read(file))
    }

    @Test
    fun readsRotate180FromARealEncoder() {
        val file = jpegWithOrientation(orientation = 3)
        assertEquals(ExifOrientation.Rotate180, ExifOrientationReader.read(file))
    }

    @Test
    fun readsRotate90FromARealEncoder() {
        val file = jpegWithOrientation(orientation = 6)
        assertEquals(ExifOrientation.Rotate90, ExifOrientationReader.read(file))
    }

    @Test
    fun readsRotate270FromARealEncoder() {
        val file = jpegWithOrientation(orientation = 8)
        assertEquals(ExifOrientation.Rotate270, ExifOrientationReader.read(file))
    }

    /** A real JPEG with no EXIF segment at all (never touched by `ExifInterface`) reads Normal. */
    @Test
    fun aRealJpegWithNoExifSegmentReadsNormal() {
        val file =
            DecodeCorpus.writeJpeg(
                DecodeCorpus.solid(100, 100),
                File(temp.root, "plain.jpg"),
            )
        assertEquals(ExifOrientation.Normal, ExifOrientationReader.read(file))
    }

    /** A real, non-JPEG image (PNG) must not be mistaken for a JPEG with orientation data. */
    @Test
    fun aRealPngReadsNormal() {
        val file = DecodeCorpus.writePng(DecodeCorpus.solid(100, 100), File(temp.root, "plain.png"))
        assertEquals(ExifOrientation.Normal, ExifOrientationReader.read(file))
    }
}
