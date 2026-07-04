package com.jpishimwe.yatta.ui.library

import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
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
        every { libraryRepository.getContinueReading(any()) } returns emptyComics
        every { libraryRepository.getRecentlyAdded(any(), any()) } returns emptyComics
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
            every { libraryRepository.getSeriesForLibrary(1L) } returns flowOf(listOf(fakeSeries))
            every { scanRepository.scanState(1L) } returns flowOf(ScanState(running = false))

            viewModel().uiState.test {
                val loaded =
                    assertInstanceOf(LibraryUiState.Loaded::class.java, awaitNonLoading(this))
                assertEquals(1, loaded.series.size)
                assertEquals("Batman", loaded.series[0].name)
                assertNull(loaded.scanState)
            }
        }

    @Test
    fun `scan progress flows into state`() =
        runTest(dispatcher) {
            every { libraryRepository.getLibraries() } returns flowOf(listOf(fakeLibrary))
            every { libraryRepository.getSeriesForLibrary(1L) } returns flowOf(emptyList())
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
            every { libraryRepository.getSeriesForLibrary(1L) } returns flowOf(listOf(fakeSeries))
            every { libraryRepository.searchSeries(1L, any()) } returns flowOf(emptyList())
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
