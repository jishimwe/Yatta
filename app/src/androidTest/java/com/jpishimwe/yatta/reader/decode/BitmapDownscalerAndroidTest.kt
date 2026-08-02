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
        // Mean is the real discriminator: point-sampling this checkerboard yields 0.0, filtering
        // yields ~127. Variance only has to drop well below the source's ~127.5 — it does not go to
        // zero, because 1000 -> 256 is a non-integer 3.9x reduction and resampling a 1 px
        // checkerboard at a fractional ratio leaves a beat pattern (measured ~43). The old
        // inSampleSize path scored 0 here only because 1000 -> 250 happened to be an exact
        // power-of-two reduction; that was an artefact of this fixture, not better quality.
        assertTrue(
            "a filtered downscale should collapse the variance well below the " +
                "source's $sourceSd, sd was $sd",
            sd < sourceSd / 2,
        )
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
     * The regression guard for the aliasing defect this suite originally found and pinned.
     *
     * `BitmapFactory`'s `inSampleSize` averages for JPEG (DCT-domain scaling) but **point-samples
     * for PNG**, so the old two-pass path returned a *uniformly black* image for this input —
     * mean 0.0 against a source mean of 127.5. That is the aliasing the project's "never
     * nearest-neighbor scale" rule exists to prevent, and screentone-heavy manga in scanlated PNG
     * CBZs is the worst case for it.
     *
     * `downscaleToJpeg` now decodes through `ImageDecoder.setTargetSize`, which filters during
     * decode for every format. **If this test ever fails with a mean near 0, PNG point-sampling has
     * returned — fix the decoder, not the assertion.**
     */
    @Test
    fun pngSourceIsFilteredNotPointSampled() {
        val src =
            DecodeCorpus.writePng(
                DecodeCorpus.checkerboard(1000, 1000),
                File(temp.root, "checker.png"),
            )
        val out = dest()

        assertTrue(downscaleToJpeg(src, out, targetPx = 256))

        val (mean, _) = DecodeCorpus.luminanceStats(BitmapFactory.decodeFile(out.absolutePath))
        assertTrue(
            "a filtered downscale of a 1px checkerboard averages toward mid-grey; mean=$mean " +
                "means pixels are being dropped rather than combined (point-sampling is back)",
            mean in 100.0..155.0,
        )
    }

    /** The stream path must filter identically — it is what every archive source goes through. */
    @Test
    fun pngStreamSourceIsAlsoFiltered() {
        val src =
            DecodeCorpus.writePng(
                DecodeCorpus.checkerboard(1000, 1000),
                File(temp.root, "checker-stream.png"),
            )
        val out = dest("stream.jpg")

        assertTrue(downscaleStreamToJpeg({ src.inputStream() }, out, targetPx = 256))

        val (mean, _) = DecodeCorpus.luminanceStats(BitmapFactory.decodeFile(out.absolutePath))
        assertTrue("stream path should filter too, mean=$mean", mean in 100.0..155.0)
    }

    /**
     * `downscaleStreamToJpeg` now reads its stream **once** (it used to open twice for a separate
     * dimension pass). `RarComicSource` documents relying on repositioning between those two opens,
     * so this pins the looser contract — a caller that can only supply a single read must work.
     */
    @Test
    fun streamIsOpenedExactlyOnce() {
        val src = DecodeCorpus.writePng(DecodeCorpus.banded(800, 600), File(temp.root, "once.png"))
        var opens = 0

        val ok =
            downscaleStreamToJpeg({
                opens++
                src.inputStream()
            }, dest("once.jpg"), targetPx = 200)

        assertTrue(ok)
        assertEquals("the stream should be opened exactly once", 1, opens)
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
