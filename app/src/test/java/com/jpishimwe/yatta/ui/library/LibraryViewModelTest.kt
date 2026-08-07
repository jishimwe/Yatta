package com.jpishimwe.yatta.ui.library

import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.GrantLossCause
import com.jpishimwe.yatta.model.HeroKind
import com.jpishimwe.yatta.model.HeroNumeral
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.RelinkResult
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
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
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val scanRepository = mockk<ScanRepository>(relaxed = true)

    private val fakeLibrary =
        Library(id = 1L, rootUri = "content://root", displayName = "Comics", addedAt = 0L)
    private val fakeLibraryB =
        Library(id = 2L, rootUri = "content://root-b", displayName = "More comics", addedAt = 1L)

    private val fakeSeries =
        Series(
            id = 10L,
            libraryId = 1L,
            name = "Batman",
            coverThumbPath = null,
            readingDirection = null,
            comicCount = 5,
            readingStatus = ReadingStatus.Unread,
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val emptyComics = flowOf(emptyList<ComicWithProgress>())
        every { libraryRepository.getAllContinueReading(any()) } returns emptyComics
        every { libraryRepository.getAllRecentlyAdded(any()) } returns emptyComics
        // A relaxed mock's Flow<T> return never emits, which would hang combine() forever
        // waiting on this ingredient — every test needs a real (if empty) value here.
        every { libraryRepository.getLibraryStats(any()) } returns flowOf(LibraryStats(0, 0))
        coEvery { libraryRepository.getFetchedMetadata(any()) } returns null
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val seriesRenormalizer =
        mockk<com.jpishimwe.yatta.data.SeriesRenormalizer>(relaxed = true)

    private val libraryHealthChecker =
        mockk<com.jpishimwe.yatta.data.scan.LibraryHealthChecker> {
            // Healthy unless a test says otherwise — health is checked on every library load.
            coEvery { health(any()) } returns LibraryHealth.Healthy
        }
    private val restoreDetector =
        mockk<com.jpishimwe.yatta.data.RestoreDetector>(relaxed = true)

    private fun viewModel() =
        LibraryViewModel(
            libraryRepository,
            scanRepository,
            seriesRenormalizer,
            libraryHealthChecker,
            restoreDetector,
            CoverPaletteCache(),
        )

    /**
     * With UnconfinedTestDispatcher, WhileSubscribed upstream runs synchronously when turbine
     * subscribes, so the Loading initial value may be skipped. This helper collects the first
     * non-Loading item.
     */
    private suspend fun awaitNonLoading(
        turbine: app.cash.turbine.ReceiveTurbine<LibraryUiState>,
    ): LibraryUiState {
        var item = turbine.awaitItem()
        if (item is LibraryUiState.Loading) item = turbine.awaitItem()
        return item
    }

    @Test
    fun `emits Empty when no libraries`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(emptyList())

            viewModel().uiState.test {
                assertEquals(LibraryUiState.Empty, awaitNonLoading(this))
            }
        }

    @Test
    fun `emits Loaded with series when library present`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getAllSeries() } returns flowOf(listOf(fakeSeries))
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                assertEquals(1, loaded.series.size)
                assertEquals("Batman", loaded.series[0].name)
                assertEquals(listOf(fakeLibrary), loaded.libraries)
                assertNull(loaded.scanState)
            }
        }

    @Test
    fun `unions series from two libraries into a single flat list`() =
        runTest(dispatcher) {
            val seriesB =
                fakeSeries.copy(id = 20L, libraryId = 2L, name = "Superman")
            every { libraryRepository.getLibraries() } returns
                flowOf(listOf(fakeLibrary, fakeLibraryB))
            every { libraryRepository.getAllSeries() } returns
                flowOf(listOf(fakeSeries, seriesB))
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))
            every { scanRepository.scanState(2L) } returns flowOf(ScanState(running = false))

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                assertEquals(2, loaded.libraries.size)
                assertEquals(setOf("Batman", "Superman"), loaded.series.map { it.name }.toSet())
            }
        }

    @Test
    fun `scan progress flows into state`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getAllSeries() } returns flowOf(emptyList())
            every { scanRepository.scanState(1L) } returns
                flowOf(ScanState(running = true, done = 3, total = 10))

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                val scan = loaded.scanState
                assertNotNull(scan)
                assertEquals(3, scan!!.done)
                assertEquals(10, scan.total)
            }
        }

    @Test
    fun `aggregate scan state is running when any root is scanning`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns
                flowOf(listOf(fakeLibrary, fakeLibraryB))
            every { libraryRepository.getAllSeries() } returns flowOf(emptyList())
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))
            every { scanRepository.scanState(2L) } returns
                flowOf(ScanState(running = true, done = 1, total = 5))

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                val scan = loaded.scanState
                assertNotNull(scan)
                assertEquals(true, scan!!.running)
                assertEquals(1, scan.done)
                assertEquals(5, scan.total)
            }
        }

    @Test
    fun `AddLibraryRoot calls repository then starts scan`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(emptyList())
            coEvery { libraryRepository.addLibraryRoot(any(), any()) } returns 42L

            val vm = viewModel()
            vm.onAddLibraryRoot("content://new", "New Library")

            coVerify { libraryRepository.addLibraryRoot("content://new", "New Library") }
            coVerify { scanRepository.startScan(42L, "content://new") }
        }

    @Test
    fun `onStartScan enqueues a scan for every root`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns
                flowOf(listOf(fakeLibrary, fakeLibraryB))
            every { libraryRepository.getAllSeries() } returns flowOf(emptyList())
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))
            every { scanRepository.scanState(2L) } returns flowOf(ScanState(running = false))

            val vm = viewModel()
            vm.uiState.test {
                awaitNonLoading(this)
            }
            vm.onStartScan()

            coVerify { scanRepository.startScan(1L, "content://root") }
            coVerify { scanRepository.startScan(2L, "content://root-b") }
        }

    @Test
    fun `onRemoveLibrary delegates to repository`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(emptyList())
            coEvery { libraryRepository.removeLibrary(1L) } returns Unit

            viewModel().onRemoveLibrary(1L)

            coVerify { libraryRepository.removeLibrary(1L) }
        }

    @Test
    fun `SearchQueryChanged filters series via repository`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getAllSeries() } returns flowOf(listOf(fakeSeries))
            every { libraryRepository.searchAllSeries(any()) } returns flowOf(emptyList())
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))

            val vm = viewModel()
            vm.uiState.test {
                val initial =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                assertEquals(1, initial.series.size)

                vm.onSearchQueryChanged("xmen")
                val filtered = assertInstanceOf(LibraryUiState.Loaded::class.java, awaitItem())
                assertEquals(0, filtered.series.size)
            }
        }

    private fun fetchedMetadata(author: String) =
        SeriesMetadata(
            id = "mdx-1",
            title = "Batman",
            coverUrl = null,
            year = 2020,
            author = author,
            artist = null,
            status = null,
            demographic = null,
            summary = null,
        )

    @Test
    fun `heroSubjects decodes fetched metadata per subject, matched to its own series`() =
        runTest(dispatcher) {
            val seriesB = fakeSeries.copy(id = 20L, name = "Superman")
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getAllSeries() } returns flowOf(listOf(fakeSeries, seriesB))
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))
            coEvery { libraryRepository.getFetchedMetadata(10L) } returns
                fetchedMetadata("Bob Kane")
            coEvery { libraryRepository.getFetchedMetadata(20L) } returns null

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                val subjects = loaded.heroSubjects!!.subjects
                assertEquals("Batman", subjects[0].title)
                assertEquals("Bob Kane", subjects[0].metadata?.author)
                assertEquals("Superman", subjects[1].title)
                assertNull(subjects[1].metadata)
            }
        }

    @Test
    fun `heroSubjects decodes metadata for hero subjects only, never per row`() =
        runTest(dispatcher) {
            // The whole reason `fetched_json` isn't on the four list queries: a library of many
            // series must cost only as many decodes as the hero has pages.
            val many = (1L..40L).map { fakeSeries.copy(id = it, name = "Series $it") }
            val inProgress = listOf(cwp(1L, seriesId = 7L))
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getAllSeries() } returns flowOf(many)
            every { libraryRepository.getAllContinueReading(any()) } returns flowOf(inProgress)
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))

            viewModel().uiState.test {
                assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
            }
            coVerify(exactly = 1) { libraryRepository.getFetchedMetadata(7L) }
            coVerify(exactly = 0) { libraryRepository.getFetchedMetadata(40L) }
        }

    @Test
    fun `a recently-added hero page nominates the just-added volume as its target`() =
        runTest(dispatcher) {
            // Without a target a Collection page has no numeral to ghost and no volume to open —
            // the marquee's whole hook. The rung takes it from the list it was built from.
            val newest = cwp(99L, seriesId = 10L, issueNumber = 11f)
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getAllSeries() } returns flowOf(listOf(fakeSeries))
            every { libraryRepository.getAllRecentlyAdded(any()) } returns flowOf(listOf(newest))
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                val subjects = loaded.heroSubjects!!
                assertEquals(HeroKind.RecentlyAdded, subjects.kind)
                val page = subjects.subjects.single() as HeroSubject.Collection
                assertEquals(99L, page.next?.comic?.id)
                assertEquals(HeroNumeral(NumberKind.Volume, 11f), page.numeral)
            }
        }

    // --- health + re-link (saf-grant-recovery) ---

    @Test
    fun `a grantless root is reported without condemning the healthy ones`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns
                flowOf(listOf(fakeLibrary, fakeLibraryB))
            every { libraryRepository.getAllSeries() } returns flowOf(listOf(fakeSeries))
            every { scanRepository.scanState(any()) } returns flowOf(ScanState(running = false))
            coEvery { libraryHealthChecker.health("content://root") } returns
                LibraryHealth.GrantMissing(GrantLossCause.RestoredFromBackup)
            coEvery { libraryHealthChecker.health("content://root-b") } returns
                LibraryHealth.Healthy

            viewModel().uiState.test {
                val loaded = awaitNonLoading(this) as LibraryUiState.Loaded

                assertEquals(
                    LibraryHealth.GrantMissing(GrantLossCause.RestoredFromBackup),
                    loaded.libraryHealth[1L],
                )
                assertEquals(LibraryHealth.Healthy, loaded.libraryHealth[2L])
                // The dead root must not blank the library — its covers are still valid.
                assertEquals(listOf(fakeSeries), loaded.series)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `relink rescans the root it re-pointed`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.relinkLibrary(1L, "content://new", "Comics") } returns
                RelinkResult.Success

            viewModel().onRelinkLibrary(1L, "content://new", "Comics")

            coVerify { scanRepository.startScan(1L, "content://new") }
        }

    @Test
    fun `a clash surfaces the other root's name and does not rescan`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.relinkLibrary(1L, "content://taken", "Manga") } returns
                RelinkResult.AlreadyLinked("Manga")

            val vm = viewModel()
            vm.onRelinkLibrary(1L, "content://taken", "Manga")

            assertEquals("Manga", vm.relinkError.value)
            coVerify(exactly = 0) { scanRepository.startScan(any(), any()) }
        }

    private fun cwp(
        id: Long,
        seriesId: Long = 10L,
        issueNumber: Float? = null,
    ) = ComicWithProgress(
        comic =
            Comic(
                id = id,
                seriesId = seriesId,
                fileUri = "",
                comicHash = "hash$id",
                format = "CBZ",
                pageCount = 100,
                coverThumbPath = null,
                title = null,
                seriesName = "Batman",
                issueNumber = issueNumber,
                numberKind = issueNumber?.let { NumberKind.Volume },
                addedAt = 0L,
            ),
        progress = null,
    )
}
