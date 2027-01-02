package com.jpishimwe.yatta.ui.reader

import android.graphics.RuntimeShader
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.coverSharedElement
import com.jpishimwe.yatta.ui.theme.YattaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Stateless reader surface. All interaction is reported through [onEvent] / [onBack]; pages are
 * fetched via [loadPage] / [loadSpread] / [thumbnailFile]. Chrome is built from the shared
 * floating-glass primitives, backed by Haze.
 *
 * [getPageFile] provides the full-resolution page file for the share action; defaults to null if
 * not wired (share will silently do nothing).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ReaderScreenContent(
    state: ReaderUiState,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadCropBounds: suspend (Int) -> CropBounds,
    loadSpread: suspend (Int, Int) -> PageResult,
    thumbnailFile: suspend (Int) -> File?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    spreadLayout: List<SpreadSlot>? = null,
    coverThumbPath: String? = null,
    sharedElementKey: Any? = null,
    onCoverOverlayFinished: () -> Unit = {},
    getPageFile: suspend (Int) -> File? = { null },
    seedColor: Color = MaterialTheme.colorScheme.primary,
    /** Threaded down to the "Comic info…" combined comic sheet (modal-grammar plan Stage 4, task
     * 13) — the reader is otherwise a dead end for both: there is no way from inside it to reach
     * the match flow that owns the open comic's metadata, or to leave for its series page. Null
     * defaults keep every existing preview/test working unchanged. */
    onOpenSeries: ((seriesId: Long) -> Unit)? = null,
    onMatchMetadata: ((seriesId: Long) -> Unit)? = null,
    /** The compiled AGSL sharpen shader (`SharpenShader`, a Hilt singleton) — see
     * [LocalSharpenShader]. Null default keeps every existing preview/test working unchanged;
     * [PageFilterSpec.sharpen] simply has no effect without it. */
    sharpenShader: RuntimeShader? = null,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val reducedMotion = LocalReducedMotion.current
    // Keep CoverOverlay alive as a sibling above the state crossfade so a fast archive open
    // (Loading -> Loaded in <100ms) never tears down the landing surface mid-flight.
    var showCoverOverlay by remember(coverThumbPath, sharedElementKey) {
        mutableStateOf(
            coverThumbPath != null &&
                state is ReaderUiState.Loading &&
                !state.isReopening,
        )
    }
    var coverOverlayAlpha by remember(coverThumbPath, sharedElementKey) {
        mutableFloatStateOf(1f)
    }

    LaunchedEffect(state) {
        if (state is ReaderUiState.Error ||
            (state is ReaderUiState.Loading && state.isReopening)
        ) {
            showCoverOverlay = false
        }
    }

    val isLoaded = state is ReaderUiState.Loaded
    LaunchedEffect(isLoaded) {
        if (isLoaded && showCoverOverlay) {
            if (sharedTransitionScope != null && sharedElementKey != null && !reducedMotion) {
                withFrameNanos {}
                withTimeoutOrNull(600L) {
                    snapshotFlow { sharedTransitionScope.isTransitionActive }.first { !it }
                }
            }
            animate(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = if (reducedMotion) tween(150) else Motion.effects,
            ) { value, _ -> coverOverlayAlpha = value }
            showCoverOverlay = false
        }
    }

    val currentOnCoverOverlayFinished by rememberUpdatedState(onCoverOverlayFinished)
    // Wait two frames after CoverOverlay leaves composition so SharedTransitionLayout detaches its
    // shared-element state before NavHost restores the grid card's visibility — otherwise flipping
    // both on the same frame triggers a reverse flight stamped on top of the live reader.
    LaunchedEffect(showCoverOverlay) {
        if (!showCoverOverlay) {
            withFrameNanos {}
            withFrameNanos {}
            currentOnCoverOverlayFinished()
        }
    }

    DisposableEffect(Unit) {
        onDispose { currentOnCoverOverlayFinished() }
    }

    // LoadedReader owns PredictiveBackHandler once open; cover Loading and Error here so a failed
    // or stalled archive open never traps the user inside the reader overlay.
    BackHandler(enabled = state !is ReaderUiState.Loaded, onBack = onBack)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        // Keyed on the state's class, not the state itself, so a Loaded->Loaded page turn (a new
        // data-class instance every time) never restarts this transition — only an actual
        // Loading/Loaded/Error crossing does. The cover melts into page 1 on Motion.effects
        // instead of a hard `when` cut (motion-grounding §3 hand-off).
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = { fadeIn(Motion.effects).togetherWith(fadeOut(Motion.effects)) },
            label = "ReaderStateCrossfade",
        ) { currentState ->
            when (currentState) {
                is ReaderUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!showCoverOverlay) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is ReaderUiState.Error ->
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black),
                    ) {
                        FloatingGlassCircle(
                            onClick = onBack,
                            modifier =
                                Modifier
                                    .align(Alignment.TopStart)
                                    .statusBarsPadding()
                                    .padding(horizontal = 18.dp, vertical = Spacing.md),
                        ) {
                            Icon(
                                imageVector = YattaIcons.ArrowBack,
                                contentDescription = stringResource(R.string.reader_back),
                            )
                        }
                        Column(
                            modifier =
                                Modifier
                                    .align(Alignment.Center)
                                    .widthIn(max = 420.dp)
                                    .padding(horizontal = Spacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                        ) {
                            Text(
                                text = stringResource(currentState.messageRes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                            YattaTonalButton(
                                text = stringResource(R.string.reader_back),
                                onClick = onBack,
                            )
                        }
                    }
                is ReaderUiState.Loaded ->
                    LoadedReader(
                        state = currentState,
                        onEvent = onEvent,
                        loadPage = loadPage,
                        loadCropBounds = loadCropBounds,
                        loadSpread = loadSpread,
                        thumbnailFile = thumbnailFile,
                        spreadLayout = spreadLayout,
                        onBack = onBack,
                        getPageFile = getPageFile,
                        seedColor = seedColor,
                        onOpenSeries = onOpenSeries,
                        onMatchMetadata = onMatchMetadata,
                        sharpenShader = sharpenShader,
                    )
            }
        }

        if (showCoverOverlay && coverThumbPath != null) {
            CoverOverlay(
                coverPath = coverThumbPath,
                sharedElementKey = sharedElementKey,
                alpha = coverOverlayAlpha,
            )
        }
    }
}

/**
 * Static cover image shown during reader open — the landing surface for the shared-element
 * transition. Sized and cropped like a resting [CoverCard] (aspect-locked, [ContentScale.Crop])
 * rather than [ContentScale.Fit] against the full screen, so the flight never changes the image's
 * framing at hand-off (motion-grounding §1) — letterboxed/pillarboxed on black instead.
 */
@Composable
private fun CoverOverlay(
    coverPath: String,
    sharedElementKey: Any?,
    alpha: Float,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = alpha }
                .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .aspectRatio(2f / 3f)
                    .coverSharedElement(sharedElementKey),
        ) {
            AsyncImage(
                model = coverPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview
@Composable
private fun ReaderScreenContentLoadingPreview() {
    YattaTheme {
        ReaderScreenContent(
            state = ReaderUiState.Loading(),
            onEvent = {},
            loadPage = { error("preview stub") },
            loadCropBounds = { CropBounds.Full },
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
        // ReaderScreenContent reaches requireGlassModalController() during composition (the page
        // dock's modalAnchor, ComicSheet), so the preview must mirror the real composition root
        // (YattaNavHost) by wrapping in GlassModalHost — otherwise it throws instead of rendering.
        GlassModalHost {
            ReaderScreenContent(
                state = fakeReaderStateLoaded(),
                onEvent = {},
                // Unlike an IDE preview's single-shot render, Roborazzi's capture rule actually
                // drives ReaderPage's produceState to completion (waitForIdle), so this IS called
                // — matching production's own no-source fallback (ReaderViewModel.loadPage)
                // instead of throwing renders a real, deterministic PageErrorTile rather than
                // crashing the capture.
                loadPage = { index -> PageResult.Failed(index, PageError.MissingEntry) },
                loadSpread = {
                    leftIndex,
                    _,
                    ->
                    PageResult.Failed(leftIndex, PageError.MissingEntry)
                },
                loadCropBounds = { CropBounds.Full },
                thumbnailFile = { null },
                onBack = {},
            )
        }
    }
}
