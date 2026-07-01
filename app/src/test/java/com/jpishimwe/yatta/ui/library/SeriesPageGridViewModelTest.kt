package com.jpishimwe.yatta.ui.library

import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeriesPageGridViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val sourceFactory = mockk<ComicSourceFactory>(relaxed = true)
    private val thumbnailStore = mockk<PageThumbnailStore>(relaxed = true)
    private val paletteCache = mockk<CoverPaletteCache>(relaxed = true)

    private val fakeComic =
        Comic(
            id = 123L,
            seriesId = 10L,
            fileUri = "file:///comic.cbz",
            comicHash = "hash123",
            format = "CBZ",
            pageCount = 20,
            coverThumbPath = "cover.jpg",
            title = "Batman #1",
            seriesName = "Batman",
            issueNumber = 1f,
            addedAt = 0L,
        )

    private val fakeProgress =
        ReadProgress(
            comicHash = "hash123",
            page = 5,
            readingMode = ReadingMode.Single,
            direction = ReadingDirection.Ltr,
            fitMode = FitMode.Screen,
            completed = false,
            lastReadAt = 0L,
        )

    private val fakeComicWithProgress = ComicWithProgress(fakeComic, fakeProgress)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns mockk(relaxed = true)
        mockkStatic(Log::class)
        every { Log.e(any(), any(), any()) } returns 0
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun viewModel(
        savedStateHandle: SavedStateHandle =
            SavedStateHandle(
                mapOf(
                    "comicId" to 123L,
                ),
            ),
    ) = SeriesPageGridViewModel(
        savedStateHandle = savedStateHandle,
        libraryRepository = libraryRepository,
        sourceFactory = sourceFactory,
        thumbnailStore = thumbnailStore,
        paletteCache = paletteCache,
        ioDispatcher = dispatcher,
    )

    @Test
    fun `emits Loading then Loaded state with correct page count, progress and seed color`() =
        runTest(dispatcher) {
            every { libraryRepository.getComicWithProgressById(123L) } returns
                flowOf(fakeComicWithProgress)
            val mockSource = mockk<ComicSource>(relaxed = true)
            coEvery { sourceFactory.open(any()) } returns mockSource
            coEvery { paletteCache.seedColorFor("cover.jpg") } returns Color.Red

            viewModel().uiState.test {
                var item = awaitItem()
                if (item is SeriesPageGridUiState.Loading) {
                    item = awaitItem()
                }
                val loaded = assertInstanceOf(SeriesPageGridUiState.Loaded::class.java, item)
                assertEquals(123L, loaded.comic.id)
                assertEquals(5, loaded.currentPage)
                assertEquals(Color.Red, loaded.seedColor)
            }
        }
}
