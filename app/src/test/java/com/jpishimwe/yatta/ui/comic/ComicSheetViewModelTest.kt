package com.jpishimwe.yatta.ui.comic

import android.content.Context
import android.net.Uri
import androidx.work.WorkManager
import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import com.jpishimwe.yatta.data.scan.ConvertComicWorker
import com.jpishimwe.yatta.data.scan.SafPermissions
import com.jpishimwe.yatta.domain.comic.ComicDetailLoader
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComicSheetViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val comicSourceFactory = mockk<ComicSourceFactory>()
    private val metadataWriter = mockk<MetadataWriter>()
    private val scanRepository = mockk<ScanRepository>(relaxed = true)
    private val workManager = mockk<WorkManager>(relaxed = true)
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
        mockkObject(ConvertComicWorker.Companion)
        every { ConvertComicWorker.enqueueUnique(any(), any()) } returns Unit
        every { libraryRepository.getComicWithProgressById(1L) } returns
            flowOf(ComicWithProgress(comic, null))
        every { libraryRepository.getSeriesById(10L) } returns
            flowOf(
                Series(
                    id = 10L,
                    libraryId = 1L,
                    name = "Fallback series",
                    coverThumbPath = null,
                    readingDirection = null,
                    comicCount = 1,
                    readingStatus = ReadingStatus.Unread,
                ),
            )
        coEvery { libraryRepository.getLockedFields(1L) } returns ""
        coEvery { libraryRepository.getFetchedJson(10L) } returns null
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    /** A relaxed [ComicSource] returns "" (not null) from a relaxed `metadata()`, which — being
     * non-null — would win the form's `existing?.series ?: comic.seriesName` fallback chain and
     * mask the Room fallback under test. Every test that doesn't care about metadata specifics
     * routes through here instead of stubbing a bare relaxed mock. */
    private fun stubComicSourceWithNoMetadata() {
        val source = mockk<ComicSource>(relaxed = true)
        coEvery { source.metadata() } returns null
        coEvery { comicSourceFactory.open(any()) } returns source
    }

    // A real loader over the same mocked repository/factory this test already stubs, rather than a
    // mocked ComicDetailLoader — every existing coEvery/every stub below keeps driving the VM exactly
    // as before the Stage 1 extraction, which is the point: this file is unmodified in substance, only
    // the one wiring line here changes (ComicDetailLoaderTest covers the loader in isolation).
    private fun viewModel() =
        ComicSheetViewModel(
            comicId = 1L,
            libraryRepository = libraryRepository,
            comicDetailLoader =
                ComicDetailLoader(
                    libraryRepository = libraryRepository,
                    comicSourceFactory = comicSourceFactory,
                    context = context,
                    ioDispatcher = dispatcher,
                ),
            metadataWriter = metadataWriter,
            scanRepository = scanRepository,
            workManager = workManager,
            paletteCache = CoverPaletteCache(),
            context = context,
        )

    // --- load ---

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
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("Monster 03", state.form.title)
                assertEquals("Monster", state.form.series)
                assertEquals("3.0", state.form.issueNumber)
                assertEquals("3", state.form.volume)
                assertEquals(ReadingDirection.Rtl, state.form.readingDirection)
                assertEquals(ComicSheetMode.View, state.mode)
            }
        }

    @Test
    fun `falls back to Room fields when the source has no ComicInfo`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null

            viewModel().uiState.test {
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("Fallback title", state.form.title)
                assertEquals("Fallback series", state.form.series)
                assertEquals("3.0", state.form.issueNumber)
            }
        }

    // --- #61: file-vs-Room merge precedence ---

    @Test
    fun `reopen after a skipped save shows the pending Room value over a stale file value`() =
        runTest(dispatcher) {
            val pendingComic = comic.copy(writer = "Saved Writer", metadataPendingWriteback = true)
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(pendingComic, null))
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns
                ComicMetadata(pageCount = 20, writer = "Stale File Writer")

            viewModel().uiState.test {
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("Saved Writer", state.form.writer)
            }
        }

    @Test
    fun `a fresh file value still wins when nothing is pending`() =
        runTest(dispatcher) {
            val staleComic =
                comic.copy(
                    writer = "Old Room Writer",
                    metadataPendingWriteback = false,
                )
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(staleComic, null))
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns
                ComicMetadata(pageCount = 20, writer = "New File Writer")

            viewModel().uiState.test {
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("New File Writer", state.form.writer)
            }
        }

    /** The edge case that rules out a naive "file wins, Room only fills gaps" merge (see the
     * fix-plan's Diagnosis): a field the user cleared while consent was off must stay blank, not
     * revert to the file's still-non-blank, never-touched value. */
    @Test
    fun `a field cleared while pending stays blank instead of showing the stale file value`() =
        runTest(dispatcher) {
            val pendingComic = comic.copy(writer = null, metadataPendingWriteback = true)
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(pendingComic, null))
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns
                ComicMetadata(pageCount = 20, writer = "Stale File Writer")

            viewModel().uiState.test {
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("", state.form.writer)
            }
        }

    @Test
    fun `year falls back to the metadata year, never the name-parsed year`() =
        runTest(dispatcher) {
            val pendingComic =
                comic.copy(
                    metadataYear = 1994,
                    year = 2019,
                    metadataPendingWriteback = true,
                )
            every { libraryRepository.getComicWithProgressById(1L) } returns
                flowOf(ComicWithProgress(pendingComic, null))
            stubComicSourceWithNoMetadata()

            viewModel().uiState.test {
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("1994", state.form.year)
            }
        }

    @Test
    fun `missing comic surfaces Error state`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(1L) } returns flowOf(null)

            viewModel().uiState.test {
                assertInstanceOf(ComicSheetUiState.Error::class.java, awaitItem())
            }
        }

    @Test
    fun `loads locked fields and fetched values alongside the form`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null
            coEvery { libraryRepository.getLockedFields(1L) } returns "Writer,Genre"
            val series =
                SeriesMetadata(
                    id = "manga-1",
                    title = "Monster",
                    coverUrl = null,
                    year = 1994,
                    author = "Urasawa",
                    artist = null,
                    status = null,
                    demographic = null,
                    summary = "A thriller.",
                )
            coEvery { libraryRepository.getFetchedJson(10L) } returns
                Json.encodeToString(SeriesMetadata.serializer(), series)

            viewModel().uiState.test {
                val state = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals(setOf(MetadataField.Writer, MetadataField.Genre), state.lockedFields)
                assertEquals("Monster", state.fetchedValues[MetadataField.Series])
                assertEquals("Urasawa", state.fetchedValues[MetadataField.Writer])
            }
        }

    // --- actions ---

    @Test
    fun `MarkRead delegates to the repository with the comic's hash and page count`() =
        runTest(dispatcher) {
            stubComicSourceWithNoMetadata()
            coEvery { libraryRepository.markComicRead("hash-1", 20) } returns Unit

            val vm = viewModel()
            vm.uiState.test { awaitItem() }
            vm.onEvent(ComicSheetEvent.MarkRead)

            coVerify { libraryRepository.markComicRead("hash-1", 20) }
        }

    @Test
    fun `MarkUnread delegates to the repository with the comic's hash`() =
        runTest(dispatcher) {
            stubComicSourceWithNoMetadata()
            coEvery { libraryRepository.markComicUnread("hash-1") } returns Unit

            val vm = viewModel()
            vm.uiState.test { awaitItem() }
            vm.onEvent(ComicSheetEvent.MarkUnread)

            coVerify { libraryRepository.markComicUnread("hash-1") }
        }

    @Test
    fun `SetAsSeriesCover delegates to the repository with this comic's series and comic id`() =
        runTest(dispatcher) {
            stubComicSourceWithNoMetadata()
            coEvery { libraryRepository.setSeriesCover(10L, 1L) } returns Unit

            val vm = viewModel()
            vm.uiState.test { awaitItem() }
            vm.onEvent(ComicSheetEvent.SetAsSeriesCover)

            coVerify { libraryRepository.setSeriesCover(10L, 1L) }
        }

    @Test
    fun `Convert enqueues a ConvertComicWorker for this comic's file`() =
        runTest(dispatcher) {
            stubComicSourceWithNoMetadata()

            val vm = viewModel()
            vm.uiState.test { awaitItem() }
            vm.onEvent(ComicSheetEvent.Convert)

            verify { ConvertComicWorker.enqueueUnique(workManager, "content://x/1") }
        }

    // --- edit mode / dirty state ---

    @Test
    fun `EnterEdit snapshots the form and locks, CancelEdit reverts both`() =
        runTest(dispatcher) {
            stubComicSourceWithNoMetadata()
            coEvery { libraryRepository.getLockedFields(1L) } returns "Writer"

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(ComicSheetEvent.EnterEdit)
                val editing = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals(ComicSheetMode.Edit, editing.mode)
                assertTrue(!editing.isDirty)

                vm.onEvent(ComicSheetEvent.FieldChanged(MetadataField.Series, "Changed"))
                val edited = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertTrue(edited.isDirty)

                vm.onEvent(ComicSheetEvent.ToggleFieldLock(MetadataField.Genre))
                awaitItem()

                vm.onEvent(ComicSheetEvent.CancelEdit)
                val cancelled = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals(ComicSheetMode.View, cancelled.mode)
                assertEquals("Fallback series", cancelled.form.series)
                assertEquals(setOf(MetadataField.Writer), cancelled.lockedFields)
            }
        }

    @Test
    fun `ResetFieldToFetched restores the field to its fetched value`() =
        runTest(dispatcher) {
            stubComicSourceWithNoMetadata()
            val series =
                SeriesMetadata(
                    id = "manga-1",
                    title = "Monster",
                    coverUrl = null,
                    year = null,
                    author = null,
                    artist = null,
                    status = null,
                    demographic = null,
                    summary = null,
                )
            coEvery { libraryRepository.getFetchedJson(10L) } returns
                Json.encodeToString(SeriesMetadata.serializer(), series)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(ComicSheetEvent.EnterEdit)
                awaitItem()

                vm.onEvent(ComicSheetEvent.FieldChanged(MetadataField.Series, "Overridden"))
                awaitItem()

                vm.onEvent(ComicSheetEvent.ResetFieldToFetched(MetadataField.Series))
                val reset = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("Monster", reset.form.series)
            }
        }

    // --- save ---

    @Test
    fun `save success writes metadata, updates Room, persists locks, and returns to View`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null
            coEvery { metadataWriter.writeMetadata(any(), any(), any()) } returns
                MetadataWriteResult.Success
            coEvery {
                libraryRepository.updateComicFullMetadata(
                    comicId = any(),
                    title = any(),
                    seriesName = any(),
                    issueNumber = any(),
                    volume = any(),
                    summary = any(),
                    writer = any(),
                    penciller = any(),
                    genre = any(),
                    publisher = any(),
                    metadataYear = any(),
                    readingDirection = any(),
                    pendingWriteback = any(),
                )
            } returns Unit
            coEvery { libraryRepository.setLockedFields(1L, any()) } returns Unit
            coEvery { libraryRepository.getLibraryForSeries(10L) } returns
                Library(id = 1L, rootUri = "content://root", displayName = "Library", addedAt = 0)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(ComicSheetEvent.EnterEdit)
                awaitItem()
                vm.onEvent(ComicSheetEvent.FieldChanged(MetadataField.Series, "Berserk"))
                awaitItem()
                vm.onEvent(ComicSheetEvent.ToggleFieldLock(MetadataField.Writer))
                awaitItem()

                vm.onEvent(ComicSheetEvent.Save)
                awaitItem() // isSaving = true
                val saved = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals(ComicSheetMode.View, saved.mode)
                assertNull(saved.error)
                assertNull(saved.formSnapshot)
            }
            coVerify { libraryRepository.setLockedFields(1L, "Writer") }
            // #61: a landed write means the file now agrees with Room — not pending.
            coVerify {
                libraryRepository.updateComicFullMetadata(
                    comicId = 1L,
                    title = any(),
                    seriesName = "Berserk",
                    issueNumber = any(),
                    volume = any(),
                    summary = any(),
                    writer = any(),
                    penciller = any(),
                    genre = any(),
                    publisher = any(),
                    metadataYear = any(),
                    readingDirection = any(),
                    pendingWriteback = false,
                )
            }
        }

    /** #35: withheld write consent still lands the edit in Room — [GatingMetadataWriter] returns
     * this instead of [MetadataWriteResult.Success] when the archive was deliberately not touched,
     * and the ViewModel must treat the two identically for the sheet's own View-mode display.
     * #61: unlike [MetadataWriteResult.Success], this must mark the row `pendingWriteback = true` —
     * see the `buildForm` precedence tests below for why that flag matters on reopen. */
    @Test
    fun `save treats SkippedByPreference the same as Success but marks the row pending`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null
            coEvery { metadataWriter.writeMetadata(any(), any(), any()) } returns
                MetadataWriteResult.SkippedByPreference
            coEvery {
                libraryRepository.updateComicFullMetadata(
                    comicId = any(),
                    title = any(),
                    seriesName = any(),
                    issueNumber = any(),
                    volume = any(),
                    summary = any(),
                    writer = any(),
                    penciller = any(),
                    genre = any(),
                    publisher = any(),
                    metadataYear = any(),
                    readingDirection = any(),
                    pendingWriteback = any(),
                )
            } returns Unit
            coEvery { libraryRepository.setLockedFields(1L, any()) } returns Unit
            coEvery { libraryRepository.getLibraryForSeries(10L) } returns
                Library(id = 1L, rootUri = "content://root", displayName = "Library", addedAt = 0)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(ComicSheetEvent.EnterEdit)
                awaitItem()
                vm.onEvent(ComicSheetEvent.FieldChanged(MetadataField.Series, "Berserk"))
                awaitItem()

                vm.onEvent(ComicSheetEvent.Save)
                awaitItem() // isSaving = true
                val saved = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals(ComicSheetMode.View, saved.mode)
                assertNull(saved.error)
            }
            coVerify {
                libraryRepository.updateComicFullMetadata(
                    comicId = 1L,
                    title = any(),
                    seriesName = "Berserk",
                    issueNumber = any(),
                    volume = any(),
                    summary = any(),
                    writer = any(),
                    penciller = any(),
                    genre = any(),
                    publisher = any(),
                    metadataYear = any(),
                    readingDirection = any(),
                    pendingWriteback = true,
                )
            }
        }

    @Test
    fun `save carries through the fields the form does not model`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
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
                vm.onEvent(ComicSheetEvent.EnterEdit)
                awaitItem()
                vm.onEvent(ComicSheetEvent.FieldChanged(MetadataField.Series, "Berserk"))
                awaitItem()
                vm.onEvent(ComicSheetEvent.Save)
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
    fun `save failure surfaces the error message and stays in edit mode`() =
        runTest(dispatcher) {
            val source = mockk<ComicSource>(relaxed = true)
            coEvery { comicSourceFactory.open(any()) } returns source
            coEvery { source.metadata() } returns null
            coEvery { metadataWriter.writeMetadata(any(), any(), any()) } returns
                MetadataWriteResult.Failed("disk full")

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(ComicSheetEvent.EnterEdit)
                awaitItem()

                vm.onEvent(ComicSheetEvent.Save)
                awaitItem() // isSaving = true
                val failed = assertInstanceOf(ComicSheetUiState.Loaded::class.java, awaitItem())
                assertEquals("disk full", failed.error)
                assertEquals(ComicSheetMode.Edit, failed.mode)
            }
        }
}
