package com.jpishimwe.yatta.ui.settings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.scan.CoverThumbnailStore
import com.jpishimwe.yatta.model.AppSettings
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Real [PageExtractionCache]/[PageThumbnailStore]/[CoverThumbnailStore] over a temp dir rather than
 * mocks — they're pure `java.io.File` by design (settings-truth-plan Tests). Room access is mocked,
 * matching [com.jpishimwe.yatta.data.LibraryRepositoryTest]'s own convention for the same DAOs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @TempDir
    lateinit var dir: File

    private val libraryDao = mockk<LibraryDao>(relaxed = true)
    private val seriesDao = mockk<SeriesDao>(relaxed = true)
    private val comicDao = mockk<ComicDao>(relaxed = true)
    private val readProgressDao = mockk<ReadProgressDao>(relaxed = true)
    private val appSettingsStore = mockk<AppSettingsStore>(relaxed = true)
    private val filterSettingsStore = mockk<FilterSettingsStore>(relaxed = true)

    private lateinit var pageExtractionCache: PageExtractionCache
    private lateinit var pageThumbnailStore: PageThumbnailStore
    private lateinit var coverThumbnailStore: CoverThumbnailStore
    private lateinit var libraryRepository: LibraryRepository

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { appSettingsStore.settings } returns MutableStateFlow(AppSettings())
        every { filterSettingsStore.globalDefault } returns MutableStateFlow(PageFilterSpec.None)
        pageExtractionCache = PageExtractionCache(root = File(dir, "pages"), maxBytes = 10_000_000)
        pageThumbnailStore =
            PageThumbnailStore(root = File(dir, "page-thumbs"), maxBytes = 10_000_000)
        coverThumbnailStore = CoverThumbnailStore(thumbsDir = File(dir, "thumbs2"))
        libraryRepository =
            LibraryRepository(libraryDao, seriesDao, comicDao, readProgressDao, coverThumbnailStore)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        pageExtractionCache: PageExtractionCache = this.pageExtractionCache,
        pageThumbnailStore: PageThumbnailStore = this.pageThumbnailStore,
        coverThumbnailStore: CoverThumbnailStore = this.coverThumbnailStore,
    ) = SettingsViewModel(
        appSettingsStore = appSettingsStore,
        libraryRepository = libraryRepository,
        pageExtractionCache = pageExtractionCache,
        pageThumbnailStore = pageThumbnailStore,
        coverThumbnailStore = coverThumbnailStore,
        filterSettingsStore = filterSettingsStore,
        ioDispatcher = dispatcher,
    )

    private suspend fun ReceiveTurbine<SettingsUiState>.awaitUntil(
        predicate: (SettingsUiState) -> Boolean,
    ): SettingsUiState {
        var state = awaitItem()
        while (!predicate(state)) state = awaitItem()
        return state
    }

    private suspend fun ReceiveTurbine<SettingsUiState>.awaitSettled(): SettingsUiState =
        awaitUntil {
            it.pageCacheState !is StorageState.Calculating &&
                it.coverThumbnailState !is StorageState.Calculating
        }

    @Test
    fun `page cache and cover thumbnail sizes surface independently`() =
        runTest(dispatcher) {
            pageExtractionCache.getOrPut("comic", 0) { it.writeBytes(ByteArray(100)) }
            coverThumbnailStore.thumbFileFor("hash-1").writeBytes(ByteArray(40))

            viewModel().uiState.test {
                val settled = awaitSettled()
                assertEquals(StorageState.Ready(100L), settled.pageCacheState)
                assertEquals(StorageState.Ready(40L), settled.coverThumbnailState)
            }
        }

    @Test
    fun `clearing the page cache re-reads and reports the new size`() =
        runTest(dispatcher) {
            pageExtractionCache.getOrPut("comic", 0) { it.writeBytes(ByteArray(100)) }
            val vm = viewModel()

            vm.uiState.test {
                val settled = awaitSettled()
                assertEquals(StorageState.Ready(100L), settled.pageCacheState)

                vm.onEvent(SettingsEvent.ClearPageCache)

                val afterClear = awaitUntil { it.pageCacheState == StorageState.Ready(0L) }
                assertEquals(StorageState.Ready(0L), afterClear.pageCacheState)
            }
        }

    @Test
    fun `clearing cover thumbnails re-reads, reports zero, and nulls the DB column`() =
        runTest(dispatcher) {
            coverThumbnailStore.thumbFileFor("hash-1").writeBytes(ByteArray(40))
            coEvery { comicDao.clearAllCoverThumbPaths() } returns Unit
            val vm = viewModel()

            vm.uiState.test {
                val settled = awaitSettled()
                assertEquals(StorageState.Ready(40L), settled.coverThumbnailState)

                vm.onEvent(SettingsEvent.ClearCoverThumbnails)

                val afterClear = awaitUntil { it.coverThumbnailState == StorageState.Ready(0L) }
                assertEquals(StorageState.Ready(0L), afterClear.coverThumbnailState)
            }
            coVerify { comicDao.clearAllCoverThumbPaths() }
        }

    @Test
    fun `uiState surfaces the global filter default from FilterSettingsStore`() =
        runTest(dispatcher) {
            val savedSpec = PageFilterSpec(brightness = 0.2f, sharpen = true)
            every { filterSettingsStore.globalDefault } returns MutableStateFlow(savedSpec)

            viewModel().uiState.test {
                val settled = awaitSettled()
                assertEquals(savedSpec, settled.globalFilterDefault)
            }
        }

    @Test
    fun `ResetGlobalFilterDefault saves PageFilterSpec-None to the global scope`() =
        runTest(dispatcher) {
            val vm = viewModel()

            vm.onEvent(SettingsEvent.ResetGlobalFilterDefault)

            coVerify { filterSettingsStore.save(null, PageFilterSpec.None) }
        }

    @Test
    fun `a throwing page-cache read yields Failed rather than a stuck Calculating`() =
        runTest(dispatcher) {
            val brokenPageCache = mockk<PageExtractionCache>()
            every { brokenPageCache.sizeBytes() } throws RuntimeException("disk error")

            viewModel(pageExtractionCache = brokenPageCache).uiState.test {
                val settled =
                    awaitUntil {
                        it.pageCacheState !is StorageState.Calculating &&
                            it.coverThumbnailState !is StorageState.Calculating
                    }
                assertEquals(StorageState.Failed, settled.pageCacheState)
                // The cover-thumbnail row is unaffected by the page-cache row's failure.
                assertEquals(StorageState.Ready(0L), settled.coverThumbnailState)
            }
        }

    @Test
    fun `a throwing cover-thumbnail read yields Failed rather than a stuck Calculating`() =
        runTest(dispatcher) {
            val brokenCoverStore = mockk<CoverThumbnailStore>()
            coEvery { brokenCoverStore.sizeBytes() } throws RuntimeException("disk error")

            viewModel(coverThumbnailStore = brokenCoverStore).uiState.test {
                val settled = awaitUntil { it.coverThumbnailState !is StorageState.Calculating }
                assertEquals(StorageState.Failed, settled.coverThumbnailState)
            }
        }

    /** A4: `stateIn`'s `initialValue = SettingsUiState()` is the synthetic cold-start default —
     * pinned here as a plain data check, since `UnconfinedTestDispatcher` resolves this ViewModel's
     * whole `combine` chain synchronously on first subscription (nothing here truly suspends), so no
     * live subscriber in this harness ever observes that synthetic value on the wire — only real
     * hardware, with a genuinely async DataStore read, has a window where it is live. */
    @Test
    fun `the synthetic cold-start default reports settingsLoaded false`() {
        assertEquals(false, SettingsUiState().settingsLoaded)
    }

    /** The other half of A4: once a real `combine` emission has landed, `settingsLoaded` stays true
     * — including across a later re-emission (a clear-and-reread cycle), which is what "never
     * reverts" actually guards against. */
    @Test
    fun `settingsLoaded stays true across a later re-read`() =
        runTest(dispatcher) {
            pageExtractionCache.getOrPut("comic", 0) { it.writeBytes(ByteArray(100)) }
            val vm = viewModel()

            vm.uiState.test {
                val settled = awaitSettled()
                assertTrue(settled.settingsLoaded, "a real combine emission must report loaded")

                vm.onEvent(SettingsEvent.ClearPageCache)

                val afterClear = awaitUntil { it.pageCacheState == StorageState.Ready(0L) }
                assertTrue(
                    afterClear.settingsLoaded,
                    "settingsLoaded must not revert to false on a later re-read",
                )
            }
        }
}
