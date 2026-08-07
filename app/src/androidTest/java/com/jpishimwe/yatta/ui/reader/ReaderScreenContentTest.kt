package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.ExifOrientation
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.DecodeCorpus
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.FileSubSamplingSourceFactory
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * The reader is the product's core surface and, before this suite, had **no interaction test** —
 * only static goldens (see `ReaderScreenGoldenTest`). This covers what test-layer-plan.md's task 3e
 * names: page render, chrome toggle, the page-grid drag-up gesture, RTL ordering, and the page
 * tracker.
 *
 * `loadPage`/`loadSpread` default to `PageResult.Failed`, matching
 * `ReaderScreenContentLoadedPreview`'s own convention — most tests here are about chrome/gesture
 * wiring, not decode, so only the tests that need a real rendered page override them with a real
 * [DecodeCorpus] fixture through the real [FileSubSamplingSourceFactory].
 *
 * Not covered: some gestures are genuinely awkward to assert under Compose UI test (see the
 * drag-up test's own note) — covered what is assertable, documented what isn't.
 */
@RunWith(AndroidJUnit4::class)
class ReaderScreenContentTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val sourceFactory = FileSubSamplingSourceFactory()

    private fun realImageResult(
        index: Int,
        file: File,
        width: Int,
        height: Int,
    ): PageResult.Image =
        PageResult.Image(
            PageImage(
                index = index,
                source = sourceFactory.create(file),
                intrinsicSize = IntSize(width, height),
                orientation = ExifOrientation.Normal,
            ),
        )

    private fun setContent(
        state: ReaderUiState,
        onEvent: (ReaderEvent) -> Unit = {},
        loadPage: suspend (
            Int,
        ) -> PageResult = { index -> PageResult.Failed(index, PageError.MissingEntry) },
        loadSpread: suspend (Int, Int) -> PageResult = { l, _ ->
            PageResult.Failed(l.coerceAtLeast(0), PageError.MissingEntry)
        },
        spreadLayout: List<SpreadSlot>? = null,
    ) {
        compose.setYattaContent {
            ReaderScreenContent(
                state = state,
                onEvent = onEvent,
                loadPage = loadPage,
                // Uncropped: these tests assert on decode and interaction, not crop geometry.
                loadCropBounds = { CropBounds.Full },
                loadSpread = loadSpread,
                thumbnailFile = { null },
                onBack = {},
                spreadLayout = spreadLayout,
            )
        }
    }

    @Test
    fun pageRendersARealDecodableImageWithTheRightContentDescription() {
        val file = DecodeCorpus.writePng(DecodeCorpus.banded(400, 600), File(temp.root, "p0.png"))
        setContent(
            state = ReaderUiState.Loaded(pageCount = 3, currentPage = 0),
            loadPage = { index -> realImageResult(index, file, 400, 600) },
        )
        compose.waitForIdle()

        compose
            .onNodeWithContentDescription(string(R.string.reader_page_content_description, 1))
            .assertIsDisplayed()
    }

    @Test
    fun tappingThePageTogglesChrome() {
        val events = mutableListOf<ReaderEvent>()
        val file = DecodeCorpus.writePng(DecodeCorpus.solid(200, 300), File(temp.root, "p.png"))
        setContent(
            state = ReaderUiState.Loaded(pageCount = 3, currentPage = 0, chromeVisible = true),
            onEvent = { events += it },
            loadPage = { index -> realImageResult(index, file, 200, 300) },
        )
        compose.waitForIdle()

        compose.onNodeWithTag("reader_page").performTouchInput { click() }
        // telephoto's zoomable also recognises double-tap-to-zoom, so a single tap's onClick is
        // held back until the double-tap timeout elapses before committing — a plain delay() inside
        // that gesture-detection coroutine doesn't register as "busy" to waitForIdle()'s recomposition
        // /layout/animation-clock tracking, so asserting immediately after would race the real gesture.
        compose.waitUntil(timeoutMillis = 2_000) { events.contains(ReaderEvent.ToggleChrome) }

        assertTrue("expected ToggleChrome among $events", events.contains(ReaderEvent.ToggleChrome))
    }

    /**
     * The page-grid open gesture is a custom `PointerEventPass.Initial` detector
     * (`detectCrossAxisGesture` in `ReaderPage.kt`), not a semantics action — it has to be driven as
     * a real touch gesture, not `performClick()`. `swipeUp()`'s default path covers most of the
     * node's height, well past `GRID_COMMIT_FRACTION` (15% of screen height), so this exercises the
     * real production gesture path end to end rather than asserting on `PageSelector`'s `expanded`
     * state directly (which `ReaderScreenContent` doesn't expose — it's owned internally by
     * `LoadedReader`).
     */
    @Test
    fun draggingUpOnThePageOpensThePageGrid() {
        val file = DecodeCorpus.writePng(DecodeCorpus.solid(200, 300), File(temp.root, "p.png"))
        setContent(
            state = ReaderUiState.Loaded(pageCount = 10, currentPage = 0, chromeVisible = true),
            loadPage = { index -> realImageResult(index, file, 200, 300) },
        )
        compose.waitForIdle()

        compose.onNodeWithTag("reader_page").performTouchInput { swipeUp() }
        compose.waitForIdle()

        compose
            .onNodeWithContentDescription(string(R.string.reader_page_grid_close))
            .assertIsDisplayed()
    }

    /**
     * RTL ordering, asserted at the composable-wiring level rather than via gesture: `SpreadSlot
     * .displayIndices` (which does the actual left/right swap) already has JVM unit coverage in
     * `SpreadLayoutTest`. What's untested is that `ReaderScreenContent` threads `state.direction`
     * through to it correctly — proven here by recording exactly which `(left, right)` indices
     * `loadSpread` is invoked with for a real two-page spread slot.
     */
    @Test
    fun spreadModeRequestsPagesLeftToRightUnderLtr() {
        val recorded = mutableListOf<Pair<Int, Int>>()
        setContent(
            state =
                ReaderUiState.Loaded(
                    pageCount = 2,
                    currentPage = 0,
                    readingMode = ReadingMode.Spread,
                    direction = ReadingDirection.Ltr,
                ),
            spreadLayout = listOf(SpreadSlot.Pair(0, 1)),
            loadSpread = { l, r ->
                recorded += (l to r)
                PageResult.Failed(l.coerceAtLeast(0), PageError.MissingEntry)
            },
        )
        compose.waitForIdle()

        assertTrue("LTR must request (0, 1), got $recorded", recorded.contains(0 to 1))
    }

    @Test
    fun spreadModeSwapsLeftAndRightUnderRtl() {
        val recorded = mutableListOf<Pair<Int, Int>>()
        setContent(
            state =
                ReaderUiState.Loaded(
                    pageCount = 2,
                    currentPage = 0,
                    readingMode = ReadingMode.Spread,
                    direction = ReadingDirection.Rtl,
                ),
            spreadLayout = listOf(SpreadSlot.Pair(0, 1)),
            loadSpread = { l, r ->
                recorded += (l to r)
                PageResult.Failed(l.coerceAtLeast(0), PageError.MissingEntry)
            },
        )
        compose.waitForIdle()

        assertTrue("RTL must swap to (1, 0), got $recorded", recorded.contains(1 to 0))
    }

    @Test
    fun pageTrackerShowsCurrentPageAndRemainingCount() {
        // fakeReaderStateLoaded(): pageCount = 24, currentPage = 4 -> tracker shows "5" / "24" / "19 left".
        setContent(state = fakeReaderStateLoaded())
        compose.waitForIdle()

        compose.onNodeWithText("5").assertIsDisplayed()
        compose.onNodeWithText(string(R.string.reader_page_slash_total, 24)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.reader_pages_left, 19)).assertIsDisplayed()
    }
}
