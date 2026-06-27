package com.jpishimwe.yatta.reader.source

import android.graphics.Bitmap
import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.MemoryBudget
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import me.saket.telephoto.subsamplingimage.SubSamplingImageSource
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.OutputStream

class PdfComicSourceTest {
    @TempDir
    lateinit var tempDir: File

    private val renderer = mockk<PdfDocumentRenderer>()
    private val sourceFactory = mockk<SubSamplingSourceFactory>()
    private lateinit var cache: PageExtractionCache
    private val budget =
        MemoryBudget(
            maxPageDimensionPx = 2048,
            maxDiskCacheBytes =
                64 * 1024 * 1024,
        )
    private val fakeSource = mockk<SubSamplingImageSource>(relaxed = true)

    @BeforeEach
    fun setUp() {
        cache = PageExtractionCache(root = tempDir, maxBytes = budget.maxDiskCacheBytes)
        every { renderer.pageCount } returns 3
        every { renderer.pageDimensions(any()) } returns IntSize(595, 842)
        every { sourceFactory.create(any()) } returns fakeSource

        // Mock Android Bitmap statics — the test process has no GPU/display stack.
        mockkStatic(Bitmap::class)
        val fakeBitmap =
            mockk<Bitmap> {
                every { recycle() } just runs
                every { eraseColor(any()) } just runs
                every { compress(any(), any(), any()) } answers {
                    // Write sentinel bytes so the cache entry is valid.
                    thirdArg<OutputStream>().write(byteArrayOf(1, 2, 3))
                    true
                }
            }
        every {
            Bitmap.createBitmap(any<Int>(), any<Int>(), any())
        } returns fakeBitmap
        every { renderer.render(any(), any()) } just runs
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Bitmap::class)
    }

    private fun source() =
        PdfComicSource(
            comicId = "test_comic",
            renderer = renderer,
            cache = cache,
            sourceFactory = sourceFactory,
            budget = budget,
            ioDispatcher = Dispatchers.Unconfined,
        )

    @Test
    fun `pageCount reflects renderer`() {
        assertEquals(3, source().pageCount)
    }

    @Test
    fun `openPage returns Image for valid index`() =
        runTest {
            val result = source().openPage(0)
            assertInstanceOf(PageResult.Image::class.java, result)
            assertEquals(0, (result as PageResult.Image).page.index)
        }

    @Test
    fun `openPage caches the rendered file`() =
        runTest {
            val src = source()
            src.openPage(1)
            // Second call should hit cache — renderer.render should only be called once.
            src.openPage(1)
            // Verify the cache file now exists.
            val cachedFile = cache.fileFor("test_comic", 1)
            assert(cachedFile.exists()) { "cache file should exist after openPage" }
        }

    @Test
    fun `openPage returns MissingEntry for negative index`() =
        runTest {
            val result = source().openPage(-1)
            assertInstanceOf(PageResult.Failed::class.java, result)
            assertEquals(PageError.MissingEntry, (result as PageResult.Failed).reason)
        }

    @Test
    fun `openPage returns MissingEntry for out-of-range index`() =
        runTest {
            val result = source().openPage(99)
            assertInstanceOf(PageResult.Failed::class.java, result)
            assertEquals(PageError.MissingEntry, (result as PageResult.Failed).reason)
        }

    @Test
    fun `metadata returns pageCount and null title by default`() =
        runTest {
            val meta = source().metadata()
            assertEquals(3, meta.pageCount)
            assertEquals(null, meta.title)
        }

    @Test
    fun `metadata returns provided title`() =
        runTest {
            val src =
                PdfComicSource(
                    comicId = "c",
                    renderer = renderer,
                    cache = cache,
                    sourceFactory = sourceFactory,
                    budget = budget,
                    ioDispatcher = Dispatchers.Unconfined,
                    title = "My PDF",
                )
            assertEquals("My PDF", src.metadata().title)
        }

    @Test
    fun `prefetch populates cache without returning PageImage`() =
        runTest {
            source().prefetch(2)
            assert(cache.fileFor("test_comic", 2).exists()) { "prefetch should populate cache" }
        }
}
