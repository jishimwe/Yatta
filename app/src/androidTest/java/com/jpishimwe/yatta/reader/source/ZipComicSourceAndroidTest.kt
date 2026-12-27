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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

/**
 * [ZipComicSource] end-to-end against a **real** CBZ built by [DecodeCorpus] — real ZIP central
 * directory, real PNG/JPEG bytes, real [FileSubSamplingSourceFactory]. The JVM `ZipComicSourceTest`
 * covers the same class's logic thoroughly but entirely against `Fixtures`' header-only bytes and a
 * mocked `SubSamplingImageSource` (see its own KDoc); nothing before this suite ever pushed a real
 * archive through this class's actual decode path.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ZipComicSourceAndroidTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val sourceFactory = FileSubSamplingSourceFactory()

    private fun cache() = PageExtractionCache(File(temp.root, "cache"), maxBytes = 200_000_000)

    private fun source(
        cbz: File,
        cache: PageExtractionCache = cache(),
        comicId: String = "test",
    ) = ZipComicSource(
        comicId = comicId,
        channelOpener = { Files.newByteChannel(cbz.toPath()) },
        cache = cache,
        sourceFactory = sourceFactory,
        ioDispatcher = UnconfinedTestDispatcher(),
    )

    @Test
    fun pageCountAndOrderMatchTheRealArchive() {
        val p1 = DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(temp.root, "p1.png"))
        val p2 = DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(temp.root, "p2.png"))
        val p10 = DecodeCorpus.writePng(DecodeCorpus.solid(10, 10), File(temp.root, "p10.png"))
        val cbz =
            DecodeCorpus.writeCbz(
                File(temp.root, "comic.cbz"),
                listOf("page10.png" to p10, "page2.png" to p2, "page1.png" to p1),
            )

        val source = source(cbz)

        assertEquals(3, source.pageCount)
        assertEquals(listOf("page1.png", "page2.png", "page10.png"), source.entryNames())
    }

    @Test
    fun openPageResolvesToARealDecodableImageAtTheRealDimensions() =
        runTest {
            val page =
                DecodeCorpus.writePng(
                    DecodeCorpus.banded(480, 720),
                    File(temp.root, "page.png"),
                )
            val cbz = DecodeCorpus.writeCbz(File(temp.root, "comic.cbz"), listOf("1.png" to page))
            val cache = cache()
            val source = source(cbz, cache = cache)

            val result = source.openPage(0)

            assertTrue("expected a real image, got $result", result is PageResult.Image)
            val pageImage = (result as PageResult.Image).page
            assertEquals(480, pageImage.intrinsicSize?.width)
            assertEquals(720, pageImage.intrinsicSize?.height)

            // The cache file the telephoto source points at must itself decode to the same real
            // dimensions — proving this is a genuine extracted page, not header-only metadata.
            val cacheFile = cache.fileFor("test", 0)
            val decoded = BitmapFactory.decodeFile(cacheFile.absolutePath)
            assertNotNull("cached page must be a real decodable image", decoded)
            assertEquals(480, decoded.width)
            assertEquals(720, decoded.height)
        }

    @Test
    fun openPageAppliesRealExifOrientationFromARealJpeg() =
        runTest {
            val rotated =
                DecodeCorpus.writeJpegWithExifOrientation(
                    DecodeCorpus.banded(200, 300),
                    File(temp.root, "rot.jpg"),
                    orientation = 6,
                )
            val cbz =
                DecodeCorpus.writeCbz(
                    File(temp.root, "comic.cbz"),
                    listOf("1.jpg" to rotated),
                )
            val source = source(cbz)

            val page = (source.openPage(0) as PageResult.Image).page

            assertEquals(ExifOrientation.Rotate90, page.orientation)
            assertEquals(IntSize(300, 200), page.intrinsicSize)
            assertEquals(IntSize(300, 200), source.pageDimensions(0))
        }

    /**
     * A truncated CBZ has no readable End-Of-Central-Directory record, so Commons Compress'
     * `ZipFile.builder()` fails at construction. This is the "graceful failure" contract this class
     * relies on: `ReaderViewModel.open` wraps `ComicSourceFactory.open` (which constructs this class)
     * in `runCatching` and maps any exception to `ReaderUiState.Error` — a thrown exception here is
     * the intended failure path, not a crash. Constructing off the main thread (as production does)
     * means this never reaches the UI thread either way.
     */
    @Test
    fun aTruncatedArchiveFailsGracefullyAtConstruction() {
        val page = DecodeCorpus.writePng(DecodeCorpus.solid(100, 100), File(temp.root, "p.png"))
        val cbz = DecodeCorpus.writeCbz(File(temp.root, "comic.cbz"), listOf("1.png" to page))
        DecodeCorpus.truncate(cbz, keepBytes = cbz.length() / 2)

        assertThrows(Exception::class.java) { source(cbz) }
    }
}
