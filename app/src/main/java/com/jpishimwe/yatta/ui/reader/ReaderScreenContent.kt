package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.PageResult
import kotlinx.coroutines.launch

/**
 * Stateless reader surface. Renders the immersive full-bleed pager for [ReaderUiState.Loaded], a
 * spinner for [ReaderUiState.Loading], and a message for [ReaderUiState.Error]. All interaction is
 * reported up through [onEvent] / [onBack]; pages are fetched via [loadPage] / [loadSpread].
 */
@Composable
fun ReaderScreenContent(
    state: ReaderUiState,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadSpread: suspend (Int, Int) -> PageResult,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            ReaderUiState.Loading -> CircularProgressIndicator()
            is ReaderUiState.Error ->
                Text(
                    text = stringResource(state.messageRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                )
            is ReaderUiState.Loaded ->
                LoadedReader(
                    state = state,
                    onEvent = onEvent,
                    loadPage = loadPage,
                    loadSpread = loadSpread,
                    onBack = onBack,
                )
        }
    }
}

@Composable
private fun LoadedReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadSpread: suspend (Int, Int) -> PageResult,
    onBack: () -> Unit,
) {
    when (state.readingMode) {
        ReadingMode.Single ->
            SinglePager(state, onEvent, loadPage)

        ReadingMode.Spread ->
            SpreadPager(state, onEvent, loadSpread)

        ReadingMode.WebtoonVertical ->
            WebtoonReader(state, onEvent, loadPage)

        ReadingMode.ContinuousHorizontal ->
            ContinuousHorizontalReader(state, onEvent, loadPage)
    }

    ReaderChrome(
        visible = state.chromeVisible,
        pageCount = state.pageCount,
        currentPage = state.currentPage,
        readingMode = state.readingMode,
        direction = state.direction,
        onBack = onBack,
        onEvent = onEvent,
    )
}

// -------------------------------------------------------------------------------------
// Single-page paged mode
// -------------------------------------------------------------------------------------

@Composable
private fun SinglePager(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val pagerState =
        rememberPagerState(initialPage = state.currentPage, pageCount = { state.pageCount })

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { onEvent(ReaderEvent.PageChanged(it)) }
    }

    HorizontalPager(
        state = pagerState,
        reverseLayout = rtl,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        ReaderPage(
            index = page,
            loadPage = loadPage,
            onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
        )
    }
}

// -------------------------------------------------------------------------------------
// Spread mode
// -------------------------------------------------------------------------------------

/**
 * For a comic of [pageCount] pages with cover-alone, the spread pager has this many items.
 * Spread 0 = cover alone; spread k ≥ 1 = content pages (2k-1) and 2k.
 */
private fun spreadPageCount(pageCount: Int): Int = 1 + pageCount / 2

/**
 * Returns (leftContentIndex, rightContentIndex) for a spread pager page. -1 means blank (no page).
 * [direction] swaps left/right for RTL (manga convention: higher page on the physical left).
 */
private fun spreadIndices(
    spreadPage: Int,
    pageCount: Int,
    direction: ReadingDirection,
): Pair<Int, Int> {
    val ltrLeft = if (spreadPage == 0) 0 else 2 * spreadPage - 1
    val ltrRight =
        if (spreadPage ==
            0
        ) {
            -1
        } else {
            (2 * spreadPage).let { if (it < pageCount) it else -1 }
        }
    return when (direction) {
        ReadingDirection.Ltr -> Pair(ltrLeft, ltrRight)
        ReadingDirection.Rtl -> Pair(ltrRight, ltrLeft)
    }
}

/** Maps a settled spread pager index back to the corresponding content page index. */
private fun spreadToContentPage(
    spreadIndex: Int,
    pageCount: Int,
): Int = if (spreadIndex == 0) 0 else (2 * spreadIndex - 1).coerceAtMost(pageCount - 1)

@Composable
private fun SpreadPager(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadSpread: suspend (Int, Int) -> PageResult,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val spreadCount = spreadPageCount(state.pageCount)
    val pagerState = rememberPagerState(pageCount = { spreadCount })

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { spreadIdx ->
                onEvent(
                    ReaderEvent.PageChanged(spreadToContentPage(spreadIdx, state.pageCount)),
                )
            }
    }

    HorizontalPager(
        state = pagerState,
        reverseLayout = rtl,
        modifier = Modifier.fillMaxSize(),
    ) { spreadPage ->
        val (left, right) = spreadIndices(spreadPage, state.pageCount, state.direction)
        SpreadPage(
            leftIndex = left,
            rightIndex = right,
            loadSpread = loadSpread,
            onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
        )
    }
}

// -------------------------------------------------------------------------------------
// Webtoon vertical
// -------------------------------------------------------------------------------------

@Composable
private fun WebtoonReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(state.pageCount, key = { it }) { index ->
            WebtoonPage(
                index = index,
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
private fun ContinuousHorizontalReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
) {
    val rtl = state.direction == ReadingDirection.Rtl
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    LazyRow(
        modifier = Modifier.fillMaxSize(),
        reverseLayout = rtl,
    ) {
        items(state.pageCount, key = { it }) { index ->
            ReaderPage(
                index = index,
                loadPage = loadPage,
                onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                modifier = Modifier.width(screenWidth).fillMaxHeight(),
            )
        }
    }
}

// -------------------------------------------------------------------------------------
// Chrome (top bar + page slider) — shared across all modes
// -------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderChrome(
    visible: Boolean,
    pageCount: Int,
    currentPage: Int,
    readingMode: ReadingMode,
    direction: ReadingDirection,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
) {
    val scope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        TopAppBar(
            title = {
                Text(
                    text =
                        stringResource(
                            R.string.reader_page_indicator,
                            currentPage + 1,
                            pageCount,
                        ),
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.reader_back),
                    )
                }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            modifier = Modifier.statusBarsPadding(),
        )
    }

    if (pageCount > 1 && readingMode != ReadingMode.WebtoonVertical) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
            ) {
                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { value ->
                        scope.launch { onEvent(ReaderEvent.PageChanged(value.toInt())) }
                    },
                    valueRange = 0f..(pageCount - 1).toFloat(),
                    steps = (pageCount - 2).coerceAtLeast(0),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }
}
