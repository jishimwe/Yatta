package com.jpishimwe.yatta.ui.library

import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.model.Series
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
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        LibraryViewModel(libraryRepository, scanRepository, CoverPaletteCache())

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
    fun `markSeriesRead delegates to repository`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(emptyList())
            coEvery { libraryRepository.markSeriesRead(10L) } returns Unit

            viewModel().markSeriesRead(10L)

            coVerify { libraryRepository.markSeriesRead(10L) }
        }

    @Test
    fun `markSeriesUnread delegates to repository`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(emptyList())
            coEvery { libraryRepository.markSeriesUnread(10L) } returns Unit

            viewModel().markSeriesUnread(10L)

            coVerify { libraryRepository.markSeriesUnread(10L) }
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
}
