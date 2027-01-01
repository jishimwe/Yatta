package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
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
import com.jpishimwe.yatta.ui.pluralString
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
@OptIn(ExperimentalTestApi::class)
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
        thumbnailFile: suspend (Int) -> File? = { null },
        onBack: () -> Unit = {},
        // Overridden by the page-grid RTL traversal test only — every other test relies on the
        // default Ltr ambient.
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) {
        compose.setYattaContent {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                ReaderScreenContent(
                    state = state,
                    onEvent = onEvent,
                    loadPage = loadPage,
                    // Uncropped: these tests assert on decode and interaction, not crop geometry.
                    loadCropBounds = { CropBounds.Full },
                    loadSpread = loadSpread,
                    thumbnailFile = thumbnailFile,
                    onBack = onBack,
                    spreadLayout = spreadLayout,
                )
            }
        }
    }

    /**
     * The page-grid tests below reuse `reader_page_content_description` for both the pager's own
     * current-page image *and* the grid cell showing that same page — same string resource, so a
     * plain [onNodeWithContentDescription] match is ambiguous whenever the grid is open over the
     * pager. Only the grid cell has a semantics click action (the pager's page image is tapped via a
     * raw pointer-input gesture, not `clickable`), so that disambiguates it.
     */
    private fun pageGridCell(page: Int): SemanticsNodeInteraction =
        compose.onNode(
            hasContentDescription(string(R.string.reader_page_content_description, page)) and
                hasClickAction(),
        )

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
     * #22: opening the grid must land real keyboard focus on the current page's cell — not on the
     * wrapping `Column` (the bug: a `Column`-level `focusRequester().focusable()` swallowed focus
     * before any cell got it) — and an arrow key must then move that focus to a neighbouring cell.
     * `thumbnailFile` returns a real file here (unlike most tests in this class) so each cell renders
     * its `AsyncImage` and exposes the per-page content description used to target it.
     */
    @Test
    fun arrowKeyMovesFocusToTheNextCellInThePageGrid() {
        val pageFile = DecodeCorpus.writePng(DecodeCorpus.solid(200, 300), File(temp.root, "p.png"))
        setContent(
            state = ReaderUiState.Loaded(pageCount = 10, currentPage = 0, chromeVisible = true),
            loadPage = { index -> realImageResult(index, pageFile, 200, 300) },
            thumbnailFile = { pageFile },
        )
        compose.waitForIdle()

        compose.onNodeWithTag("reader_page").performTouchInput { swipeUp() }
        compose.waitForIdle()

        pageGridCell(1)
            .assert(isFocused())
            .performKeyInput { pressKey(Key.DirectionRight) }
        compose.waitForIdle()

        pageGridCell(2).assert(isFocused())
    }

    /**
     * Same #22 traversal, mirrored: under RTL the grid lays page 1 (index 0) at the right edge and
     * page 2 immediately to its *left*, so `DirectionLeft` — not `DirectionRight` — is what native
     * 2D focus search resolves to page 2. This isn't reader-direction-aware production code (grid
     * traversal only ever follows the ambient `LocalLayoutDirection`); the point of the test is that
     * the fix doesn't hardcode an index order that breaks under mirroring.
     */
    @Test
    fun arrowKeyMovesFocusBetweenCellsInThePageGridUnderRtl() {
        val pageFile = DecodeCorpus.writePng(DecodeCorpus.solid(200, 300), File(temp.root, "p.png"))
        setContent(
            state = ReaderUiState.Loaded(pageCount = 10, currentPage = 0, chromeVisible = true),
            loadPage = { index -> realImageResult(index, pageFile, 200, 300) },
            thumbnailFile = { pageFile },
            layoutDirection = LayoutDirection.Rtl,
        )
        compose.waitForIdle()

        compose.onNodeWithTag("reader_page").performTouchInput { swipeUp() }
        compose.waitForIdle()

        pageGridCell(1)
            .assert(isFocused())
            .performKeyInput { pressKey(Key.DirectionLeft) }
        compose.waitForIdle()

        pageGridCell(2).assert(isFocused())
    }

    /**
     * #43's exact regression: Escape must still collapse the grid *after* an arrow key has already
     * been pressed. A test that pressed Escape first with no arrow in between would have passed
     * before this fix (the 2026-08-01 device sign-off did exactly that) and proves nothing — the bug
     * only appears once directional focus search has had a chance to walk focus out of the grid.
     */
    @Test
    fun pressingEscapeAfterAnArrowKeyStillCollapsesTheGridAndKeepsTheReaderOpen() {
        val pageFile = DecodeCorpus.writePng(DecodeCorpus.solid(200, 300), File(temp.root, "p.png"))
        var backInvoked = false
        setContent(
            state = ReaderUiState.Loaded(pageCount = 10, currentPage = 0, chromeVisible = true),
            loadPage = { index -> realImageResult(index, pageFile, 200, 300) },
            thumbnailFile = { pageFile },
            onBack = { backInvoked = true },
        )
        compose.waitForIdle()

        compose.onNodeWithTag("reader_page").performTouchInput { swipeUp() }
        compose.waitForIdle()

        pageGridCell(1).performKeyInput { pressKey(Key.DirectionRight) }
        compose.waitForIdle()

        pageGridCell(2).performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        compose
            .onNodeWithContentDescription(string(R.string.reader_page_grid_close))
            .assertDoesNotExist()
        compose.onNodeWithTag("reader_page").assertIsDisplayed()
        assertTrue("Escape collapsing the grid must not also exit the reader", !backInvoked)
    }

    /**
     * #43 follow-up (found in review of the fix above): confirms Escape still collapses the grid
     * from a focus state none of the other tests in this class reach — real keyboard focus sitting
     * directly on `pageGridKeyboard`'s *own* wrapping node, not on a cell. Tabbing once past the
     * grid's last cell lands there (empirically verified: the resulting focused semantics node has
     * no `ContentDescription`/`OnClick`, unlike every cell), which is also exactly where the #43
     * safety net's `focusRequester.requestFocus()` reclaim puts focus after a cell loses it.
     *
     * This state is the one a first pass at this fix (found in review) got wrong: it placed
     * `onFocusChanged` *after* `focusRequester`/`focusable`, so it listened to the state of the
     * first `focusTarget` *following* it in the chain — a cell, reached only by walking down into
     * descendants — and never saw the wrapper's *own* target transition at all (neither gaining nor
     * losing focus), because that transition is only visible to an *ancestor* `onFocusChanged`.
     * Fixed, `onFocusChanged` sits *before* `focusRequester`/`focusable`, so it reads `hasFocus`
     * straight off this node's own target — which Compose already reports `true` for both direct
     * focus (`Active`) and a focused descendant (`ActiveParent`), so cell-level tracking in
     * [arrowKeyMovesFocusToTheNextCellInThePageGrid] is unaffected by the reorder.
     *
     * What this test can't do: reproduce the actual permanently-broken-Escape failure the first pass
     * left behind. That needs focus to leave `pageGridKeyboard`'s subtree *twice* without ever
     * landing back on a cell in between (the only transition the broken order can't recover from).
     * Empirically (probed live against the reverted, pre-fix modifier order across three grid sizes
     * and both 2D arrow search and Tab), this screen's focus topology never actually permits that:
     * `DirectionUp`/`Down` search plateaus at the grid's own edges instead of leaving it, and `Tab`
     * cycles in a closed loop through exactly {this wrapper, all cells} — it never reaches a true
     * sibling like the page-tracker's grid-toggle button. So even under the broken order, this
     * exact node — the one place the bug lived — is unreachable a second time without an
     * intervening cell focus that re-synchronizes `hasFocusWithin` via the (always-correct) cell
     * aggregation path. That's a property of *this* layout today, not a guarantee, which is why the
     * reorder is still worth keeping defensively; see `ReaderKeyboard.kt`'s KDoc.
     */
    @Test
    fun escapeReachesTheGridWrapperDirectlyAndEscapeStillCollapsesIt() {
        val pageFile = DecodeCorpus.writePng(DecodeCorpus.solid(200, 300), File(temp.root, "p.png"))
        var backInvoked = false
        val pageCount = 20
        setContent(
            state =
                ReaderUiState.Loaded(
                    pageCount = pageCount,
                    currentPage = 0,
                    chromeVisible = true,
                ),
            loadPage = { index -> realImageResult(index, pageFile, 200, 300) },
            thumbnailFile = { pageFile },
            onBack = { backInvoked = true },
        )
        compose.waitForIdle()

        compose.onNodeWithTag("reader_page").performTouchInput { swipeUp() }
        compose.waitForIdle()

        // Tab from the initially-focused first cell through every remaining cell, then once more:
        // that last press walks focus off the last cell and onto pageGridKeyboard's own node.
        pageGridCell(1).performKeyInput { repeat(pageCount) { pressKey(Key.Tab) } }
        compose.waitForIdle()

        // Confirm focus really did leave every cell (not just the one this test started on) before
        // treating the Escape press below as meaningful.
        compose
            .onAllNodes(isFocused() and hasClickAction())
            .assertCountEquals(0)

        compose.onNodeWithTag("reader_page").performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        compose
            .onNodeWithContentDescription(string(R.string.reader_page_grid_close))
            .assertDoesNotExist()
        compose.onNodeWithTag("reader_page").assertIsDisplayed()
        assertTrue("Escape collapsing the grid must not also exit the reader", !backInvoked)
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
        compose
            .onNodeWithText(
                pluralString(R.plurals.reader_pages_left, 19, 19),
            ).assertIsDisplayed()
    }

    @Test
    fun errorStateShowsMessageAndBackCtaInvokesOnBack() {
        var backCount = 0
        setContent(
            state = ReaderUiState.Error(R.string.reader_error_open_failed),
            onBack = { backCount++ },
        )
        compose.waitForIdle()

        compose.onNodeWithText(string(R.string.reader_error_open_failed)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.reader_back)).performClick()
        compose.waitForIdle()

        assertTrue("expected Back CTA to invoke onBack, got $backCount", backCount == 1)
    }
}
