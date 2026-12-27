package com.jpishimwe.yatta.reader.decode

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.reader.DecodeCorpus
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * [SpreadCompositor] against two **real** decoded bitmaps — nothing before this suite ever pushed a
 * real pixel through the stitch path. Reading order (LTR/RTL) is proven by decoding the composited
 * PNG and sampling pixels on each half: [SpreadCompositor.stitch] itself has no notion of "reading
 * direction," it just places whatever it is handed as `leftFile`/`rightFile` on the left/right — the
 * direction swap happens one layer up, in [com.jpishimwe.yatta.ui.reader.SpreadSlot.displayIndices]
 * (already unit-tested in `SpreadLayoutTest`). This suite proves the compositor honours whichever
 * order it's given, which is what makes that upstream swap actually visible on screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SpreadCompositorAndroidTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun cacheRoot() = File(temp.root, "cache")

    private fun compositor(): SpreadCompositor =
        SpreadCompositor(
            cache = PageExtractionCache(cacheRoot(), maxBytes = 100_000_000),
            budget = MemoryBudget(maxPageDimensionPx = 4000, maxDiskCacheBytes = 100_000_000),
            sourceFactory = FileSubSamplingSourceFactory(),
            ioDispatcher = UnconfinedTestDispatcher(),
        )

    private fun redPage() =
        DecodeCorpus.writePng(DecodeCorpus.solid(200, 300, Color.RED), File(temp.root, "red.png"))

    private fun bluePage() =
        DecodeCorpus.writePng(DecodeCorpus.solid(200, 300, Color.BLUE), File(temp.root, "blue.png"))

    /** Decodes the composited spread PNG this compositor instance wrote for [comicId]/[left]/[right]. */
    private fun decodeStitched(
        comicId: String,
        left: Int,
        right: Int,
    ) = BitmapFactory.decodeFile(File(cacheRoot(), "${comicId}_sp_${left}_$right").absolutePath)

    @Test
    fun compositesTwoRealBitmapsSideBySideAtCombinedDimensions() =
        runTest {
            val result = compositor().stitch("c", 0, 1, redPage(), bluePage())

            assertTrue("expected a real composited image, got $result", result is PageResult.Image)
            val decoded = decodeStitched("c", 0, 1)
            assertEquals("combined width = left + right", 400, decoded.width)
            assertEquals("combined height = max(left, right)", 300, decoded.height)
        }

    @Test
    fun ltrPlacesTheGivenLeftFileOnTheLeft() =
        runTest {
            // Production wiring: SpreadSlot.displayIndices(Ltr) passes (left, right) straight through.
            compositor().stitch("ltr", 0, 1, redPage(), bluePage())

            val decoded = decodeStitched("ltr", 0, 1)
            assertEquals(
                "left half must be the file passed as leftFile",
                Color.RED,
                decoded.getPixel(50, 150),
            )
            assertEquals(
                "right half must be the file passed as rightFile",
                Color.BLUE,
                decoded.getPixel(350, 150),
            )
        }

    @Test
    fun rtlPlacementFollowsWhicheverFileArrivesAsLeft() =
        runTest {
            // Production wiring: SpreadSlot.displayIndices(Rtl) swaps to (right, left) before calling
            // stitch — simulated here by handing the blue page in as leftFile.
            compositor().stitch("rtl", 1, 0, bluePage(), redPage())

            val decoded = decodeStitched("rtl", 1, 0)
            assertEquals(
                "RTL: the swapped-in leftFile still lands on the left",
                Color.BLUE,
                decoded.getPixel(50, 150),
            )
            assertEquals(
                "RTL: the swapped-in rightFile still lands on the right",
                Color.RED,
                decoded.getPixel(350, 150),
            )
        }

    @Test
    fun aSingleSidedSpreadRendersJustThatPage() =
        runTest {
            val result = compositor().stitch("cover", 0, -1, redPage(), null)

            assertTrue(result is PageResult.Image)
            val decoded = decodeStitched("cover", 0, -1)
            assertEquals(200, decoded.width)
            assertEquals(300, decoded.height)
        }

    @Test
    fun bothSidesMissingFailsWithoutCrashing() =
        runTest {
            val result = compositor().stitch("none", 0, 1, null, null)

            assertEquals(PageResult.Failed(0, PageError.MissingEntry), result)
        }

    @Test
    fun stitchedSpreadAppliesExifOrientationToRotatedJpeg() =
        runTest {
            val bitmap = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.save()
            canvas.clipRect(0, 0, 200, 150)
            canvas.drawColor(Color.RED)
            canvas.restore()
            canvas.save()
            canvas.clipRect(0, 150, 200, 300)
            canvas.drawColor(Color.BLUE)
            canvas.restore()
            val rotated =
                DecodeCorpus.writeJpegWithExifOrientation(
                    bitmap,
                    File(temp.root, "rot.jpg"),
                    orientation = 6,
                )

            val result = compositor().stitch("rot", 0, -1, rotated, null)

            assertTrue("expected a real composited image, got $result", result is PageResult.Image)
            val decoded = decodeStitched("rot", 0, -1)
            assertEquals("90° CW swaps width and height", 300, decoded.width)
            assertEquals("90° CW swaps width and height", 200, decoded.height)
            // Top half (RED) rotated 90° CW lands on the right; bottom half (BLUE) lands on the left.
            val leftPx = decoded.getPixel(50, 100)
            val rightPx = decoded.getPixel(250, 100)
            assertTrue(
                "left side should be near-BLUE after 90° CW rotation, got " +
                    Integer.toHexString(leftPx),
                Color.blue(leftPx) > 200 && Color.red(leftPx) < 55,
            )
            assertTrue(
                "right side should be near-RED after 90° CW rotation, got " +
                    Integer.toHexString(rightPx),
                Color.red(rightPx) > 200 && Color.blue(rightPx) < 55,
            )
        }
}
