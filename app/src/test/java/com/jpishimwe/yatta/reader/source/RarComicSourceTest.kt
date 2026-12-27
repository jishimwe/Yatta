package com.jpishimwe.yatta.reader.source

import androidx.compose.ui.unit.IntSize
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
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class RarComicSourceTest {
    @TempDir
    lateinit var dir: File

    private val sourceFactory =
        SubSamplingSourceFactory { mockk<SubSamplingImageSource>(relaxed = true) }

    private fun source(entries: List<Pair<String, ByteArray>>): RarComicSource {
        val rarBytes = Fixtures.rar4(File(dir, "comic.cbr"), entries).readBytes()
        val cache = PageExtractionCache(File(dir, "cache"), maxBytes = 100_000_000)
        return RarComicSource(
            comicId = "test",
            // An in-memory seekable channel holds no file handle, so @TempDir cleanup succeeds.
            channelOpener = { SeekableInMemoryByteChannel(rarBytes) },
            cache = cache,
            sourceFactory = sourceFactory,
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    }

    @Test
    fun `natural-sorts image entries and ignores non-images`() {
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
            assertEquals(0, page.index)
            assertEquals(
                pngBytes.toList(),
                File(dir, "cache").resolve("test_0").readBytes().toList(),
            )
        }

    @Test
    fun `openPage out of range fails with MissingEntry`() =
        runTest {
            val source = source(listOf("p1.png" to Fixtures.png(10, 10)))
            val result = source.openPage(5)
            assertEquals(PageResult.Failed(5, PageError.MissingEntry), result)
        }

    @Test
    fun `pageDimensions returns correct width and height`() =
        runTest {
            val source = source(listOf("p1.png" to Fixtures.png(800, 1200)))
            assertEquals(IntSize(800, 1200), source.pageDimensions(0))
        }

    @Test
    fun `pageDimensions swaps width and height for an EXIF-rotated JPEG`() =
        runTest {
            val source =
                source(
                    listOf("rot.jpg" to Fixtures.jpeg(orientation = 6, width = 800, height = 1200)),
                )
            assertEquals(IntSize(1200, 800), source.pageDimensions(0))
        }

    @Test
    fun `pageDimensions out of range returns null`() =
        runTest {
            val source = source(listOf("p1.png" to Fixtures.png(10, 10)))
            assertNull(source.pageDimensions(99))
        }

    @Test
    fun `metadata reads title and series from ComicInfo_xml`() =
        runTest {
            val xml =
                """
                <ComicInfo>
                <Title>Rar Comic</Title>
                <Series>Rar Series</Series>
                </ComicInfo>
                """.trimIndent().toByteArray()
            val source =
                source(
                    listOf(
                        "page1.png" to Fixtures.png(10, 10),
                        "ComicInfo.xml" to xml,
                    ),
                )
            val meta = source.metadata()
            assertEquals("Rar Comic", meta.title)
            assertEquals("Rar Series", meta.series)
        }
}
