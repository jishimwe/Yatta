package com.jpishimwe.yatta.reader.decode

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.reader.DecodeCorpus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File

/**
 * The first tests in this project to push a real pixel through [BitmapFactory]. The JVM suite mocks
 * decode entirely (see `reader/Fixtures.kt`'s KDoc), so sample-size selection, aspect preservation
 * and — most importantly — **resampling quality** were until now unverified, in a product whose
 * stated rule is "never nearest-neighbor scale".
 */
@RunWith(AndroidJUnit4::class)
class BitmapDownscalerAndroidTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun dest(name: String = "out.jpg") = File(temp.root, name)

    @Test
    fun downscalesToTargetWidthAndPreservesAspect() {
        val src = DecodeCorpus.writePng(DecodeCorpus.solid(1000, 500), File(temp.root, "src.png"))
        val out = dest()

        assertTrue(downscaleToJpeg(src, out, targetPx = 256))

        val decoded = BitmapFactory.decodeFile(out.absolutePath)
        assertNotNull("downscaled output must be a decodable JPEG", decoded)
        assertEquals(256, decoded.width)
        // 1000x500 is 2:1, so a 256-wide result must be 128 tall.
        assertEquals(128, decoded.height)
    }

    @Test
    fun doesNotUpscaleASourceSmallerThanTheTarget() {
        val src = DecodeCorpus.writePng(DecodeCorpus.solid(100, 50), File(temp.root, "small.png"))
        val out = dest()

        assertTrue(downscaleToJpeg(src, out, targetPx = 256))

        val decoded = BitmapFactory.decodeFile(out.absolutePath)
        assertEquals("a small source must pass through at its own size", 100, decoded.width)
        assertEquals(50, decoded.height)
    }

    /**
     * A 1-pixel checkerboard is the resampling probe: mean luminance 127.5, sd 127.5. A downscale
     * that *averages* collapses it toward flat mid-grey (mean stays ~127, sd drops). A downscale
     * that *point-samples* keeps whichever pixels it lands on — and on a `(x + y) % 2` checkerboard,
     * taking every Nth pixel in both axes selects only even-sum coordinates, i.e. pure black.
     *
     * For a JPEG source the whole pipeline is correct: libjpeg scales in the DCT domain, so
     * `inSampleSize` averages rather than drops pixels.
     */
    @Test
    fun jpegSourceIsAveragedNotPointSampled() {
        val checker = DecodeCorpus.checkerboard(1000, 1000)
        val (_, sourceSd) = DecodeCorpus.luminanceStats(checker)
        assertTrue("sanity: checkerboard source should be maximally noisy", sourceSd > 100.0)

        val src = DecodeCorpus.writeJpeg(checker, File(temp.root, "checker.jpg"), quality = 100)
        val out = dest()
        assertTrue(downscaleToJpeg(src, out, targetPx = 256))

        val (mean, sd) = DecodeCorpus.luminanceStats(BitmapFactory.decodeFile(out.absolutePath))
        assertTrue(
            "averaged checkerboard should sit near mid-grey, was $mean",
            mean in 100.0..155.0,
        )
        assertTrue("a filtered downscale should collapse the variance, sd was $sd", sd < 40.0)
    }

    /**
     * The bilinear stage on its own is sound: with `targetPx` above half the source width no
     * subsampling happens, `Bitmap.createScaledBitmap(filter = true)` does all the work, and the
     * mean survives.
     */
    @Test
    fun bilinearStageFiltersWhenNoSubsamplingOccurs() {
        val src =
            DecodeCorpus.writePng(
                DecodeCorpus.checkerboard(1000, 1000),
                File(temp.root, "c.png"),
            )
        val out = dest()

        assertTrue(downscaleToJpeg(src, out, targetPx = 600))

        val (mean, _) = DecodeCorpus.luminanceStats(BitmapFactory.decodeFile(out.absolutePath))
        assertTrue(
            "bilinear-only downscale should preserve mean luminance, was $mean",
            mean in 100.0..155.0,
        )
    }

    /**
     * **Documents a known fidelity defect — this test asserts the buggy behaviour on purpose.**
     *
     * `BitmapFactory`'s `inSampleSize` averages for JPEG (DCT-domain scaling) but **point-samples
     * for PNG**. So whenever a PNG page is reduced by 2× or more, `downscaleStreamToJpeg` drops
     * pixels instead of filtering them, which is exactly the aliasing/moiré the project's "never
     * nearest-neighbor scale" rule exists to prevent — and screentone-heavy manga is the worst case
     * for it. PNG pages are common in scanlated CBZs, so this is not a hypothetical path.
     *
     * Measured on a 1000×1000 checkerboard at `targetPx = 256` (`inSampleSize = 4`): the result is
     * **uniformly opaque black**, mean 0.0. The same source as JPEG yields a correct flat grey.
     *
     * Fixing it is a real trade-off, not an oversight, which is why this test pins the current
     * behaviour rather than pre-empting a decision: decoding at a less aggressive sample size so the
     * filtered `createScaledBitmap` stage does the final reduction costs roughly 4× the intermediate
     * bitmap — trivial for a 256 px thumbnail, ~59 MB for a 960 px cover thumbnail, against a
     * pipeline whose whole reason for using `inSampleSize` is OOM avoidance (see Page Thumbnails v2).
     *
     * **When that decision is made, this test should start failing. Replace it, don't relax it.**
     */
    @Test
    fun pngSourceIsPointSampledBySubsampling_knownFidelityDefect() {
        val src =
            DecodeCorpus.writePng(
                DecodeCorpus.checkerboard(1000, 1000),
                File(temp.root, "checker.png"),
            )
        val out = dest()

        assertTrue(downscaleToJpeg(src, out, targetPx = 256))

        val (mean, sd) = DecodeCorpus.luminanceStats(BitmapFactory.decodeFile(out.absolutePath))
        assertEquals(
            "PNG subsampling is expected to point-sample a checkerboard to pure black; " +
                "a non-zero mean ($mean) means the pipeline now filters — good news, update this test",
            0.0,
            mean,
            1.0,
        )
        assertEquals("point-sampled output is uniform", 0.0, sd, 1.0)
    }

    @Test
    fun decodesRealJpegAndWebpSources() {
        val jpeg = DecodeCorpus.writeJpeg(DecodeCorpus.banded(800, 600), File(temp.root, "s.jpg"))
        val webp = DecodeCorpus.writeWebp(DecodeCorpus.banded(800, 600), File(temp.root, "s.webp"))

        val fromJpeg = dest("a.jpg")
        val fromWebp = dest("b.jpg")
        assertTrue(downscaleToJpeg(jpeg, fromJpeg, targetPx = 200))
        assertTrue(downscaleToJpeg(webp, fromWebp, targetPx = 200))

        assertEquals(200, BitmapFactory.decodeFile(fromJpeg.absolutePath).width)
        assertEquals(200, BitmapFactory.decodeFile(fromWebp.absolutePath).width)
    }

    @Test
    fun returnsFalseForGarbageInsteadOfThrowing() {
        val garbage = ByteArray(4096) { (it * 31).toByte() }
        val ok =
            downscaleStreamToJpeg(
                openStream = { ByteArrayInputStream(garbage) },
                dest = dest(),
            )
        assertFalse("undecodable input must fail softly, not throw", ok)
    }

    @Test
    fun returnsFalseForAnEmptyStream() {
        val ok =
            downscaleStreamToJpeg(
                openStream = { ByteArrayInputStream(ByteArray(0)) },
                dest = dest(),
            )
        assertFalse(ok)
    }

    @Test
    fun returnsFalseForATruncatedImage() {
        val src = DecodeCorpus.writeJpeg(DecodeCorpus.banded(800, 600), File(temp.root, "t.jpg"))
        DecodeCorpus.truncate(src, 64)

        assertFalse("a truncated JPEG must not produce a thumbnail", downscaleToJpeg(src, dest()))
    }
}
