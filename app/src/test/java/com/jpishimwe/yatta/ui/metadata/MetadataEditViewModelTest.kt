package com.jpishimwe.yatta.ui.metadata

import android.content.Context
import android.net.Uri
import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import com.jpishimwe.yatta.data.scan.SafPermissions
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataEditViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val comicSourceFactory = mockk<ComicSourceFactory>()
    private val metadataWriter = mockk<MetadataWriter>()
    private val scanRepository = mockk<ScanRepository>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)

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
        mockkObject(SafPermissions)
        every { SafPermissions.hasWritePermission(any(), any()) } returns true
        every { libraryRepository.getComicWithProgressById(1L) } returns
            flowOf(ComicWithProgress(comic, null))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun viewModel() =
        MetadataEditViewModel(
            comicId = 1L,
            libraryRepository = libraryRepository,
            comicSourceFactory = comicSourceFactory,
            metadataWriter = metadataWriter,
            scanRepository = scanRepository,
            context = context,
            ioDispatcher = dispatcher,
        )

    @Test
    fun `loads existing ComicInfo fields into the form`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns
                ComicMetadata(
                    pageCount = 20,
                    title = "Monster 03",
                    series = "Monster",
                    issueNumber = 3f,
                    volume = 3,
                    summary = "A thriller.",
                    writer = "Urasawa",
                    readingDirection = ReadingDirection.Rtl,
                )

            viewModel().uiState.test {
                val state = assertInstanceOf(MetadataEditUiState.Loaded::class.java, awaitItem())
                assertEquals("Monster 03", state.form.title)
                assertEquals("Monster", state.form.series)
                assertEquals("3.0", state.form.issueNumber)
                assertEquals("3", state.form.volume)
                assertEquals(ReadingDirection.Rtl, state.form.readingDirection)
            }
        }

    @Test
    fun `falls back to Room fields when the source has no ComicInfo`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null

            viewModel().uiState.test {
                val state = assertInstanceOf(MetadataEditUiState.Loaded::class.java, awaitItem())
                assertEquals("Fallback title", state.form.title)
                assertEquals("Fallback series", state.form.series)
                assertEquals("3.0", state.form.issueNumber)
            }
        }

    @Test
    fun `missing comic surfaces Error state`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns flowOf(null)

            viewModel().uiState.test {
                assertInstanceOf(MetadataEditUiState.Error::class.java, awaitItem())
            }
        }

    @Test
    fun `selecting a reading direction updates the form directly`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(MetadataEditEvent.ReadingDirectionSelected(ReadingDirection.Rtl))
                assertEquals(
                    ReadingDirection.Rtl,
                    (awaitItem() as MetadataEditUiState.Loaded).form.readingDirection,
                )

                vm.onEvent(MetadataEditEvent.ReadingDirectionSelected(ReadingDirection.Ltr))
                assertEquals(
                    ReadingDirection.Ltr,
                    (awaitItem() as MetadataEditUiState.Loaded).form.readingDirection,
                )

                vm.onEvent(MetadataEditEvent.ReadingDirectionSelected(null))
                assertNull((awaitItem() as MetadataEditUiState.Loaded).form.readingDirection)
            }
        }

    @Test
    fun `save success writes metadata, updates Room, and enqueues a rescan`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null
            coEvery { metadataWriter.writeMetadata(any(), any(), any()) } returns
                MetadataWriteResult.Success
            coEvery {
                libraryRepository.updateComicAfterMetadataWriteBack(
                    any(),
                    any(),
                    any(),
                )
            } returns
                Unit
            coEvery { libraryRepository.getLibraryForSeries(10L) } returns
                Library(id = 1L, rootUri = "content://root", displayName = "Library", addedAt = 0)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(MetadataEditEvent.FieldChanged(MetadataField.Series, "Berserk"))
                awaitItem()

                vm.onEvent(MetadataEditEvent.Save)
                awaitItem() // isSaving = true
                val saved = awaitItem() as MetadataEditUiState.Loaded
                assertEquals(true, saved.saved)
                assertNull(saved.error)
            }
        }

    @Test
    fun `save carries through the fields the form does not model`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            // The file has fields the form never shows. ComicInfoWriter omits nulls and the archive
            // is rewritten wholesale, so editing Series must not silently delete Count/Web/AgeRating/
            // LanguageISO — including the Web link a MangaDex fetch had just written.
            coEvery { source.metadata() } returns
                ComicMetadata(
                    pageCount = 20,
                    series = "Monster",
                    count = 18,
                    web = "https://mangadex.org/title/manga-1",
                    ageRating = "Mature 17+",
                    languageIso = "en",
                )
            val written = slot<ComicMetadata>()
            coEvery { metadataWriter.writeMetadata(any(), any(), capture(written)) } returns
                MetadataWriteResult.Success
            coEvery { libraryRepository.getLibraryForSeries(10L) } returns
                Library(id = 1L, rootUri = "content://root", displayName = "Library", addedAt = 0)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataEditEvent.FieldChanged(MetadataField.Series, "Berserk"))
                awaitItem()
                vm.onEvent(MetadataEditEvent.Save)
                awaitItem() // isSaving
                awaitItem() // saved
            }

            assertEquals("Berserk", written.captured.series)
            assertEquals(18, written.captured.count)
            assertEquals("https://mangadex.org/title/manga-1", written.captured.web)
            assertEquals("Mature 17+", written.captured.ageRating)
            assertEquals("en", written.captured.languageIso)
        }

    @Test
    fun `save failure surfaces the error message`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null
            coEvery { metadataWriter.writeMetadata(any(), any(), any()) } returns
                MetadataWriteResult.Failed("disk full")

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(MetadataEditEvent.Save)
                awaitItem() // isSaving = true
                val failed = awaitItem() as MetadataEditUiState.Loaded
                assertEquals("disk full", failed.error)
                assertEquals(false, failed.saved)
            }
        }
}
