package com.jpishimwe.yatta.ui.library

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.work.WorkManager
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.MetadataWriteRepository
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeriesDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val workManager = mockk<WorkManager>(relaxed = true)
    private val metadataWriteRepository = mockk<MetadataWriteRepository>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)

    private val fakeComic =
        Comic(
            id = 5L,
            seriesId = 7L,
            fileUri = "content://file/5",
            comicHash = "hash5",
            format = "CBZ",
            pageCount = 120,
            coverThumbPath = null,
            title = "Issue 5",
            seriesName = "Berserk",
            issueNumber = 5f,
            addedAt = 0L,
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { libraryRepository.getSeriesById(7L) } returns flowOf(null)
        every { libraryRepository.getComicsForSeries(7L) } returns flowOf(emptyList())
        every { metadataWriteRepository.writeState(7L) } returns flowOf(mockk(relaxed = true))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        SeriesDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("seriesId" to 7L)),
            libraryRepository = libraryRepository,
            workManager = workManager,
            metadataWriteRepository = metadataWriteRepository,
            context = context,
            ioDispatcher = dispatcher,
            paletteCache = mockk<CoverPaletteCache>(relaxed = true),
        )

    @Test
    fun `markComicRead delegates to repository with the comic's hash and page count`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.markComicRead("hash5", 120) } returns Unit

            viewModel().markComicRead(ComicWithProgress(fakeComic, null))

            coVerify { libraryRepository.markComicRead("hash5", 120) }
        }

    @Test
    fun `markComicUnread delegates to repository with the comic's hash`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.markComicUnread("hash5") } returns Unit

            viewModel().markComicUnread(ComicWithProgress(fakeComic, null))

            coVerify { libraryRepository.markComicUnread("hash5") }
        }

    @Test
    fun `setAsSeriesCover delegates to repository with this VM's series id and the comic id`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.setSeriesCover(7L, 5L) } returns Unit

            viewModel().setAsSeriesCover(ComicWithProgress(fakeComic, null))

            coVerify { libraryRepository.setSeriesCover(7L, 5L) }
        }
}
