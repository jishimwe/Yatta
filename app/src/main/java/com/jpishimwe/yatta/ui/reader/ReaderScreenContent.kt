package com.jpishimwe.yatta.ui.reader

import android.content.res.Configuration
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay

/**
 * Stateless reader surface. All interaction is reported through [onEvent] / [onBack]; pages are
 * fetched via [loadPage] / [loadSpread]. Chrome (top bar + bottom slider) is backed by a Haze
 * glass surface via [ReaderControlSurface].
 */
@Composable
fun ReaderScreenContent(
    state: ReaderUiState,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadSpread: suspend (Int, Int) -> PageResult,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Per-page spread layout (wide pages stand alone); null until the header scan completes. */
    spreadLayout: List<SpreadSlot>? = null,
    /** Optional: cover path for the reader-entry shared-element cover overlay. */
    coverThumbPath: String? = null,
    /** Optional: stable key for the shared-element transition (comic-cover-{comicHash}). */
    sharedElementKey: Any? = null,
) {
    Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            ReaderUiState.Loading -> {
                CircularProgressIndicator()
                // Cover overlay during loading — provides the shared-element landing surface
                if (coverThumbPath != null) {
                    CoverOverlay(coverPath = coverThumbPath, sharedElementKey = sharedElementKey)
                }
            }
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
                    spreadLayout = spreadLayout,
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
    spreadLayout: List<SpreadSlot>?,
    onBack: () -> Unit,
) {
    LaunchedEffect(state.chromeVisible) {
        if (state.chromeVisible) {
            delay(3_000)
            onEvent(ReaderEvent.ToggleChrome)
        }
    }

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

    val hazeState = rememberHazeState()

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.readingMode) {
            ReadingMode.Single ->
                SinglePager(state, onEvent, loadPage, hazeState)
            ReadingMode.Spread ->
                SpreadPager(state, spreadLayout, onEvent, loadSpread, hazeState)
            ReadingMode.WebtoonVertical ->
                WebtoonReader(state, onEvent, loadPage, hazeState)
            ReadingMode.ContinuousHorizontal ->
                ContinuousHorizontalReader(state, onEvent, loadPage, hazeState)
        }

        ReaderTopBar(
            state = state,
            hazeState = hazeState,
            onBack = onBack,
            onEvent = onEvent,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

/** Static cover image shown during reader open — the landing surface for the shared-element transition. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CoverOverlay(
    coverPath: String,
    sharedElementKey: Any?,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    var imageModifier: Modifier = Modifier.fillMaxSize()
    if (sharedElementKey != null &&
        sharedTransitionScope != null &&
        animatedVisibilityScope != null
    ) {
        with(sharedTransitionScope) {
            imageModifier =
                imageModifier.sharedElement(
                    sharedContentState = rememberSharedContentState(key = sharedElementKey),
                    animatedVisibilityScope = animatedVisibilityScope,
                )
        }
    }

    AsyncImage(
        model = coverPath,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = imageModifier,
    )
}
