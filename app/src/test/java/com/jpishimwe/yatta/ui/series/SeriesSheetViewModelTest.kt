package com.jpishimwe.yatta.ui.series

import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** #81: "Mark series unread" must not reset progress on the tray tap alone — only a confirmed
 * [SeriesSheetEvent.MarkUnread] may reach [LibraryRepository.markSeriesUnread]. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesSheetViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val scanRepository = mockk<ScanRepository>(relaxed = true)

    private val readSeries =
        Series(
            id = 1L,
            libraryId = 1L,
            name = "Claymore",
            coverThumbPath = null,
            readingDirection = ReadingDirection.Ltr,
            comicCount = 27,
            readingStatus = ReadingStatus.Read,
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { libraryRepository.getSeriesById(1L) } returns flowOf(readSeries)
        coEvery { libraryRepository.getFetchedMetadata(1L) } returns null
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun viewModel() =
        SeriesSheetViewModel(
            seriesId = 1L,
            libraryRepository = libraryRepository,
            scanRepository = scanRepository,
            paletteCache = CoverPaletteCache(),
        )

    @Test
    fun `RequestMarkUnread reveals the confirm strip without touching the repository`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(SeriesSheetEvent.RequestMarkUnread)
                val confirming =
                    assertInstanceOf(SeriesSheetUiState.Loaded::class.java, awaitItem())
                assertTrue(confirming.isConfirmingMarkUnread)
            }
            coVerify(exactly = 0) { libraryRepository.markSeriesUnread(any()) }
        }

    @Test
    fun `CancelMarkUnread hides the strip and never calls markSeriesUnread`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.uiState.test {
                awaitItem()

                vm.onEvent(SeriesSheetEvent.RequestMarkUnread)
                awaitItem()

                vm.onEvent(SeriesSheetEvent.CancelMarkUnread)
                val cancelled = assertInstanceOf(SeriesSheetUiState.Loaded::class.java, awaitItem())
                assertFalse(cancelled.isConfirmingMarkUnread)
            }
            coVerify(exactly = 0) { libraryRepository.markSeriesUnread(any()) }
        }

    @Test
    fun `MarkUnread after a confirm delegates to the repository exactly once`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.markSeriesUnread(1L) } returns Unit

            val vm = viewModel()
            vm.uiState.test { awaitItem() }

            vm.onEvent(SeriesSheetEvent.RequestMarkUnread)
            vm.onEvent(SeriesSheetEvent.MarkUnread)

            coVerify(exactly = 1) { libraryRepository.markSeriesUnread(1L) }
        }

    @Test
    fun `MarkUnread without a prior request still delegates — the tray never wires it that way`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.markSeriesUnread(1L) } returns Unit

            val vm = viewModel()
            vm.uiState.test { awaitItem() }

            vm.onEvent(SeriesSheetEvent.MarkUnread)

            coVerify(exactly = 1) { libraryRepository.markSeriesUnread(1L) }
        }
}
