package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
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
    )
}

// -------------------------------------------------------------------------------------
// Spread mode helpers
// -------------------------------------------------------------------------------------

internal fun spreadPageCount(pageCount: Int): Int = 1 + pageCount / 2

internal fun spreadIndices(
    spreadPage: Int,
    pageCount: Int,
    direction: ReadingDirection,
): Pair<Int, Int> {
    val ltrLeft = if (spreadPage == 0) 0 else 2 * spreadPage - 1
    val ltrRight =
        if (spreadPage == 0) {
            -1
        } else {
            (2 * spreadPage).let { if (it < pageCount) it else -1 }
        }
    return when (direction) {
        ReadingDirection.Ltr -> Pair(ltrLeft, ltrRight)
        ReadingDirection.Rtl -> Pair(ltrRight, ltrLeft)
    }
}

internal fun spreadToContentPage(
    spreadIndex: Int,
    pageCount: Int,
): Int = if (spreadIndex == 0) 0 else (2 * spreadIndex - 1).coerceAtMost(pageCount - 1)

@Composable
internal fun SpreadPager(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadSpread: suspend (Int, Int) -> PageResult,
    hazeState: HazeState,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val spreadCount = spreadPageCount(state.pageCount)
    val pagerState = rememberPagerState(pageCount = { spreadCount })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { spreadIdx ->
                onEvent(ReaderEvent.PageChanged(spreadToContentPage(spreadIdx, state.pageCount)))
            }
    }

    HorizontalPager(
        state = pagerState,
        reverseLayout = rtl,
        modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
    ) { spreadPage ->
        val (left, right) = spreadIndices(spreadPage, state.pageCount, state.direction)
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
    )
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
