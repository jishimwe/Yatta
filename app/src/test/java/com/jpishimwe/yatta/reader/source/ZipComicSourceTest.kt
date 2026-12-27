package com.jpishimwe.yatta.reader.source

import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.reader.Fixtures
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import me.saket.telephoto.subsamplingimage.SubSamplingImageSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class ZipComicSourceTest {
    @TempDir
    lateinit var dir: File

    private val sourceFactory =
        SubSamplingSourceFactory { mockk<SubSamplingImageSource>(relaxed = true) }

    private fun source(entries: List<Pair<String, ByteArray>>): ZipComicSource {
        val cbz = Fixtures.cbz(File(dir, "comic.cbz"), entries)
        val cache = PageExtractionCache(File(dir, "cache"), maxBytes = 100_000_000)
        return ZipComicSource(
            comicId = "test",
            channelOpener = { Files.newByteChannel(cbz.toPath()) },
            cache = cache,
            sourceFactory = sourceFactory,
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    }

    @Test
    fun `natural-sorts image entries and ignores non-images and directories`() {
        val source =
            source(
                listOf(
                    "page10.png" to Fixtures.png(10, 10),
                    "page2.png" to Fixtures.png(10, 10),
                    "page1.png" to Fixtures.png(10, 10),
                    "ComicInfo.xml" to "<xml/>".toByteArray(),
                ),
            )
        assertEquals(3, source.pageCount)
        assertEquals(listOf("page1.png", "page2.png", "page10.png"), source.entryNames())
    }

    @Test
    fun `openPage returns an image with intrinsic size and extracts the right bytes`() =
        runTest {
            val pngBytes = Fixtures.png(1280, 1920)
            val source = source(listOf("p1.png" to pngBytes))

            val result = source.openPage(0)

            assertInstanceOf(PageResult.Image::class.java, result)
            val page = (result as PageResult.Image).page
            assertEquals(IntSize(1280, 1920), page.intrinsicSize)
            assertEquals(ExifOrientation.Normal, page.orientation)
            assertEquals(0, page.index)
            // Extracted cache file holds exactly the original entry bytes.
            assertEquals(
                pngBytes.toList(),
                File(dir, "cache").resolve("test_0").readBytes().toList(),
            )
        }

    @Test
    fun `openPage applies EXIF orientation from a rotated JPEG`() =
        runTest {
            val source = source(listOf("rot.jpg" to Fixtures.jpeg(orientation = 6)))
            val page = (source.openPage(0) as PageResult.Image).page
            assertEquals(ExifOrientation.Rotate90, page.orientation)
            assertEquals(IntSize(150, 100), page.intrinsicSize)
        }

    @Test
    fun `pageDimensions swaps width and height for an EXIF-rotated JPEG`() =
        runTest {
            val source =
                source(
                    listOf(
                        "rot.jpg" to Fixtures.jpeg(orientation = 6, width = 1600, height = 1000),
                    ),
                )
            assertEquals(IntSize(1000, 1600), source.pageDimensions(0))
        }

    @Test
    fun `openPage out of range fails with MissingEntry`() =
        runTest {
            val source = source(listOf("p1.png" to Fixtures.png(10, 10)))
            val result = source.openPage(5)
            assertEquals(PageResult.Failed(5, PageError.MissingEntry), result)
        }

    @Test
    fun `giant page fails with OverBudget and leaves no cache entry`() =
        runTest {
            val source =
                source(
                    listOf(
                        "small.png" to Fixtures.png(100, 100),
                        "giant.png" to Fixtures.png(20_000, 20_000),
                    ),
                )
            val giantIndex = source.entryNames().indexOf("giant.png")
            val result = source.openPage(giantIndex)
            assertEquals(PageResult.Failed(giantIndex, PageError.OverBudget), result)
            assertEquals(false, File(dir, "cache").resolve("test_$giantIndex").exists())
        }
}
