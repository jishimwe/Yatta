package com.jpishimwe.yatta.ui.reader

import android.net.Uri
import app.cash.turbine.test
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val factory = mockk<ComicSourceFactory>()
    private val input = ComicInput.Archive(mockk<Uri>())

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = ReaderViewModel(factory, dispatcher)

    private fun fakeSource(pages: Int): ComicSource =
        mockk(relaxed = true) {
            coEvery { pageCount } returns pages
            coEvery { openPage(any()) } answers {
                PageResult.Image(PageImage(index = firstArg(), source = mockk(relaxed = true)))
            }
        }

    @Test
    fun `open emits Loaded with the source page count`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 7)
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading, awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(7, loaded.pageCount)
                assertEquals(0, loaded.currentPage)
            }
        }

    @Test
    fun `page change updates current page`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 7)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                assertEquals(
                    0,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).currentPage,
                )
                vm.onEvent(ReaderEvent.PageChanged(3))
                assertEquals(
                    3,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).currentPage,
                )
            }
        }

    @Test
    fun `toggle chrome flips visibility`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 2)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                assertTrue(
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).chromeVisible,
                )
                vm.onEvent(ReaderEvent.ToggleChrome)
                assertFalse(
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).chromeVisible,
                )
            }
        }

    @Test
    fun `open failure emits generic error`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } throws IllegalStateException("boom")
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading, awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val error = assertInstanceOf(ReaderUiState.Error::class.java, awaitItem())
                assertEquals(R.string.reader_error_open_failed, error.messageRes)
            }
        }

    @Test
    fun `unsupported format emits unsupported error`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } throws UnsupportedComicFormatException("pdf later")
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading, awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val error = assertInstanceOf(ReaderUiState.Error::class.java, awaitItem())
                assertEquals(R.string.reader_error_unsupported, error.messageRes)
            }
        }

    @Test
    fun `loadPage delegates to the open source`() =
        runTest(dispatcher) {
            val source = fakeSource(pages = 4)
            coEvery { factory.open(input) } returns source
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val result = vm.loadPage(2)

            assertEquals(2, assertInstanceOf(PageResult.Image::class.java, result).page.index)
            coVerify { source.openPage(2) }
        }

    @Test
    fun `loadPage returns Failed when no source is open`() =
        runTest(dispatcher) {
            val result = viewModel().loadPage(0)
            assertEquals(
                PageError.MissingEntry,
                assertInstanceOf(PageResult.Failed::class.java, result).reason,
            )
        }
}
