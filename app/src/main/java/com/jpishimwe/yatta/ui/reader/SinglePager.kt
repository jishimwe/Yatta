package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.reader.PageResult
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File

// Every reader below keeps `hazeState: HazeState` required (not LocalHazeState-defaulted): each
// owns the `hazeSource(state = hazeState)` call defining the reader's own backdrop, so it needs the
// concrete instance ReaderScreenContent created, not an ambient fallback. PageSelector, rendered by
// all four, no longer needs it passed through — it resolves the same instance from LocalHazeState.

// -------------------------------------------------------------------------------------
// Single-page paged mode
// -------------------------------------------------------------------------------------

@Composable
internal fun SinglePager(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadCropBounds: suspend (Int) -> CropBounds,
    thumbnailFile: suspend (Int) -> File?,
    hazeState: HazeState,
    gridExpanded: Boolean = false,
    onGridExpandedChange: (Boolean) -> Unit = {},
    seedColor: Color = Color.White,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    // Keyed on the open comic, not merely remembered: `initialPage` is honoured once per state
    // instance, and a comic can change underneath this composable without it ever leaving the
    // composition — boundary over-pull swaps volumes in place, and the reader overlay's ViewModel
    // outlives a close/reopen, so the first frame of a fresh open still carries the last comic's
    // Loaded state. Without the key the pager kept the previous comic's scroll position (merely
    // clamped to the new page count) and its `settledPage` collector below reported that position
    // straight back as a PageChanged for the *new* comic — which the ViewModel then persisted.
    // Opening a volume would land on the page you left the last one at. The key rebuilds the state
    // and disposes that collector on every comic switch. Same reason at all four readers here.
    val pagerState =
        key(state.comicKey) {
            rememberPagerState(initialPage = state.currentPage, pageCount = { state.pageCount })
        }
    val scope = rememberCoroutineScope()
    val gestureState = LocalReaderGestureState.current
    val currentOnEvent by rememberUpdatedState(onEvent)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { currentOnEvent(ReaderEvent.PageChanged(it)) }
    }

    val isAtStart by remember(pagerState) { derivedStateOf { pagerState.settledPage == 0 } }
    val isAtEnd by remember(pagerState) {
        derivedStateOf { pagerState.settledPage == pagerState.pageCount - 1 }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .readerKeyboard(
                    direction = state.direction,
                    gridExpanded = gridExpanded,
                ) { action -> handlePagedKeyAction(action, pagerState, scope, gestureState) },
    ) {
        BoundaryOverpull(
            previousNeighbour = state.previous,
            nextNeighbour = state.next,
            isAtStart = isAtStart,
            isAtEnd = isAtEnd,
            isRtl = rtl,
            onOpen = { onEvent(ReaderEvent.OpenAdjacent(it)) },
        ) {
            val isScrolling = remember(pagerState) { { pagerState.isScrollInProgress } }
            HorizontalPager(
                state = pagerState,
                reverseLayout = rtl,
                modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
            ) { page ->
                ReaderPage(
                    index = page,
                    fitMode = state.fitMode,
                    loadPage = loadPage,
                    onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                    filterSpec = state.filterSpec,
                    loadCropBounds = loadCropBounds,
                    isScrolling = isScrolling,
                )
            }
        }

        PageSelector(
            pageCount = state.pageCount,
            currentPage = pagerState.currentPage,
            onSeekTo = { scope.launch { pagerState.scrollToPage(it) } },
            thumbnailFile = thumbnailFile,
            chromeVisible = state.chromeVisible,
            modifier = Modifier.fillMaxSize(),
            expanded = gridExpanded,
            onExpandedChange = onGridExpandedChange,
            comicKey = state.comicKey,
            readingMode = state.readingMode,
            direction = state.direction,
            seedColor = seedColor,
        )
    }
}

// -------------------------------------------------------------------------------------
// Spread (side-by-side) mode
// -------------------------------------------------------------------------------------

@Composable
internal fun SpreadPager(
    state: ReaderUiState.Loaded,
    spreadLayout: List<SpreadSlot>?,
    onEvent: (ReaderEvent) -> Unit,
    loadSpread: suspend (Int, Int) -> PageResult,
    thumbnailFile: suspend (Int) -> File?,
    hazeState: HazeState,
    gridExpanded: Boolean = false,
    onGridExpandedChange: (Boolean) -> Unit = {},
    seedColor: Color = Color.White,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val layout =
        remember(spreadLayout, state.pageCount) {
            spreadLayout ?: provisionalSpreadLayout(state.pageCount)
        }
    val pagerState =
        key(state.comicKey) {
            rememberPagerState(
                initialPage = layout.slotIndexForPage(state.currentPage),
                pageCount = { layout.size },
            )
        }
    val scope = rememberCoroutineScope()
    val gestureState = LocalReaderGestureState.current
    val currentPage by rememberUpdatedState(state.currentPage)
    val currentOnEvent by rememberUpdatedState(onEvent)

    // A seek names a content page, but the pager only understands slots. Remember the page the
    // seek asked for so the settle it triggers reports that page rather than the slot's lead (#42).
    var seekTarget by remember(layout) { mutableStateOf<Int?>(null) }

    LaunchedEffect(spreadLayout) {
        if (spreadLayout != null) {
            val target = spreadLayout.slotIndexForPage(state.currentPage)
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(pagerState, layout) {
        snapshotFlow { pagerState.settledPage }
            .collect { slotIdx ->
                // Clearing seekTarget on every settle — not only on a match — is deliberate: a stale
                // intent from this seek must never leak into a later, unrelated page turn.
                val intent = seekTarget
                seekTarget = null
                currentOnEvent(
                    ReaderEvent.PageChanged(
                        layout.resolveSettledPage(slotIdx, intent, currentPage),
                    ),
                )
            }
    }

    val isAtStart by remember(pagerState) { derivedStateOf { pagerState.settledPage == 0 } }
    val isAtEnd by remember(pagerState) {
        derivedStateOf { pagerState.settledPage == pagerState.pageCount - 1 }
    }

    // currentPage in content-page space for the selector
    val contentPage by remember(pagerState, layout) {
        derivedStateOf { layout.pageForSlot(pagerState.currentPage, currentPage) }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .readerKeyboard(
                    direction = state.direction,
                    gridExpanded = gridExpanded,
                ) { action -> handlePagedKeyAction(action, pagerState, scope, gestureState) },
    ) {
        BoundaryOverpull(
            previousNeighbour = state.previous,
            nextNeighbour = state.next,
            isAtStart = isAtStart,
            isAtEnd = isAtEnd,
            isRtl = rtl,
            onOpen = { onEvent(ReaderEvent.OpenAdjacent(it)) },
        ) {
            val isScrolling = remember(pagerState) { { pagerState.isScrollInProgress } }
            HorizontalPager(
                state = pagerState,
                reverseLayout = rtl,
                modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
            ) { slotIdx ->
                val slot = layout.getOrNull(slotIdx) ?: SpreadSlot.Single(0)
                val (left, right) = slot.displayIndices(state.direction)
                SpreadPage(
                    leftIndex = left,
                    rightIndex = right,
                    fitMode = state.fitMode,
                    loadSpread = loadSpread,
                    onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                    filterSpec = state.filterSpec,
                    isScrolling = isScrolling,
                )
            }
        }

        PageSelector(
            pageCount = state.pageCount,
            currentPage = contentPage,
            onSeekTo = { contentIdx ->
                val target = layout.slotIndexForPage(contentIdx)
                if (pagerState.currentPage == target) {
                    // Same slot: scrollToPage is a no-op and settledPage never fires, so report the
                    // page directly or the dock's committed hold never clears (#42).
                    seekTarget = null
                    onEvent(ReaderEvent.PageChanged(contentIdx))
                } else {
                    seekTarget = contentIdx
                    scope.launch { pagerState.scrollToPage(target) }
                }
            },
            thumbnailFile = thumbnailFile,
            chromeVisible = state.chromeVisible,
            modifier = Modifier.fillMaxSize(),
            expanded = gridExpanded,
            onExpandedChange = onGridExpandedChange,
            comicKey = state.comicKey,
            readingMode = state.readingMode,
            direction = state.direction,
            seedColor = seedColor,
        )
    }
}

// -------------------------------------------------------------------------------------
// Webtoon vertical
// -------------------------------------------------------------------------------------

@Composable
internal fun WebtoonReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadCropBounds: suspend (Int) -> CropBounds,
    thumbnailFile: suspend (Int) -> File?,
    hazeState: HazeState,
    gridExpanded: Boolean = false,
    onGridExpandedChange: (Boolean) -> Unit = {},
    seedColor: Color = Color.White,
) {
    val density = LocalDensity.current
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
    val screenHeight = with(density) { containerHeightPx.toDp() }
    val lazyListState =
        key(state.comicKey) {
            rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
        }
    val scope = rememberCoroutineScope()
    val gestureState = LocalReaderGestureState.current
    val currentOnEvent by rememberUpdatedState(onEvent)

    // Emit PageChanged for the selector and boundary condition
    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { currentOnEvent(ReaderEvent.PageChanged(it)) }
    }

    val isAtStart by remember(lazyListState) {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset == 0
        }
    }
    val isAtEnd by remember(lazyListState) {
        derivedStateOf {
            val info = lazyListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf false
            lastVisible.index == info.totalItemsCount - 1
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .readerKeyboard(
                    direction = state.direction,
                    gridExpanded = gridExpanded,
                ) { action ->
                    handleWebtoonKeyAction(
                        action,
                        lazyListState,
                        state.pageCount,
                        scope,
                        gestureState,
                    )
                },
    ) {
        BoundaryOverpull(
            previousNeighbour = state.previous,
            nextNeighbour = state.next,
            isAtStart = isAtStart,
            isAtEnd = isAtEnd,
            isVertical = true,
            onOpen = { onEvent(ReaderEvent.OpenAdjacent(it)) },
        ) {
            val isScrolling = remember(lazyListState) { { lazyListState.isScrollInProgress } }
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
            ) {
                items(state.pageCount, key = { it }) { index ->
                    WebtoonPage(
                        index = index,
                        fitMode = state.fitMode,
                        loadPage = loadPage,
                        onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                        defaultHeight = screenHeight,
                        filterSpec = state.filterSpec,
                        loadCropBounds = loadCropBounds,
                        isScrolling = isScrolling,
                    )
                }
            }
        }

        val currentPage by remember(lazyListState) {
            derivedStateOf { lazyListState.firstVisibleItemIndex }
        }

        PageSelector(
            pageCount = state.pageCount,
            currentPage = currentPage,
            onSeekTo = { scope.launch { lazyListState.scrollToItem(it) } },
            thumbnailFile = thumbnailFile,
            chromeVisible = state.chromeVisible,
            modifier = Modifier.fillMaxSize(),
            expanded = gridExpanded,
            onExpandedChange = onGridExpandedChange,
            comicKey = state.comicKey,
            readingMode = state.readingMode,
            direction = state.direction,
            seedColor = seedColor,
        )
    }
}

// -------------------------------------------------------------------------------------
// Continuous horizontal
// -------------------------------------------------------------------------------------

@Composable
internal fun ContinuousHorizontalReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadCropBounds: suspend (Int) -> CropBounds,
    thumbnailFile: suspend (Int) -> File?,
    hazeState: HazeState,
    gridExpanded: Boolean = false,
    onGridExpandedChange: (Boolean) -> Unit = {},
    seedColor: Color = Color.White,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val screenWidth = with(density) { containerWidthPx.toDp() }
    val lazyListState =
        key(state.comicKey) {
            rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
        }
    val currentOnEvent by rememberUpdatedState(onEvent)

    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { currentOnEvent(ReaderEvent.PageChanged(it)) }
    }

    val isAtStart by remember(lazyListState) {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset == 0
        }
    }
    val isAtEnd by remember(lazyListState) {
        derivedStateOf {
            val info = lazyListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf false
            lastVisible.index == info.totalItemsCount - 1
        }
    }

    val scope = rememberCoroutineScope()
    val gestureState = LocalReaderGestureState.current

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .readerKeyboard(
                    direction = state.direction,
                    gridExpanded = gridExpanded,
                ) { action ->
                    handleContinuousHorizontalKeyAction(
                        action,
                        lazyListState,
                        state.pageCount,
                        scope,
                        gestureState,
                    )
                },
    ) {
        BoundaryOverpull(
            previousNeighbour = state.previous,
            nextNeighbour = state.next,
            isAtStart = isAtStart,
            isAtEnd = isAtEnd,
            isRtl = rtl,
            onOpen = { onEvent(ReaderEvent.OpenAdjacent(it)) },
        ) {
            val isScrolling = remember(lazyListState) { { lazyListState.isScrollInProgress } }
            LazyRow(
                state = lazyListState,
                modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
                reverseLayout = rtl,
            ) {
                items(state.pageCount, key = { it }) { index ->
                    ReaderPage(
                        index = index,
                        fitMode = state.fitMode,
                        loadPage = loadPage,
                        onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                        modifier = Modifier.width(screenWidth).fillMaxHeight(),
                        filterSpec = state.filterSpec,
                        loadCropBounds = loadCropBounds,
                        isScrolling = isScrolling,
                    )
                }
            }
        }

        val currentPage by remember(lazyListState) {
            derivedStateOf { lazyListState.firstVisibleItemIndex }
        }

        PageSelector(
            pageCount = state.pageCount,
            currentPage = currentPage,
            onSeekTo = { scope.launch { lazyListState.scrollToItem(it) } },
            thumbnailFile = thumbnailFile,
            chromeVisible = state.chromeVisible,
            modifier = Modifier.fillMaxSize(),
            expanded = gridExpanded,
            onExpandedChange = onGridExpandedChange,
            comicKey = state.comicKey,
            readingMode = state.readingMode,
            direction = state.direction,
            seedColor = seedColor,
        )
    }
}
