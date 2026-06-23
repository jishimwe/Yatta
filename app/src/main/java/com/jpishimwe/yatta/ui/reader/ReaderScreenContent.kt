package com.jpishimwe.yatta.ui.reader

import android.content.res.Configuration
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.jpishimwe.yatta.model.FitMode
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

/**
 * The loaded reader surface. Each reading mode composable fills the screen and owns its bottom
 * slider (where applicable) so it has direct access to [PagerState]. The top bar overlays on top
 * and owns mode switching, direction, and fit controls.
 */
@Composable
private fun LoadedReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadSpread: suspend (Int, Int) -> PageResult,
    onBack: () -> Unit,
) {
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    LaunchedEffect(isLandscape) {
        when {
            isLandscape && state.readingMode == ReadingMode.Single ->
                onEvent(ReaderEvent.SetReadingMode(ReadingMode.Spread))
            !isLandscape && state.readingMode == ReadingMode.Spread ->
                onEvent(ReaderEvent.SetReadingMode(ReadingMode.Single))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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

        ReaderTopBar(
            state = state,
            onBack = onBack,
            onEvent = onEvent,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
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
    val scope = rememberCoroutineScope()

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
            fitMode = state.fitMode,
            loadPage = loadPage,
            onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
        )
    }

    PageSlider(
        visible = state.chromeVisible && state.pageCount > 1,
        currentPage = pagerState.currentPage,
        pageCount = state.pageCount,
        onSeekTo = { scope.launch { pagerState.scrollToPage(it) } },
    )
}

// -------------------------------------------------------------------------------------
// Spread mode
// -------------------------------------------------------------------------------------

private fun spreadPageCount(pageCount: Int): Int = 1 + pageCount / 2

private fun spreadIndices(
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
    val scope = rememberCoroutineScope()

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
            fitMode = state.fitMode,
            loadSpread = loadSpread,
            onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
        )
    }

    PageSlider(
        visible = state.chromeVisible && state.pageCount > 1,
        currentPage = pagerState.currentPage,
        pageCount = spreadCount,
        onSeekTo = { scope.launch { pagerState.scrollToPage(it) } },
    )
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
                fitMode = state.fitMode,
                loadPage = loadPage,
                onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
                modifier = Modifier.width(screenWidth).fillMaxHeight(),
            )
        }
    }
}

// -------------------------------------------------------------------------------------
// Shared: bottom page slider
// -------------------------------------------------------------------------------------

@Composable
private fun PageSlider(
    visible: Boolean,
    currentPage: Int,
    pageCount: Int,
    onSeekTo: (Int) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Slider(
                value = currentPage.toFloat(),
                onValueChange = { onSeekTo(it.toInt()) },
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

// -------------------------------------------------------------------------------------
// Top bar — back, page indicator, direction toggle, mode + fit menus
// -------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    state: ReaderUiState.Loaded,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = state.chromeVisible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier.fillMaxWidth(),
    ) {
        TopAppBar(
            title = {
                Text(
                    text =
                        stringResource(
                            R.string.reader_page_indicator,
                            state.currentPage + 1,
                            state.pageCount,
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
            actions = {
                if (state.readingMode != ReadingMode.WebtoonVertical) {
                    TextButton(
                        onClick = {
                            onEvent(
                                ReaderEvent.SetDirection(
                                    if (state.direction == ReadingDirection.Ltr) {
                                        ReadingDirection.Rtl
                                    } else {
                                        ReadingDirection.Ltr
                                    },
                                ),
                            )
                        },
                    ) {
                        Text(
                            text =
                                if (state.direction == ReadingDirection.Ltr) {
                                    stringResource(R.string.reader_direction_ltr)
                                } else {
                                    stringResource(R.string.reader_direction_rtl)
                                },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.reader_menu_more),
                            tint = Color.White,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        // Reading mode section
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.reader_menu_mode),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                            onClick = {},
                            enabled = false,
                        )
                        ReadingMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(modeName(mode)) },
                                onClick = {
                                    onEvent(ReaderEvent.SetReadingMode(mode))
                                    menuExpanded = false
                                },
                                leadingIcon = {
                                    if (state.readingMode == mode) {
                                        Text("✓", color = MaterialTheme.colorScheme.primary)
                                    }
                                },
                            )
                        }

                        HorizontalDivider()

                        // Fit mode section
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.reader_menu_fit),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                            onClick = {},
                            enabled = false,
                        )
                        FitMode.entries.forEach { fit ->
                            DropdownMenuItem(
                                text = { Text(fitModeName(fit)) },
                                onClick = {
                                    onEvent(ReaderEvent.SetFitMode(fit))
                                    menuExpanded = false
                                },
                                leadingIcon = {
                                    if (state.fitMode == fit) {
                                        Text("✓", color = MaterialTheme.colorScheme.primary)
                                    }
                                },
                            )
                        }
                    }
                }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            modifier = Modifier.statusBarsPadding(),
        )
    }
}

@Composable
private fun modeName(mode: ReadingMode): String =
    stringResource(
        when (mode) {
            ReadingMode.Single -> R.string.reader_mode_single
            ReadingMode.Spread -> R.string.reader_mode_spread
            ReadingMode.WebtoonVertical -> R.string.reader_mode_webtoon
            ReadingMode.ContinuousHorizontal -> R.string.reader_mode_horizontal
        },
    )

@Composable
private fun fitModeName(fit: FitMode): String =
    stringResource(
        when (fit) {
            FitMode.Width -> R.string.reader_fit_width
            FitMode.Height -> R.string.reader_fit_height
            FitMode.Screen -> R.string.reader_fit_screen
            FitMode.Smart -> R.string.reader_fit_smart
        },
    )
