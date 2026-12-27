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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

@OptIn(ExperimentalCoroutinesApi::class)
class FolderComicSourceTest {
    @TempDir
    lateinit var dir: File

    private val sourceFactory =
        SubSamplingSourceFactory { mockk<SubSamplingImageSource>(relaxed = true) }

    /** In-memory provider standing in for the SAF `ContentResolver` enumeration. */
    private class FakeProvider(
        private val pages: Map<String, ByteArray>,
        private val failOn: Set<String> = emptySet(),
        private val signatures: Map<String, String> = emptyMap(),
    ) : FolderPageProvider {
        override fun listNames(): List<String> = pages.keys.toList()

        override fun open(name: String): InputStream {
            if (name in failOn) throw IOException("unreadable: $name")
            return ByteArrayInputStream(pages.getValue(name))
        }

        override fun signature(name: String): String? = signatures[name]
    }

    private fun source(
        pages: Map<String, ByteArray>,
        failOn: Set<String> = emptySet(),
        signatures: Map<String, String> = emptyMap(),
        cache: PageExtractionCache =
            PageExtractionCache(File(dir, "cache"), maxBytes = 100_000_000),
        comicId: String = "test",
    ): FolderComicSource =
        FolderComicSource(
            comicId = comicId,
            provider = FakeProvider(pages, failOn, signatures),
            cache = cache,
            sourceFactory = sourceFactory,
            ioDispatcher = UnconfinedTestDispatcher(),
        )

    @Test
    fun `natural-sorts image children and ignores non-images`() {
        val source =
            source(
                linkedMapOf(
                    "3.png" to Fixtures.png(10, 10),
                    "1.png" to Fixtures.png(10, 10),
                    "2.png" to Fixtures.png(10, 10),
                    "notes.txt" to "x".toByteArray(),
                ),
            )
        assertEquals(3, source.pageCount)
        assertEquals(listOf("1.png", "2.png", "3.png"), source.pageNames())
    }

    @Test
    fun `openPage returns an image with intrinsic size`() =
        runTest {
            val source = source(mapOf("p.png" to Fixtures.png(640, 960)))
            val result = source.openPage(0)
            assertInstanceOf(PageResult.Image::class.java, result)
            assertEquals(IntSize(640, 960), (result as PageResult.Image).page.intrinsicSize)
        }

    @Test
    fun `an unreadable page fails with Corrupt without aborting the comic`() =
        runTest {
            val source =
                source(
                    pages =
                        linkedMapOf(
                            "1.png" to Fixtures.png(10, 10),
                            "2.png" to Fixtures.png(10, 10),
                        ),
                    failOn = setOf("2.png"),
                )
            assertEquals(PageError.Corrupt, (source.openPage(1) as PageResult.Failed).reason)
            // The other page still resolves.
            assertInstanceOf(PageResult.Image::class.java, source.openPage(0))
        }

    @Test
    fun `openPage out of range fails with MissingEntry`() =
        runTest {
            val source = source(mapOf("p.png" to Fixtures.png(10, 10)))
            assertEquals(PageResult.Failed(3, PageError.MissingEntry), source.openPage(3))
        }

    @Test
    fun `recurses into subfolders and orders pages by natural-sorted relative path`() {
        val source =
            source(
                linkedMapOf(
                    "ch02/001.jpg" to Fixtures.png(10, 10),
                    "ch01/002.jpg" to Fixtures.png(10, 10),
                    "ch01/001.jpg" to Fixtures.png(10, 10),
                    "cover.jpg" to Fixtures.png(10, 10),
                    "ch10/001.jpg" to Fixtures.png(10, 10),
                ),
            )
        assertEquals(5, source.pageCount)
        assertEquals(
            listOf("ch01/001.jpg", "ch01/002.jpg", "ch02/001.jpg", "ch10/001.jpg", "cover.jpg"),
            source.pageNames(),
        )
    }

    @Test
    fun `ignores hidden and system entries even when nested`() {
        val source =
            source(
                linkedMapOf(
                    "1.png" to Fixtures.png(10, 10),
                    ".hidden.png" to Fixtures.png(10, 10),
                    "__MACOSX/1.png" to Fixtures.png(10, 10),
                    "ch01/.hidden.png" to Fixtures.png(10, 10),
                    ".thumbnails/1.png" to Fixtures.png(10, 10),
                ),
            )
        assertEquals(1, source.pageCount)
        assertEquals(listOf("1.png"), source.pageNames())
    }

    @Test
    fun `openPage re-extracts instead of serving stale bytes when the entry's signature changes`() =
        runTest {
            val cache = PageExtractionCache(File(dir, "cache"), maxBytes = 100_000_000)
            val sourceV1 =
                source(
                    pages = mapOf("p.png" to Fixtures.png(10, 10)),
                    signatures = mapOf("p.png" to "10-1000"),
                    cache = cache,
                )
            val resultV1 = sourceV1.openPage(0) as PageResult.Image
            assertEquals(IntSize(10, 10), resultV1.page.intrinsicSize)

            // Same comicId + index, but the folder's file changed on disk (new size/mtime) between
            // opens — the cache must not serve the page cached under the old content.
            val sourceV2 =
                source(
                    pages = mapOf("p.png" to Fixtures.png(20, 20)),
                    signatures = mapOf("p.png" to "20-2000"),
                    cache = cache,
                )
            val resultV2 = sourceV2.openPage(0) as PageResult.Image
            assertEquals(IntSize(20, 20), resultV2.page.intrinsicSize)
        }

    @Test
    fun `openPage serves the cached page when the signature is unchanged`() =
        runTest {
            val cache = PageExtractionCache(File(dir, "cache"), maxBytes = 100_000_000)
            val pages = mapOf("p.png" to Fixtures.png(10, 10))
            val signatures = mapOf("p.png" to "10-1000")

            val first = source(pages, signatures = signatures, cache = cache).openPage(0)
            val second = source(pages, signatures = signatures, cache = cache).openPage(0)

            assertEquals(
                (first as PageResult.Image).page.intrinsicSize,
                (second as PageResult.Image).page.intrinsicSize,
            )
        }

    @Test
    fun `pageDimensions swaps width and height for an EXIF-rotated JPEG`() =
        runTest {
            val source =
                source(
                    mapOf("rot.jpg" to Fixtures.jpeg(orientation = 6, width = 800, height = 1200)),
                )
            assertEquals(IntSize(1200, 800), source.pageDimensions(0))
        }
}
