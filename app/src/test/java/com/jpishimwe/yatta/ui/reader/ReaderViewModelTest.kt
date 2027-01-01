package com.jpishimwe.yatta.ui.reader

import android.net.Uri
import androidx.compose.ui.unit.IntSize
import app.cash.turbine.test
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.ComicSettings
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.scan.CoverThumbnailExtractor
import com.jpishimwe.yatta.data.scan.VolumeAvailability
import com.jpishimwe.yatta.model.AppSettings
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import com.jpishimwe.yatta.reader.comicIdFor
import com.jpishimwe.yatta.reader.decode.MemoryBudget
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.decode.SpreadCompositor
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    @TempDir
    lateinit var tempDir: File

    private val dispatcher = UnconfinedTestDispatcher()
    private val factory = mockk<ComicSourceFactory>()
    private val settingsStore = mockk<ComicSettingsStore>(relaxed = true)
    private val appSettingsStore = mockk<AppSettingsStore>(relaxed = true)
    private val filterSettingsStore = mockk<FilterSettingsStore>(relaxed = true)
    private val libraryRepository = mockk<LibraryRepository>(relaxed = true)
    private val coverExtractor = mockk<CoverThumbnailExtractor>(relaxed = true)

    // Default: the volume is present, so a failed open is never attributed to a missing drive.
    private val volumeAvailability =
        mockk<VolumeAvailability> { every { isMounted(any()) } returns true }
    private val paletteCache = mockk<CoverPaletteCache>(relaxed = true)
    private val sharpenShader = mockk<SharpenShader>(relaxed = true)
    private val input = ComicInput.Archive(mockk<Uri>())
    private lateinit var cache: PageExtractionCache
    private lateinit var thumbnailStore: PageThumbnailStore
    private lateinit var spreadCompositor: SpreadCompositor

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val budget = MemoryBudget(maxPageDimensionPx = 1024, maxDiskCacheBytes = 8L * 1024 * 1024)
        cache = PageExtractionCache(root = tempDir, maxBytes = budget.maxDiskCacheBytes)
        thumbnailStore =
            PageThumbnailStore(
                root = File(tempDir, "thumbs"),
                maxBytes = 4L * 1024 * 1024,
            )
        val sourceFactory = mockk<SubSamplingSourceFactory>()
        spreadCompositor =
            SpreadCompositor(
                cache = cache,
                budget = budget,
                sourceFactory = sourceFactory,
                ioDispatcher = dispatcher,
            )
        // Default: no saved settings (first open)
        coEvery { settingsStore.load(any()) } returns null
        // Default: no saved filter (first open) — unfiltered reading, matching PageFilterSpec.None
        coEvery { filterSettingsStore.load(any()) } returns PageFilterSpec.None
        // Default: app-wide reading direction default (LTR, matching AppSettings' own default)
        every { appSettingsStore.settings } returns flowOf(AppSettings())
        // Default: comic not in DB → no neighbours (defensive path)
        coEvery { libraryRepository.getComicByUri(any()) } returns null
        // Default: no series direction stored (rung 2 of resolveReadingDirection is a no-op)
        coEvery { libraryRepository.getSeriesDirection(any()) } returns null
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        ReaderViewModel(
            factory,
            cache,
            thumbnailStore,
            spreadCompositor,
            settingsStore,
            appSettingsStore,
            filterSettingsStore,
            libraryRepository,
            coverExtractor,
            volumeAvailability,
            paletteCache,
            sharpenShader,
            dispatcher,
        )

    private fun fakeSource(pages: Int): ComicSource =
        mockk(relaxed = true) {
            coEvery { pageCount } returns pages
            coEvery { openPage(any()) } answers {
                PageResult.Image(PageImage(index = firstArg(), source = mockk(relaxed = true)))
            }
            // Relaxed mocks fabricate non-null field values (e.g. "" / 0) for an unstubbed
            // ComicMetadata, which would make loadMetadataSummary's state.copy(writer/year)
            // a genuinely distinct emission and break the turbine sequence assertions below.
            coEvery { metadata() } returns null
        }

    /** A [fakeSource] whose `metadata()` reports a real `ComicInfo.xml` reading direction — for
     * exercising `resolveReadingDirection`'s rung 3, which `fakeSource`'s default deliberately
     * suppresses (see its comment). */
    private fun fakeSourceWithDirection(
        pages: Int,
        direction: ReadingDirection,
    ): ComicSource =
        fakeSource(pages).also {
            coEvery { it.metadata() } returns
                ComicMetadata(pageCount = pages, readingDirection = direction)
        }

    /**
     * Injects `input` as [VolumeNavigator.nextInput] on this VM's `volumeNavigator` collaborator,
     * bypassing two reflection hops (VM -> collaborator -> its private-setter field) because
     * `Uri.parse` is unavailable in JVM unit tests — [ComicWithProgress.toReaderInput] silently
     * fails to populate it via the real `resolveNeighbours` path, so tests exercising
     * `OpenAdjacent`/`ResolveVolumeSwitch` need to set it directly.
     */
    private fun ReaderViewModel.injectNextInput(input: ComicInput) {
        val navigator =
            javaClass.getDeclaredField("volumeNavigator").apply { isAccessible = true }.get(this)
        navigator.javaClass.getDeclaredField("nextInput").apply {
            isAccessible = true
            set(navigator, input)
        }
    }

    @Test
    fun `open emits Loaded with the source page count`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 7)
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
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
    fun `SetReadingMode updates reading mode`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                val initial = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingMode.Single, initial.readingMode)

                vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.Spread))
                assertEquals(
                    ReadingMode.Spread,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).readingMode,
                )

                vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.WebtoonVertical))
                assertEquals(
                    ReadingMode.WebtoonVertical,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).readingMode,
                )
            }
        }

    @Test
    fun `SetDirection updates reading direction`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                val initial = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingDirection.Ltr, initial.direction)

                vm.onEvent(ReaderEvent.SetDirection(ReadingDirection.Rtl))
                assertEquals(
                    ReadingDirection.Rtl,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).direction,
                )
            }
        }

    @Test
    fun `SetReadingMode and SetDirection ignored when not Loaded`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                // No crash; still Loading
                vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.Spread))
                vm.onEvent(ReaderEvent.SetDirection(ReadingDirection.Rtl))
                expectNoEvents()
            }
        }

    @Test
    fun `open failure emits generic error`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } throws IllegalStateException("boom")
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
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
                assertEquals(ReaderUiState.Loading(), awaitItem())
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

    @Test
    fun `loadSpread returns Failed when no source is open`() =
        runTest(dispatcher) {
            val result = viewModel().loadSpread(0, 1)
            assertInstanceOf(PageResult.Failed::class.java, result)
        }

    @Test
    fun `loadSpread delegates to loadPage when left index is -1`() =
        runTest(dispatcher) {
            val source = fakeSource(pages = 5)
            coEvery { factory.open(input) } returns source
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val result = vm.loadSpread(-1, 0)
            assertInstanceOf(PageResult.Image::class.java, result)
            assertEquals(0, (result as PageResult.Image).page.index)
        }

    @Test
    fun `loadSpread delegates to loadPage when right index is -1`() =
        runTest(dispatcher) {
            val source = fakeSource(pages = 5)
            coEvery { factory.open(input) } returns source
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val result = vm.loadSpread(4, -1)
            assertInstanceOf(PageResult.Image::class.java, result)
            assertEquals(4, (result as PageResult.Image).page.index)
        }

    // -------------------------------------------------------------------------
    // Sub-milestone 1c: fit mode, resume, prefetch
    // -------------------------------------------------------------------------

    @Test
    fun `SetFitMode updates fit mode`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                val initial = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(FitMode.Screen, initial.fitMode)

                vm.onEvent(ReaderEvent.SetFitMode(FitMode.Width))
                assertEquals(
                    FitMode.Width,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).fitMode,
                )

                vm.onEvent(ReaderEvent.SetFitMode(FitMode.Smart))
                assertEquals(
                    FitMode.Smart,
                    assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem()).fitMode,
                )
            }
        }

    @Test
    fun `SetFitMode ignored when not Loaded`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.SetFitMode(FitMode.Width))
                expectNoEvents()
            }
        }

    @Test
    fun `open restores saved settings from store`() =
        runTest(dispatcher) {
            val saved =
                ComicSettings(
                    page = 4,
                    readingMode = ReadingMode.Spread,
                    direction = ReadingDirection.Rtl,
                    fitMode = FitMode.Height,
                    // Pinned so the restored direction isn't shadowed by the (unpinned-by-default)
                    // rung-4 app default — see resolveReadingDirection's precedence chain.
                    directionPinned = true,
                )
            coEvery { settingsStore.load(any()) } returns saved
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(4, loaded.currentPage)
                assertEquals(ReadingMode.Spread, loaded.readingMode)
                assertEquals(ReadingDirection.Rtl, loaded.direction)
                assertEquals(FitMode.Height, loaded.fitMode)
            }
        }

    @Test
    fun `open falls back to the app default direction when no comic setting is saved`() =
        runTest(dispatcher) {
            every { appSettingsStore.settings } returns
                flowOf(AppSettings(defaultReadingDirection = ReadingDirection.Rtl))
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingDirection.Rtl, loaded.direction)
            }
        }

    @Test
    fun `open falls back to the app default reading mode when no comic setting is saved`() =
        runTest(dispatcher) {
            every { appSettingsStore.settings } returns
                flowOf(AppSettings(defaultReadingMode = ReadingMode.WebtoonVertical))
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingMode.WebtoonVertical, loaded.readingMode)
            }
        }

    @Test
    fun `open prefers a pinned saved comic direction over the app-wide default`() =
        runTest(dispatcher) {
            every { appSettingsStore.settings } returns
                flowOf(AppSettings(defaultReadingDirection = ReadingDirection.Rtl))
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 0,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    directionPinned = true,
                )
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingDirection.Ltr, loaded.direction)
            }
        }

    @Test
    fun `settings are saved when page changes`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.PageChanged(3))

            coVerify { settingsStore.save(any(), match { it.page == 3 }) }
        }

    @Test
    fun `settings are saved when reading mode changes`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.WebtoonVertical))

            coVerify {
                settingsStore.save(
                    any(),
                    match {
                        it.readingMode ==
                            ReadingMode.WebtoonVertical
                    },
                )
            }
        }

    @Test
    fun `settings are saved when fit mode changes`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.SetFitMode(FitMode.Smart))

            coVerify { settingsStore.save(any(), match { it.fitMode == FitMode.Smart }) }
        }

    @Test
    fun `settings are saved when direction changes`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.SetDirection(ReadingDirection.Rtl))

            coVerify { settingsStore.save(any(), match { it.direction == ReadingDirection.Rtl }) }
        }

    // -------------------------------------------------------------------------
    // Reading direction resolution: pinned > series > ComicInfo > app default
    // -------------------------------------------------------------------------

    @Test
    fun `unpinned saved direction is ignored and the series direction wins`() =
        runTest(dispatcher) {
            // This is the reported bug: a direction that merely rode along with saved page
            // progress (directionPinned = false) must not shadow the series direction.
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 0,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    directionPinned = false,
                )
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            coEvery { libraryRepository.getSeriesDirection(99L) } returns ReadingDirection.Rtl
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Rtl, loaded.direction)
        }

    @Test
    fun `pinned saved direction beats the series direction`() =
        runTest(dispatcher) {
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 0,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    directionPinned = true,
                )
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            coEvery { libraryRepository.getSeriesDirection(99L) } returns ReadingDirection.Rtl
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Ltr, loaded.direction)
        }

    @Test
    fun `ComicInfo direction applies when nothing else supplies one`() =
        runTest(dispatcher) {
            // setUp defaults: no saved settings, no series direction.
            coEvery { factory.open(input) } returns
                fakeSourceWithDirection(pages = 10, direction = ReadingDirection.Rtl)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Rtl, loaded.direction)
        }

    @Test
    fun `ComicInfo direction never overrides the series direction`() =
        runTest(dispatcher) {
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            coEvery { libraryRepository.getSeriesDirection(99L) } returns ReadingDirection.Rtl
            coEvery { factory.open(input) } returns
                fakeSourceWithDirection(pages = 10, direction = ReadingDirection.Ltr)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Rtl, loaded.direction)
        }

    @Test
    fun `direction falls back to the app default`() =
        runTest(dispatcher) {
            every { appSettingsStore.settings } returns
                flowOf(AppSettings(defaultReadingDirection = ReadingDirection.Rtl))
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Rtl, loaded.direction)
        }

    @Test
    fun `SetDirection persists directionPinned true`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.SetDirection(ReadingDirection.Rtl))

            coVerify {
                settingsStore.save(
                    any(),
                    match { it.direction == ReadingDirection.Rtl && it.directionPinned },
                )
            }
        }

    /** #32/N7: the direction pill's long-press "use for all comics" — mirrors
     * `saving as default writes the global key and leaves the per-comic entry alone`'s shape for
     * the page-filter default, applied to `AppSettingsStore.defaultReadingDirection` instead. */
    @Test
    fun `PromoteDirectionToDefault writes the app default without touching this comic's own pin`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            vm.onEvent(ReaderEvent.SetDirection(ReadingDirection.Rtl))

            vm.onEvent(ReaderEvent.PromoteDirectionToDefault)

            coVerify { appSettingsStore.setDefaultReadingDirection(ReadingDirection.Rtl) }

            // A subsequent page turn's persisted state still reflects the pin SetDirection made
            // above — the promotion is a pure side-write to AppSettingsStore, never a mutation of
            // directionOrigin/directionPinned.
            vm.onEvent(ReaderEvent.PageChanged(1))
            coVerify {
                settingsStore.save(
                    any(),
                    match { it.direction == ReadingDirection.Rtl && it.directionPinned },
                )
            }
        }

    @Test
    fun `PromoteDirectionToDefault is a no-op when not Loaded`() =
        runTest(dispatcher) {
            val vm = viewModel()

            vm.onEvent(ReaderEvent.PromoteDirectionToDefault)

            coVerify(exactly = 0) { appSettingsStore.setDefaultReadingDirection(any()) }
        }

    @Test
    fun `a page turn persists the direction unpinned`() =
        runTest(dispatcher) {
            // Regression test for the poisoning path: the series direction resolves the on-screen
            // direction, but a mere page turn must not pin it — otherwise the very next open would
            // shadow the series direction with this "saved" value forever.
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            coEvery { libraryRepository.getSeriesDirection(99L) } returns ReadingDirection.Rtl
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            vm.onEvent(ReaderEvent.PageChanged(1))

            coVerify {
                settingsStore.save(
                    any(),
                    match { it.direction == ReadingDirection.Rtl && !it.directionPinned },
                )
            }
        }

    @Test
    fun `late metadata from a previous comic does not change the current comic's direction`() =
        runTest(dispatcher) {
            // Comic A's ComicInfo direction resolves only after a gate is released — simulating it
            // arriving after boundary over-pull has already switched the reader to comic B.
            val metadataGate = CompletableDeferred<Unit>()
            val sourceA = fakeSource(pages = 5)
            coEvery { sourceA.metadata() } coAnswers {
                metadataGate.await()
                ComicMetadata(pageCount = 5, readingDirection = ReadingDirection.Rtl)
            }
            val sourceB = fakeSource(pages = 8)
            coEvery { factory.open(any()) } returnsMany listOf(sourceA, sourceB)

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            // Comic A is Loaded; its loadMetadataSummary job is parked on metadataGate.

            // Inject nextInput directly (Uri.parse is unavailable in JVM unit tests — see the
            // OpenAdjacent test's identical trick) and switch to comic B in place.
            val nextUri = mockk<Uri>(relaxed = true)
            vm.injectNextInput(ComicInput.Archive(nextUri))
            vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
            dispatcher.scheduler.advanceUntilIdle()

            val loadedB = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Ltr, loadedB.direction)

            // Release comic A's late metadata — it must not retroactively change comic B's direction.
            metadataGate.complete(Unit)
            dispatcher.scheduler.advanceUntilIdle()

            val stillB = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(ReadingDirection.Ltr, stillB.direction)
        }

    // -------------------------------------------------------------------------
    // Window adaptivity (Pillar A): reading-mode pin + auto-switch reconciliation
    // -------------------------------------------------------------------------

    @Test
    fun `manual SetReadingMode pins the mode`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                val initial = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertFalse(initial.readingModeUserPinned)

                vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.Spread))
                val after = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingMode.Spread, after.readingMode)
                assertTrue(after.readingModeUserPinned)
            }
            // Manual selection persists both the mode and the pin.
            coVerify {
                settingsStore.save(
                    any(),
                    match { it.readingMode == ReadingMode.Spread && it.readingModePinned },
                )
            }
        }

    @Test
    fun `auto SetReadingMode neither pins nor persists`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                val initial = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertFalse(initial.readingModeUserPinned)

                vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.Spread, auto = true))
                val after = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(ReadingMode.Spread, after.readingMode)
                assertFalse(after.readingModeUserPinned)
            }
            // An auto switch must not touch the persisted per-comic settings (open itself never saves).
            coVerify(exactly = 0) { settingsStore.save(any(), any()) }
        }

    @Test
    fun `open with an explicitly pinned saved mode stays pinned`() =
        runTest(dispatcher) {
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 0,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    readingModePinned = true,
                )
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertTrue(loaded.readingModeUserPinned)
        }

    @Test
    fun `open with a saved but unpinned mode is not pinned so it still takes the window default`() =
        runTest(dispatcher) {
            // A mode that merely rode along with saved page progress (readingModePinned = false, the
            // default) must NOT suppress the window-width spread⇄single default — otherwise any comic
            // opened even once would be stuck on its last-saved mode forever.
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 3,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    readingModePinned = false,
                )
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertFalse(loaded.readingModeUserPinned)
        }

    @Test
    fun `open without a saved mode is unpinned so it takes the window default`() =
        runTest(dispatcher) {
            // setUp default: settingsStore.load returns null.
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertFalse(loaded.readingModeUserPinned)
        }

    // -------------------------------------------------------------------------
    // Reader immersion: neighbour resolution + OpenAdjacent + thumbnailFile
    // -------------------------------------------------------------------------

    private fun fakeComicRecord(
        hash: String,
        seriesId: Long = 99L,
        uri: String = "content://media/1",
    ) = Comic(
        id = 1L,
        seriesId = seriesId,
        fileUri = uri,
        comicHash = hash,
        format = "ZIP",
        pageCount = 5,
        coverThumbPath = null,
        title = "Issue 1",
        seriesName = "Series",
        issueNumber = 1f,
        addedAt = 0L,
    )

    private fun cwp(
        id: Long,
        hash: String,
        seriesId: Long = 99L,
        progress: ReadProgress? = null,
    ) = ComicWithProgress(
        comic =
            Comic(
                id = id,
                seriesId = seriesId,
                fileUri = "content://media/$id",
                comicHash = hash,
                format = "ZIP",
                pageCount = 5,
                coverThumbPath = null,
                title = "Issue $id",
                seriesName = "Series",
                issueNumber = id.toFloat(),
                addedAt = id,
            ),
        progress = progress,
    )

    private fun readProgress(
        hash: String,
        page: Int,
    ) = ReadProgress(
        comicHash = hash,
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        completed = false,
        lastReadAt = 0L,
    )

    @Test
    fun `neighbours are populated after open when series is found`() =
        runTest(dispatcher) {
            val uri = mockk<Uri>()
            val archiveInput = ComicInput.Archive(uri)
            coEvery { factory.open(archiveInput) } returns fakeSource(pages = 5)

            val prevHash = "prev"
            val currentHash = "current"
            val nextHash = "next"
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = currentHash)
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(listOf(cwp(1, prevHash), cwp(2, currentHash), cwp(3, nextHash)))

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(archiveInput))
            // Drain all pending coroutines (including the ioDispatcher-launched resolveNeighbours)
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals("Issue 1", loaded.previous?.title)
            assertEquals("Issue 3", loaded.next?.title)
        }

    @Test
    fun `neighbours stay null when comic is not in DB`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 3)
            coEvery { libraryRepository.getComicByUri(any()) } returns null

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertNull(loaded.previous)
            assertNull(loaded.next)
        }

    @Test
    fun `seriesVolumeLabel is populated after open when comic is found`() =
        runTest(dispatcher) {
            val uri = mockk<Uri>()
            val archiveInput = ComicInput.Archive(uri)
            coEvery { factory.open(archiveInput) } returns fakeSource(pages = 5)
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(listOf(cwp(1, "current")))

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(archiveInput))
            dispatcher.scheduler.advanceUntilIdle()

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals("Series — Vol. 01", loaded.seriesVolumeLabel)
        }

    @Test
    fun `seriesVolumeLabel stays null when comic is not in DB`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 3)
            coEvery { libraryRepository.getComicByUri(any()) } returns null

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertNull(loaded.seriesVolumeLabel)
        }

    @Test
    fun `OpenAdjacent next opens the next comic in-place`() =
        runTest(dispatcher) {
            // Uri.parse returns null in JVM unit tests; inject nextInput directly via reflection
            // so we can verify the openAdjacent dispatch and re-open path independently of URI parsing.
            coEvery { factory.open(any()) } returnsMany
                listOf(fakeSource(pages = 5), fakeSource(pages = 8))

            val vm = viewModel()
            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())

                // Inject nextInput (Uri.parse is unavailable in JVM unit tests, so toReaderInput()
                // returns null; bypass that via reflection to test the openAdjacent dispatch path)
                val nextUri = mockk<Uri>(relaxed = true)
                vm.injectNextInput(ComicInput.Archive(nextUri))

                vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
                val loading = assertInstanceOf(ReaderUiState.Loading::class.java, awaitItem())
                assertTrue(loading.isReopening)
                val second = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(8, second.pageCount)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `OpenAdjacent is a no-op when no neighbour is resolved`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 3)
            coEvery { libraryRepository.getComicByUri(any()) } returns null

            val vm = viewModel()
            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.Open(input))
                assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                // No neighbour → no state change
                vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
                expectNoEvents()
            }
        }

    // -------------------------------------------------------------------------
    // #24: OpenAdjacent(Next) into a volume with saved progress prompts instead
    // of silently resuming there.
    // -------------------------------------------------------------------------

    @Test
    fun `OpenAdjacent next with saved progress surfaces a prompt instead of opening`() =
        runTest(dispatcher) {
            val uri = mockk<Uri>()
            val archiveInput = ComicInput.Archive(uri)
            coEvery { factory.open(archiveInput) } returns fakeSource(pages = 5)
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(
                    listOf(
                        cwp(1, "prev"),
                        cwp(2, "current"),
                        cwp(3, "next", progress = readProgress("next", page = 41)),
                    ),
                )

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(archiveInput))
            dispatcher.scheduler.advanceUntilIdle()

            // Uri.parse is unavailable in JVM unit tests, so resolveNeighbours' toReaderInput()
            // silently fails to populate nextInput (see OpenAdjacent's own test above for the same
            // caveat) — inject it directly. nextSavedPage has no such dependency: it reads
            // ComicWithProgress.progress.page directly, so it's already populated for real above.
            val nextUri = mockk<Uri>(relaxed = true)
            vm.injectNextInput(ComicInput.Archive(nextUri))

            vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))

            // Still Loaded (not Loading) — the prompt doesn't open a new source.
            val prompted = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals("Issue 3", prompted.pendingVolumeSwitch?.title)
            assertEquals(41, prompted.pendingVolumeSwitch?.savedPage)
            coVerify(exactly = 1) { factory.open(any()) }
        }

    @Test
    fun `ResolveVolumeSwitch startFromBeginning opens the pending volume at page 0`() =
        runTest(dispatcher) {
            coEvery { factory.open(any()) } returnsMany
                listOf(fakeSource(pages = 5), fakeSource(pages = 8))
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(
                    listOf(
                        cwp(2, "current"),
                        cwp(3, "next", progress = readProgress("next", page = 41)),
                    ),
                )

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val nextUri = mockk<Uri>(relaxed = true)
            vm.injectNextInput(ComicInput.Archive(nextUri))

            vm.uiState.test {
                skipItems(1) // the Loaded state from Open, above
                vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
                assertNotNull(
                    (awaitItem() as ReaderUiState.Loaded).pendingVolumeSwitch,
                )

                vm.onEvent(ReaderEvent.ResolveVolumeSwitch(startFromBeginning = true))
                val loading = assertInstanceOf(ReaderUiState.Loading::class.java, awaitItem())
                assertTrue(loading.isReopening)
                val opened = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(0, opened.currentPage)
                assertNull(opened.pendingVolumeSwitch)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `ResolveVolumeSwitch resume opens the pending volume at its saved page`() =
        runTest(dispatcher) {
            coEvery { factory.open(any()) } returnsMany
                listOf(fakeSource(pages = 5), fakeSource(pages = 8))
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(
                    listOf(
                        cwp(2, "current"),
                        cwp(3, "next", progress = readProgress("next", page = 41)),
                    ),
                )
            // The re-opened comic's own saved page (a separate store from ComicWithProgress.progress
            // in production too — see ReaderViewModel.open, which loads via ComicSettingsStore).
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 41,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                )

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val nextUri = mockk<Uri>(relaxed = true)
            vm.injectNextInput(ComicInput.Archive(nextUri))

            vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
            assertNotNull(
                (vm.uiState.value as ReaderUiState.Loaded).pendingVolumeSwitch,
            )

            vm.onEvent(ReaderEvent.ResolveVolumeSwitch(startFromBeginning = false))
            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(41, loaded.currentPage)
            assertNull(loaded.pendingVolumeSwitch)
        }

    @Test
    fun `CancelVolumeSwitch clears pendingVolumeSwitch without opening the next volume`() =
        runTest(dispatcher) {
            coEvery { factory.open(any()) } returns fakeSource(pages = 5)
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(
                    listOf(
                        cwp(2, "current"),
                        cwp(3, "next", progress = readProgress("next", page = 41)),
                    ),
                )

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val nextUri = mockk<Uri>(relaxed = true)
            vm.injectNextInput(ComicInput.Archive(nextUri))

            vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
            assertNotNull((vm.uiState.value as ReaderUiState.Loaded).pendingVolumeSwitch)

            vm.onEvent(ReaderEvent.CancelVolumeSwitch)

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertNull(loaded.pendingVolumeSwitch)
            coVerify(exactly = 1) { factory.open(any()) }
        }

    @Test
    fun `OpenAdjacent next with no saved progress opens immediately without prompting`() =
        runTest(dispatcher) {
            coEvery { factory.open(any()) } returnsMany
                listOf(fakeSource(pages = 5), fakeSource(pages = 8))
            coEvery { libraryRepository.getComicByUri(any()) } returns
                fakeComicRecord(hash = "current")
            every { libraryRepository.getComicsForSeries(99L) } returns
                flowOf(listOf(cwp(2, "current"), cwp(3, "next"))) // progress = null

            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            dispatcher.scheduler.advanceUntilIdle()

            val nextUri = mockk<Uri>(relaxed = true)
            vm.injectNextInput(ComicInput.Archive(nextUri))

            vm.uiState.test {
                skipItems(1) // the Loaded state from Open, above
                vm.onEvent(ReaderEvent.OpenAdjacent(AdjacentDirection.Next))
                val loading = assertInstanceOf(ReaderUiState.Loading::class.java, awaitItem())
                assertTrue(loading.isReopening)
                val opened = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(8, opened.pageCount)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `thumbnailFile returns null when no source is open`() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertNull(vm.thumbnailFile(0))
        }

    @Test
    fun `thumbnailFile writes artifact via source pageThumbnail without touching reading cache`() =
        runTest(dispatcher) {
            val source = fakeSource(pages = 4)
            coEvery { factory.open(input) } returns source
            // Stub pageThumbnail to write sentinel bytes and succeed.
            coEvery { source.pageThumbnail(0, any(), any()) } answers {
                val dest = secondArg<File>()
                dest.parentFile?.mkdirs()
                dest.writeBytes(ByteArray(64) { it.toByte() })
                true
            }
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val result = vm.thumbnailFile(0)
            assertNotNull(result)
            assertTrue(result!!.exists())
            assertTrue(result.length() > 0)

            // Reading cache must NOT be polluted — thumbnail traffic bypasses it entirely.
            val comicId = comicIdFor(input.uri)
            assertFalse(cache.fileFor(comicId, 0).exists())
        }

    @Test
    fun `thumbnailFile returns null when source pageThumbnail fails`() =
        runTest(dispatcher) {
            val source = fakeSource(pages = 4)
            coEvery { factory.open(input) } returns source
            // Relaxed mock already returns false for Boolean suspend funs — explicit for clarity.
            coEvery { source.pageThumbnail(2, any(), any()) } returns false
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            assertNull(vm.thumbnailFile(2))
        }

    // -------------------------------------------------------------------------
    // completed is a sticky latch, not a derived-per-page value (data-integrity fix)
    // -------------------------------------------------------------------------

    @Test
    fun `reopening a completed comic and paging backward still persists completed`() =
        runTest(dispatcher) {
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 9,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    completed = true,
                )
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertTrue(loaded.completed)

            // Swipe back one page — this used to silently wipe completion.
            vm.onEvent(ReaderEvent.PageChanged(8))

            val after = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertTrue(after.completed)
            coVerify { settingsStore.save(any(), match { it.page == 8 && it.completed }) }
        }

    @Test
    fun `reaching the last page latches completed and it survives a backward page turn`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            // Reach the last page (index 4 of 5).
            vm.onEvent(ReaderEvent.PageChanged(4))
            val atEnd = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertTrue(atEnd.completed)
            coVerify { settingsStore.save(any(), match { it.page == 4 && it.completed }) }

            // Page back — completed must stay latched true.
            vm.onEvent(ReaderEvent.PageChanged(2))
            val afterBack = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertTrue(afterBack.completed)
            coVerify { settingsStore.save(any(), match { it.page == 2 && it.completed }) }
        }

    @Test
    fun `a comic that never reaches the end persists completed false`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.PageChanged(5))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertFalse(loaded.completed)
            coVerify { settingsStore.save(any(), match { it.page == 5 && !it.completed }) }
        }

    @Test
    fun `open with saved completed false on a partially-read comic is preserved`() =
        runTest(dispatcher) {
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 3,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    completed = false,
                )
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            // No accidental latch on open — the page (3) is nowhere near the end (10).
            assertFalse(loaded.completed)
        }

    @Test
    fun `open computes spread layout with wide pages standing alone`() =
        runTest(dispatcher) {
            val source = fakeSource(pages = 5)
            // Page 2 is a landscape (already-double) spread; the rest are portrait.
            coEvery { source.pageDimensions(any()) } answers {
                if (firstArg<Int>() == 2) IntSize(2400, 1200) else IntSize(800, 1200)
            }
            coEvery { factory.open(input) } returns source
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))

            assertEquals(
                listOf(
                    SpreadSlot.Single(0),
                    SpreadSlot.Single(1),
                    SpreadSlot.Single(2),
                    SpreadSlot.Pair(3, 4),
                ),
                vm.spreadLayout.value,
            )
        }

    // -------------------------------------------------------------------------
    // Page filters (5b): SetFilter/ResetFilter + debounced persistence
    // -------------------------------------------------------------------------

    @Test
    fun `open loads the saved filter spec`() =
        runTest(dispatcher) {
            val saved = PageFilterSpec(grayscale = true)
            coEvery { filterSettingsStore.load(any()) } returns saved
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(saved, loaded.filterSpec)
        }

    @Test
    fun `open defaults to the identity filter spec when nothing is saved`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()

            vm.onEvent(ReaderEvent.Open(input))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(PageFilterSpec.None, loaded.filterSpec)
        }

    @Test
    fun `SetFilter updates state immediately`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.uiState.test {
                val initial = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(PageFilterSpec.None, initial.filterSpec)

                val spec = PageFilterSpec(sepia = true)
                vm.onEvent(ReaderEvent.SetFilter(spec))
                val after = assertInstanceOf(ReaderUiState.Loaded::class.java, awaitItem())
                assertEquals(spec, after.filterSpec)
            }
        }

    @Test
    fun `SetFilter is ignored when not Loaded`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.uiState.test {
                assertEquals(ReaderUiState.Loading(), awaitItem())
                vm.onEvent(ReaderEvent.SetFilter(PageFilterSpec(sepia = true)))
                expectNoEvents()
            }
        }

    @Test
    fun `ResetFilter returns state to the identity spec`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            vm.onEvent(ReaderEvent.SetFilter(PageFilterSpec(grayscale = true)))

            vm.onEvent(ReaderEvent.ResetFilter)

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertEquals(PageFilterSpec.None, loaded.filterSpec)
        }

    @Test
    fun `filter persistence is debounced, not written per frame`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            // Computed once, outside coVerify: calling comicIdFor(input.uri) — which touches the
            // mocked Uri — from inside a coVerify block confuses MockK's call recording.
            val comicId = comicIdFor(input.uri)

            vm.onEvent(ReaderEvent.SetFilter(PageFilterSpec(brightness = 0.1f)))
            vm.onEvent(ReaderEvent.SetFilter(PageFilterSpec(brightness = 0.2f)))
            vm.onEvent(ReaderEvent.SetFilter(PageFilterSpec(brightness = 0.3f)))

            // Sliders emit continuously; none of these should have hit the store yet.
            coVerify(exactly = 0) { filterSettingsStore.save(any(), any()) }

            dispatcher.scheduler.advanceTimeBy(500)
            dispatcher.scheduler.runCurrent()

            // Only the value still standing after 400ms of silence is written, exactly once.
            coVerify(exactly = 1) {
                filterSettingsStore.save(comicId, match { it.brightness == 0.3f })
            }
        }

    @Test
    fun `resetting the filter debounces and persists the identity spec`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            val comicId = comicIdFor(input.uri)

            vm.onEvent(ReaderEvent.ResetFilter)
            dispatcher.scheduler.advanceTimeBy(500)
            dispatcher.scheduler.runCurrent()

            coVerify { filterSettingsStore.save(comicId, PageFilterSpec.None) }
        }

    @Test
    fun `a filter edit still debouncing for the old comic is dropped on switching comics`() =
        runTest(dispatcher) {
            // Regression test for the same "late write lands on the wrong comic" shape the
            // direction-resolution race guards against elsewhere in this VM (see the
            // loadMetadataSummary tests above) — here for the debounced filter save instead of a
            // late metadata callback.
            coEvery { factory.open(any()) } returnsMany
                listOf(fakeSource(pages = 5), fakeSource(pages = 8))
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            val firstComicId = comicIdFor(input.uri)
            vm.onEvent(ReaderEvent.SetFilter(PageFilterSpec(sharpen = true)))

            // Switch comics before the first edit's debounce window elapses.
            val secondUri = mockk<Uri>(relaxed = true)
            vm.onEvent(ReaderEvent.Open(ComicInput.Archive(secondUri)))
            dispatcher.scheduler.advanceTimeBy(500)
            dispatcher.scheduler.runCurrent()

            coVerify(exactly = 0) { filterSettingsStore.save(firstComicId, any()) }
        }

    @Test
    fun `saving as default writes the global key and leaves the per-comic entry alone`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            val comicId = comicIdFor(input.uri)
            val spec = PageFilterSpec(grayscale = true, brightness = 0.2f)
            vm.onEvent(ReaderEvent.SetFilter(spec))

            vm.onEvent(ReaderEvent.SaveFilterAsDefault)
            dispatcher.scheduler.runCurrent()

            // Global write lands immediately — it deliberately bypasses pendingFilterSave's
            // debounce, so it must be observable without advancing the clock at all.
            coVerify { filterSettingsStore.save(null, spec) }
            coVerify(exactly = 0) { filterSettingsStore.save(comicId, any()) }
        }

    // -------------------------------------------------------------------------
    // #44: a page-neutral rotation must not write progress
    // -------------------------------------------------------------------------

    @Test
    fun `a PageChanged for the page already current does not call save`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            // Freshly opened: currentPage is already 0.

            vm.onEvent(ReaderEvent.PageChanged(0))

            coVerify(exactly = 0) { settingsStore.save(any(), any()) }
        }

    @Test
    fun `a PageChanged for a genuinely different page does call save`() =
        runTest(dispatcher) {
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.PageChanged(3))

            coVerify { settingsStore.save(any(), match { it.page == 3 }) }
        }

    @Test
    fun `a same-page PageChanged on the last page still latches completed and persists`() =
        runTest(dispatcher) {
            // Opened directly onto its last page (page 9 of 10) with completed not yet latched —
            // the guard's edge case: currentPage == index, but the latch would still flip.
            coEvery { settingsStore.load(any()) } returns
                ComicSettings(
                    page = 9,
                    readingMode = ReadingMode.Single,
                    direction = ReadingDirection.Ltr,
                    fitMode = FitMode.Screen,
                    completed = false,
                )
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))

            vm.onEvent(ReaderEvent.PageChanged(9))

            val loaded = assertInstanceOf(ReaderUiState.Loaded::class.java, vm.uiState.value)
            assertTrue(loaded.completed)
            coVerify { settingsStore.save(any(), match { it.page == 9 && it.completed }) }
        }

    @Test
    fun `an auto SetReadingMode followed by a same-page PageChanged results in no save call`() =
        runTest(dispatcher) {
            // The end-to-end rotation scenario: a window-width-driven mode switch is itself a no-op
            // for settings (see the "auto SetReadingMode neither pins nor persists" test above), and
            // the fresh pager it mounts reports the same page the reader was already on — that report
            // must not persist either, or the rotation would still bump last_read_at.
            coEvery { factory.open(input) } returns fakeSource(pages = 10)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            // A genuine page turn to establish currentPage = 4; this legitimately persists once.
            vm.onEvent(ReaderEvent.PageChanged(4))
            coVerify(exactly = 1) { settingsStore.save(any(), any()) }

            vm.onEvent(ReaderEvent.SetReadingMode(ReadingMode.Spread, auto = true))
            // The fresh spread pager's settledPage collector reports the same page 4 on mount.
            vm.onEvent(ReaderEvent.PageChanged(4))

            // No additional save beyond the one genuine page turn above.
            coVerify(exactly = 1) { settingsStore.save(any(), any()) }
        }

    @Test
    fun `saving as default does not cancel the pending per-comic save`() =
        runTest(dispatcher) {
            // The two paths are independent: pressing "set as default" must not swallow the edit
            // that is still debouncing for this comic, or the press would silently discard the very
            // change the user just made here.
            coEvery { factory.open(input) } returns fakeSource(pages = 5)
            val vm = viewModel()
            vm.onEvent(ReaderEvent.Open(input))
            val comicId = comicIdFor(input.uri)
            val spec = PageFilterSpec(sepia = true)
            vm.onEvent(ReaderEvent.SetFilter(spec))

            vm.onEvent(ReaderEvent.SaveFilterAsDefault)
            dispatcher.scheduler.advanceTimeBy(500)
            dispatcher.scheduler.runCurrent()

            coVerify { filterSettingsStore.save(null, spec) }
            coVerify { filterSettingsStore.save(comicId, spec) }
        }
}
