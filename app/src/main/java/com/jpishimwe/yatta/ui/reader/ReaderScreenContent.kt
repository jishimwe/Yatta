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
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import java.io.File

/**
 * Stateless reader surface. All interaction is reported through [onEvent] / [onBack]; pages are
 * fetched via [loadPage] / [loadSpread] / [thumbnailFile]. Chrome uses [ReaderControlSurface]
 * backed by Haze.
 */
@Composable
fun ReaderScreenContent(
    state: ReaderUiState,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadSpread: suspend (Int, Int) -> PageResult,
    thumbnailFile: suspend (Int) -> File?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    spreadLayout: List<SpreadSlot>? = null,
    coverThumbPath: String? = null,
    sharedElementKey: Any? = null,
) {
    Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            is ReaderUiState.Loading -> {
                CircularProgressIndicator()
                // Suppress cover overlay for in-place adjacent opens — the shared-element key
                // and cover path describe the original comic, not the new one.
                if (coverThumbPath != null && !state.isReopening) {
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
                    thumbnailFile = thumbnailFile,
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
    thumbnailFile: suspend (Int) -> File?,
    spreadLayout: List<SpreadSlot>?,
    onBack: () -> Unit,
) {
    // True immersive melt: hide/show system bars in lockstep with chrome.
    ImmersiveReaderEffect(chromeVisible = state.chromeVisible)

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
                SinglePager(state, onEvent, loadPage, thumbnailFile, hazeState)
            ReadingMode.Spread ->
                SpreadPager(state, spreadLayout, onEvent, loadSpread, thumbnailFile, hazeState)
            ReadingMode.WebtoonVertical ->
                WebtoonReader(state, onEvent, loadPage, thumbnailFile, hazeState)
            ReadingMode.ContinuousHorizontal ->
                ContinuousHorizontalReader(state, onEvent, loadPage, thumbnailFile, hazeState)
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

@Preview
@Composable
private fun ReaderScreenContentLoadingPreview() {
    YattaTheme {
        ReaderScreenContent(
            state = ReaderUiState.Loading(),
            onEvent = {},
            loadPage = { error("preview stub") },
            loadSpread = { _, _ -> error("preview stub") },
            thumbnailFile = { null },
            onBack = {},
        )
    }
}

@Preview
@Composable
private fun ReaderScreenContentLoadedPreview() {
    YattaTheme {
        ReaderScreenContent(
            state = fakeReaderStateLoaded(),
            onEvent = {},
            loadPage = { error("preview stub") },
            loadSpread = { _, _ -> error("preview stub") },
            thumbnailFile = { null },
            onBack = {},
        )
    }
}
