package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.reader.PageResult
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

// -------------------------------------------------------------------------------------
// Single-page paged mode
// -------------------------------------------------------------------------------------

@Composable
internal fun SinglePager(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    hazeState: HazeState,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val pagerState =
        rememberPagerState(initialPage = state.currentPage, pageCount = { state.pageCount })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { onEvent(ReaderEvent.PageChanged(it)) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
            )
        }

        ReaderBottomBar(
            state = state,
            hazeState = hazeState,
            currentPage = pagerState.currentPage,
            onSeekTo = { scope.launch { pagerState.scrollToPage(it) } },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

// -------------------------------------------------------------------------------------
// Spread (side-by-side) mode
// -------------------------------------------------------------------------------------

/**
 * Side-by-side pager driven by a precomputed [spreadLayout] (see [buildSpreadLayout]). A page that is
 * already a two-page spread occupies its own slot instead of being paired with a neighbour. While the
 * header scan is still running [spreadLayout] is `null`, so a provisional all-pairs layout is used and
 * then re-seeked once the real layout lands.
 */
@Composable
internal fun SpreadPager(
    state: ReaderUiState.Loaded,
    spreadLayout: List<SpreadSlot>?,
    onEvent: (ReaderEvent) -> Unit,
    loadSpread: suspend (Int, Int) -> PageResult,
    hazeState: HazeState,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val layout =
        remember(spreadLayout, state.pageCount) {
            spreadLayout ?: provisionalSpreadLayout(state.pageCount)
        }
    val pagerState =
        rememberPagerState(
            initialPage = layout.slotIndexForPage(state.currentPage),
            pageCount = { layout.size },
        )
    val scope = rememberCoroutineScope()

    // When the refined layout lands after first composition (e.g. a deep resume past earlier wide
    // pages), re-seek once to the slot that actually contains the saved page.
    LaunchedEffect(spreadLayout) {
        if (spreadLayout != null) {
            val target = spreadLayout.slotIndexForPage(state.currentPage)
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(pagerState, layout) {
        snapshotFlow { pagerState.settledPage }
            .collect { slotIdx ->
                onEvent(ReaderEvent.PageChanged(layout.getOrNull(slotIdx)?.leadPage ?: 0))
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
            )
        }

        ReaderBottomBar(
            state = state,
            hazeState = hazeState,
            currentPage = pagerState.currentPage,
            onSeekTo = { scope.launch { pagerState.scrollToPage(it) } },
            modifier = Modifier.align(Alignment.BottomCenter),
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
    hazeState: HazeState,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    LazyColumn(
        modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
    ) {
        items(state.pageCount, key = { it }) { index ->
            WebtoonPage(
                index = index,
                fitMode = state.fitMode,
                loadPage = loadPage,
                onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                defaultHeight = screenHeight,
            )
        }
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
    hazeState: HazeState,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    LazyRow(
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
            )
        }
    }
}
