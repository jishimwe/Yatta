package com.jpishimwe.yatta.domain.comic

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream

/**
 * The tier split (match-review-diff plan Stage 1): [ComicDetailLoader.observe] is Room-only,
 * [ComicDetailLoader.loadFile] is the opt-in file-IO tier. Also locks down the failure paths that
 * were previously six independent, untested `runCatching { }.getOrNull()`s inline in
 * `ComicSheetViewModel.loadDetails`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ComicDetailLoaderTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>()
    private val comicSourceFactory = mockk<ComicSourceFactory>()
    private val context = mockk<Context>()
    private val contentResolver = mockk<ContentResolver>()

    private val comic =
        Comic(
            id = 1L,
            seriesId = 10L,
            fileUri = "content://x/1",
            comicHash = "hash-1",
            format = "CBZ",
            pageCount = 20,
            coverThumbPath = null,
            title = "Fallback title",
            seriesName = "Fallback series",
            issueNumber = 3f,
            addedAt = 0,
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns mockk(relaxed = true)
        every { context.contentResolver } returns contentResolver
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun loader() =
        ComicDetailLoader(
            libraryRepository = libraryRepository,
            comicSourceFactory = comicSourceFactory,
            context = context,
            ioDispatcher = dispatcher,
        )

    // --- observe (Room tier) ---

    @Test
    fun `observe emits null when the comic is missing`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns flowOf(null)

            assertNull(loader().observe(1L).first())
        }

    @Test
    fun `observe builds the full detail from Room`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(comic, null))
            every { libraryRepository.getSeriesById(10L) } returns
                flowOf(fakeSeries(name = "Real series"))
            coEvery { libraryRepository.getLockedFields(1L) } returns "Writer,Genre"
            coEvery { libraryRepository.getFetchedJson(10L) } returns null

            val detail = loader().observe(1L).first()

            assertEquals("Real series", detail?.seriesName)
            assertEquals(setOf(MetadataField.Writer, MetadataField.Genre), detail?.lockedFields)
            assertTrue(detail?.fetchedValues?.isEmpty() == true)
        }

    @Test
    fun `observe falls back to the comic's own seriesName when the series lookup fails`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(comic, null))
            every { libraryRepository.getSeriesById(10L) } throws RuntimeException("boom")
            coEvery { libraryRepository.getLockedFields(1L) } returns ""
            coEvery { libraryRepository.getFetchedJson(10L) } returns null

            val detail = loader().observe(1L).first()

            assertEquals("Fallback series", detail?.seriesName)
        }

    @Test
    fun `observe defaults to no locks when the Room read fails`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(comic, null))
            every { libraryRepository.getSeriesById(10L) } returns flowOf(fakeSeries())
            coEvery { libraryRepository.getLockedFields(1L) } throws RuntimeException("boom")
            coEvery { libraryRepository.getFetchedJson(10L) } returns null

            val detail = loader().observe(1L).first()

            assertEquals(emptySet<MetadataField>(), detail?.lockedFields)
        }

    @Test
    fun `observe defaults to no fetched values when the stored JSON is corrupt`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(comic, null))
            every { libraryRepository.getSeriesById(10L) } returns flowOf(fakeSeries())
            coEvery { libraryRepository.getLockedFields(1L) } returns ""
            coEvery { libraryRepository.getFetchedJson(10L) } returns "{not valid json"

            val detail = loader().observe(1L).first()

            assertTrue(detail?.fetchedValues?.isEmpty() == true)
        }

    // --- loadFile (file-IO tier) ---

    @Test
    fun `loadFile returns the opened source's metadata`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns ComicMetadata(pageCount = 20, series = "Monster")
            every { contentResolver.openInputStream(any()) } returns null

            val fileDetail = loader().loadFile(comic)

            assertEquals("Monster", fileDetail.metadata?.series)
        }

    @Test
    fun `loadFile returns null metadata when opening the archive fails`() =
        runTest(dispatcher) {
            coEvery { comicSourceFactory.open(any()) } throws RuntimeException("corrupt archive")
            every { contentResolver.openInputStream(any()) } returns null

            val fileDetail = loader().loadFile(comic)

            assertNull(fileDetail.metadata)
        }

    @Test
    fun `loadFile reports CBT as convertible without reading magic bytes`() =
        runTest(dispatcher) {
            coEvery { comicSourceFactory.open(any()) } throws RuntimeException("n/a")

            val fileDetail = loader().loadFile(comic.copy(format = "CBT"))

            assertTrue(fileDetail.isConvertible)
        }

    @Test
    fun `loadFile reports CBR as convertible when the magic bytes say Rar`() =
        runTest(dispatcher) {
            coEvery { comicSourceFactory.open(any()) } throws RuntimeException("n/a")
            every { contentResolver.openInputStream(any()) } answers {
                ByteArrayInputStream(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00))
            }

            val fileDetail = loader().loadFile(comic.copy(format = "CBR"))

            assertTrue(fileDetail.isConvertible)
        }

    @Test
    fun `loadFile reports CBZ as never convertible`() =
        runTest(dispatcher) {
            coEvery { comicSourceFactory.open(any()) } throws RuntimeException("n/a")
            every { contentResolver.openInputStream(any()) } returns null

            val fileDetail = loader().loadFile(comic.copy(format = "CBZ"))

            assertFalse(fileDetail.isConvertible)
        }

    private fun fakeSeries(name: String = "Fallback series") =
        Series(
            id = 10L,
            libraryId = 1L,
            name = name,
            coverThumbPath = null,
            readingDirection = null,
            comicCount = 1,
            readingStatus = ReadingStatus.Unread,
        )
}
