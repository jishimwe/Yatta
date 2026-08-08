package com.jpishimwe.yatta.ui.metadata

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.MetadataWriteRepository
import com.jpishimwe.yatta.data.metadata.MetadataProvider
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.domain.comic.ComicDetailLoader
import com.jpishimwe.yatta.domain.comic.ComicFileDetail
import com.jpishimwe.yatta.model.AggregateVolume
import com.jpishimwe.yatta.model.AppSettings
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesAggregate
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataMatchViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val libraryRepository = mockk<LibraryRepository>()
    private val metadataProvider = mockk<MetadataProvider>()
    private val metadataWriteRepository = mockk<MetadataWriteRepository>()
    private val comicDetailLoader = mockk<ComicDetailLoader>()
    private val appSettingsStore = mockk<AppSettingsStore>(relaxed = true)

    private val series =
        Series(
            id = 10L,
            libraryId = 1L,
            name = "Monster",
            coverThumbPath = null,
            readingDirection = null,
            comicCount = 2,
            readingStatus = ReadingStatus.Unread,
        )

    private fun comic(
        id: Long,
        issueNumber: Float?,
    ) = Comic(
        id = id,
        seriesId = 10L,
        fileUri = "content://x/$id",
        comicHash = "hash-$id",
        format = "CBZ",
        pageCount = 200,
        coverThumbPath = null,
        title = null,
        seriesName = "Monster",
        issueNumber = issueNumber,
        addedAt = 0,
    )

    private val searchResult =
        SeriesMetadata(
            id = "manga-1",
            title = "Monster",
            coverUrl = null,
            year = 1994,
            author = "Naoki Urasawa",
            artist = "Naoki Urasawa",
            status = "completed",
            demographic = "seinen",
            summary = "A thriller.",
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { libraryRepository.getSeriesById(10L) } returns flowOf(series)
        every { libraryRepository.getComicsForSeries(10L) } returns
            flowOf(
                listOf(
                    ComicWithProgress(comic(1, 1.0f), null),
                    ComicWithProgress(comic(2, 2.0f), null),
                ),
            )
        coEvery { libraryRepository.getLockedFieldsForSeries(10L) } returns emptyMap()
        every { appSettingsStore.settings } returns flowOf(AppSettings())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        MetadataMatchViewModel(
            seriesId = 10L,
            libraryRepository = libraryRepository,
            metadataProvider = metadataProvider,
            metadataWriteRepository = metadataWriteRepository,
            comicDetailLoader = comicDetailLoader,
            appSettingsStore = appSettingsStore,
        )

    @Test
    fun `prefills query with series name and auto-searches`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))

            viewModel().uiState.test {
                val state = awaitItem() as MetadataMatchUiState.Search
                assertEquals("Monster", state.query)
                assertEquals(listOf(searchResult), state.results)
                assertEquals(false, state.isSearching)
            }
        }

    @Test
    fun `search failure surfaces error message`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.failure(RuntimeException("boom"))

            viewModel().uiState.test {
                val state = awaitItem() as MetadataMatchUiState.Search
                assertEquals("boom", state.error)
                assertTrue(state.results.isEmpty())
            }
        }

    /** A1/D1: the injection this ViewModel held unused must actually reach the provider call. */
    @Test
    fun `search is run with the title language configured in settings`() =
        runTest(dispatcher) {
            every { appSettingsStore.settings } returns
                flowOf(AppSettings(titleLanguage = TitleLanguage.Romaji))
            coEvery { metadataProvider.search("Monster", TitleLanguage.Romaji) } returns
                Result.success(listOf(searchResult))

            viewModel().uiState.test {
                val state = awaitItem() as MetadataMatchUiState.Search
                assertEquals(listOf(searchResult), state.results)
            }

            coVerify { metadataProvider.search("Monster", TitleLanguage.Romaji) }
        }

    /** [MetadataMatchEvent.ResultSelected] emits an `isLoading = true` Review before the loaded one. */
    private suspend fun ReceiveTurbine<MetadataMatchUiState>.awaitLoadedReview():
        MetadataMatchUiState.Review {
        var item = awaitItem() as MetadataMatchUiState.Review
        while (item.isLoading) {
            item = awaitItem() as MetadataMatchUiState.Review
        }
        return item
    }

    @Test
    fun `selecting a result loads the aggregate and builds a match plan`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )

            val vm = viewModel()
            vm.uiState.test {
                awaitItem() // initial Search
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))

                val review = awaitLoadedReview()
                assertEquals(2, review.entries.size)
                assertEquals("1", review.entries[0].entry.matchedVolume)
                assertEquals("2", review.entries[1].entry.matchedVolume)
                assertEquals(listOf("1", "2"), review.availableVolumes)
            }
        }

    @Test
    fun `selecting a result populates each entry's locked fields from Room`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )
            coEvery { libraryRepository.getLockedFieldsForSeries(10L) } returns
                mapOf(1L to setOf(MetadataField.Writer, MetadataField.Genre))

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))

                val review = awaitLoadedReview()
                assertEquals(
                    setOf(MetadataField.Writer, MetadataField.Genre),
                    review.entries.first { it.comic.id == 1L }.lockedFields,
                )
                // Not present in the repository's map at all — not just an empty set — still resolves
                // to no locks rather than propagating a missing-key crash.
                assertTrue(
                    review.entries
                        .first { it.comic.id == 2L }
                        .lockedFields
                        .isEmpty(),
                )
            }
        }

    @Test
    fun `edition series defaults every entry to series-only and surfaces the label`() =
        runTest(dispatcher) {
            // A Deluxe Edition's volumes don't line up with the provider's original numbering, so
            // the match must not write the source's volume numbers over the user's.
            every { libraryRepository.getSeriesById(10L) } returns
                flowOf(series.copy(name = "Monster Perfect Edition"))
            coEvery { metadataProvider.search(any()) } returns Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )

            val vm = viewModel()
            vm.uiState.test {
                awaitItem() // initial Search
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))

                val review = awaitLoadedReview()
                assertEquals("Perfect Edition", review.editionLabel)
                assertTrue(review.entries.all { it.entry.applySeriesOnly })
                // The matched volume is still populated so the user can opt an entry back in.
                assertEquals("1", review.entries[0].entry.matchedVolume)
            }
        }

    @Test
    fun `non-edition series does not force series-only`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))

                val review = awaitLoadedReview()
                assertNull(review.editionLabel)
                assertTrue(review.entries.none { it.entry.applySeriesOnly })
            }
        }

    @Test
    fun `toggle skip flips only the targeted entry`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                awaitLoadedReview()

                vm.onEvent(MetadataMatchEvent.ToggleSkip(1L))
                val updated = awaitItem() as MetadataMatchUiState.Review
                assertTrue(
                    updated.entries
                        .first { it.comic.id == 1L }
                        .entry.skipped,
                )
                assertTrue(
                    !updated.entries
                        .first { it.comic.id == 2L }
                        .entry.skipped,
                )
            }
        }

    @Test
    fun `set series only for all applies to every entry at once`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                val review = awaitLoadedReview()
                assertFalse(review.seriesOnly)

                vm.onEvent(MetadataMatchEvent.SetSeriesOnlyForAll(true))
                val on = awaitItem() as MetadataMatchUiState.Review
                assertTrue(on.entries.all { it.entry.applySeriesOnly })
                assertTrue(on.seriesOnly)

                vm.onEvent(MetadataMatchEvent.SetSeriesOnlyForAll(false))
                val off = awaitItem() as MetadataMatchUiState.Review
                assertTrue(off.entries.none { it.entry.applySeriesOnly })
                assertFalse(off.seriesOnly)
            }
        }

    @Test
    fun `bar counts track both skipping and matching`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            // Only volume 1 exists upstream, so comic 2 (issue 2) finds no volume.
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(SeriesAggregate(listOf(AggregateVolume("1", 8))))

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))

                val review = awaitLoadedReview()
                assertEquals(2, review.includedCount)
                assertEquals(1, review.unmatchedCount)

                // Skipping the unmatched one drops it from both counts: it is no longer going to be
                // written, so it is no longer a problem to warn about.
                vm.onEvent(MetadataMatchEvent.ToggleSkip(2L))
                val skipped = awaitItem() as MetadataMatchUiState.Review
                assertEquals(1, skipped.includedCount)
                assertEquals(0, skipped.unmatchedCount)
            }
        }

    @Test
    fun `back to search restores the search step`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(SeriesAggregate(emptyList()))

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                awaitLoadedReview()

                vm.onEvent(MetadataMatchEvent.BackToSearch)
                val backToSearch = awaitItem() as MetadataMatchUiState.Search
                assertEquals("Monster", backToSearch.query)
            }
        }

    @Test
    fun `remap volume clears chapter count`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                awaitLoadedReview()

                vm.onEvent(MetadataMatchEvent.RemapVolume(2L, null))
                val updated = awaitItem() as MetadataMatchUiState.Review
                val entry = updated.entries.first { it.comic.id == 2L }.entry
                assertNull(entry.matchedVolume)
                assertNull(entry.chapterCount)
            }
        }

    @Test
    fun `open diff loads the comic's file and projects it against this entry's own match`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )
            coEvery { comicDetailLoader.loadFile(comic(1, 1.0f)) } returns
                ComicFileDetail(metadata = null, isConvertible = false)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                awaitLoadedReview()

                vm.onEvent(MetadataMatchEvent.OpenDiff(1L))
                val loading = awaitItem() as MetadataMatchUiState.Review
                assertEquals(
                    ComicDiffState.Loading(1L),
                    loading.openDiff,
                )

                val loaded = awaitItem() as MetadataMatchUiState.Review
                val diff = loaded.openDiff as ComicDiffState.Loaded
                assertEquals(1L, diff.comicId)
                // Comic 1 matched volume "1" — the diff must reflect this row's own match, not some
                // other entry's.
                assertTrue(diff.fields.isNotEmpty())
            }
        }

    @Test
    fun `close diff clears the open diff state`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )
            coEvery { comicDetailLoader.loadFile(any()) } returns
                ComicFileDetail(metadata = null, isConvertible = false)

            val vm = viewModel()
            vm.uiState.test {
                awaitItem()
                vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                awaitLoadedReview()

                vm.onEvent(MetadataMatchEvent.OpenDiff(1L))
                awaitItem() // Loading
                awaitItem() // Loaded

                vm.onEvent(MetadataMatchEvent.CloseDiff)
                val closed = awaitItem() as MetadataMatchUiState.Review
                assertNull(closed.openDiff)
            }
        }

    @Test
    fun `confirm write back excludes skipped entries and fires matchCommitted`() =
        runTest(dispatcher) {
            coEvery { metadataProvider.search("Monster") } returns
                Result.success(listOf(searchResult))
            coEvery { metadataProvider.aggregate("manga-1") } returns
                Result.success(
                    SeriesAggregate(listOf(AggregateVolume("1", 8), AggregateVolume("2", 7))),
                )
            val planSlot = slot<MetadataWritePlan>()
            every { metadataWriteRepository.enqueueWriteBack(capture(planSlot)) } just runs

            val vm = viewModel()
            vm.matchCommitted.test {
                vm.uiState.test {
                    awaitItem()
                    vm.onEvent(MetadataMatchEvent.ResultSelected(searchResult))
                    awaitLoadedReview()

                    vm.onEvent(MetadataMatchEvent.ToggleSkip(1L))
                    awaitItem()

                    vm.onEvent(MetadataMatchEvent.ConfirmWriteBack)
                }
                awaitItem()

                verify(exactly = 1) { metadataWriteRepository.enqueueWriteBack(any()) }
                val plan = planSlot.captured
                assertEquals(10L, plan.seriesId)
                assertEquals(1L, plan.libraryId)
                assertEquals(listOf(2L), plan.items.map { it.comicId })
            }
        }
}
