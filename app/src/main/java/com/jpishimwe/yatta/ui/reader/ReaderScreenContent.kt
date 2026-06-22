package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.PageResult
import kotlinx.coroutines.launch

/**
 * Stateless reader surface (the testable half of the Screen+Content pattern). Renders the immersive
 * full-bleed pager for [ReaderUiState.Loaded], a spinner for [ReaderUiState.Loading], and a message
 * for [ReaderUiState.Error]. All interaction is reported up through [onEvent] / [onBack]; pages are
 * fetched via [loadPage].
 */
@Composable
fun ReaderScreenContent(
    state: ReaderUiState,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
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
    onBack: () -> Unit,
) {
    val pagerState =
        rememberPagerState(
            initialPage = state.currentPage,
            pageCount = { state.pageCount },
        )

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onEvent(ReaderEvent.PageChanged(it)) }
    }

    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
        ReaderPage(
            index = page,
            loadPage = loadPage,
            onToggleChrome = { onEvent(ReaderEvent.ToggleChrome) },
        )
    }

    ReaderChrome(
        visible = state.chromeVisible,
        pageCount = state.pageCount,
        onBack = onBack,
        pagerState = pagerState,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderChrome(
    visible: Boolean,
    pageCount: Int,
    onBack: () -> Unit,
    pagerState: androidx.compose.foundation.pager.PagerState,
) {
    val scope = rememberCoroutineScope()
    val currentPage = pagerState.currentPage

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

    if (pageCount > 1) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
            ) {
                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { value ->
                        scope.launch { pagerState.scrollToPage(value.toInt()) }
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
