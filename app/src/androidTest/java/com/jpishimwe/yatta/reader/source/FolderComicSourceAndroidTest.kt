package com.jpishimwe.yatta.reader.source

import android.graphics.BitmapFactory
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.reader.DecodeCorpus
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.FileSubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.InputStream

/**
 * [FolderComicSource] end-to-end against a **real directory of real image files** built by
 * [DecodeCorpus] — the folder-comic counterpart to `ZipComicSourceAndroidTest`. The JVM
 * `FolderComicSourceTest` covers the same class thoroughly but against `Fixtures`' header-only bytes
 * and a mocked telephoto source; this suite pushes real files through the real
 * [FileSubSamplingSourceFactory] and asserts real decoded dimensions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class FolderComicSourceAndroidTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val sourceFactory = FileSubSamplingSourceFactory()

    /**
     * Wraps a real on-disk directory — the instrumented-test analogue of production's SAF-backed
     * provider. Recurses into subdirectories, joining relative paths with `/` regardless of the
     * platform separator, matching [ContentResolverFolderProvider]'s contract.
     */
    private class RealDirectoryProvider(
        private val dir: File,
    ) : FolderPageProvider {
        private val relativeToFile: Map<String, File> by lazy {
            dir
                .walkTopDown()
                .filter { it.isFile }
                .associateBy { it.relativeTo(dir).invariantSeparatorsPath }
        }

        override fun listNames(): List<String> = relativeToFile.keys.toList()

        override fun open(name: String): InputStream = relativeToFile.getValue(name).inputStream()

        override fun signature(name: String): String? =
            relativeToFile[name]?.let { "${it.length()}-${it.lastModified()}" }
    }

    private fun cache() = PageExtractionCache(File(temp.root, "cache"), maxBytes = 200_000_000)

    private fun source(
        dir: File,
        cache: PageExtractionCache = cache(),
        comicId: String = "test",
    ) = FolderComicSource(
        comicId = comicId,
        provider = RealDirectoryProvider(dir),
        cache = cache,
        sourceFactory = sourceFactory,
        ioDispatcher = UnconfinedTestDispatcher(),
    )

    private fun newComicDir(name: String = "comic"): File = File(temp.root, name).apply { mkdirs() }

    @Test
    fun pageCountAndOrderMatchTheRealDirectory() {
        val dir = newComicDir()
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(dir, "page10.png"))
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(dir, "page2.png"))
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(dir, "page1.png"))
        File(dir, "ComicInfo.xml").writeText("<xml/>")

        val source = source(dir)

        assertEquals(3, source.pageCount)
        assertEquals(listOf("page1.png", "page2.png", "page10.png"), source.pageNames())
    }

    @Test
    fun recursesIntoRealSubdirectoriesAndIgnoresHiddenOnes() {
        val dir = newComicDir()
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(dir, "cover.jpg"))
        val ch01 = File(dir, "ch01").apply { mkdirs() }
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(ch01, "001.jpg"))
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(ch01, "002.jpg"))
        val ch02 = File(dir, "ch02").apply { mkdirs() }
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(ch02, "001.jpg"))
        val macosx = File(dir, "__MACOSX").apply { mkdirs() }
        DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(macosx, "001.jpg"))

        val source = source(dir)

        assertEquals(4, source.pageCount)
        assertEquals(
            listOf("ch01/001.jpg", "ch01/002.jpg", "ch02/001.jpg", "cover.jpg"),
            source.pageNames(),
        )
    }

    @Test
    fun openPageResolvesToARealDecodableImageAtTheRealDimensions() =
        runTest {
            val dir = newComicDir()
            DecodeCorpus.writePng(DecodeCorpus.banded(640, 400), File(dir, "1.png"))
            val cache = cache()
            val source = source(dir, cache = cache)

            val result = source.openPage(0)

            assertTrue("expected a real image, got $result", result is PageResult.Image)
            val pageImage = (result as PageResult.Image).page
            assertEquals(640, pageImage.intrinsicSize?.width)
            assertEquals(400, pageImage.intrinsicSize?.height)

            val cacheFile = cache.fileFor("test", 0)
            val decoded = BitmapFactory.decodeFile(cacheFile.absolutePath)
            assertNotNull("cached page must be a real decodable image", decoded)
            assertEquals(640, decoded.width)
            assertEquals(400, decoded.height)
        }

    @Test
    fun openPageAppliesRealExifOrientationFromARealJpeg() =
        runTest {
            val dir = newComicDir()
            DecodeCorpus.writeJpegWithExifOrientation(
                DecodeCorpus.banded(200, 300),
                File(dir, "1.jpg"),
                orientation = 8,
            )
            val source = source(dir)

            val page = (source.openPage(0) as PageResult.Image).page

            assertEquals(ExifOrientation.Rotate270, page.orientation)
            assertEquals(IntSize(300, 200), page.intrinsicSize)
            assertEquals(IntSize(300, 200), source.pageDimensions(0))
        }

    /**
     * Unlike a truncated *archive* (whole-comic failure at construction — see
     * `ZipComicSourceAndroidTest`), a folder comic degrades **per page**: a single badly-truncated
     * file on disk still opens as a page (the bytes are copied as-is, no archive format to reject
     * them), just without a header the size-sniffer can parse. `intrinsicSize` comes back `null`
     * rather than the page failing outright — the reader falls back to telephoto's own intrinsic
     * sizing in that case. No crash either way.
     */
    @Test
    fun aSeverelyTruncatedRealPageDegradesGracefullyInsteadOfCrashing() =
        runTest {
            val dir = newComicDir()
            val full = DecodeCorpus.writePng(DecodeCorpus.banded(600, 900), File(dir, "1.png"))
            DecodeCorpus.truncate(full, keepBytes = 4)
            val source = source(dir)

            val result = source.openPage(0)

            assertTrue(
                "a truncated page must not crash the comic, got $result",
                result is PageResult.Image,
            )
            assertNull(
                "header can't be sniffed from 4 bytes, intrinsicSize should be null",
                (result as PageResult.Image).page.intrinsicSize,
            )
        }
}
