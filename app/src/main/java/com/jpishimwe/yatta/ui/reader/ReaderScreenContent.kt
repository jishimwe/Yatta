package com.jpishimwe.yatta.ui.reader

import android.graphics.RuntimeShader
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.coverSharedElement
import com.jpishimwe.yatta.ui.theme.YattaTheme
import java.io.File

/**
 * Stateless reader surface. All interaction is reported through [onEvent] / [onBack]; pages are
 * fetched via [loadPage] / [loadSpread] / [thumbnailFile]. Chrome is built from the shared
 * floating-glass primitives, backed by Haze.
 *
 * [getPageFile] provides the full-resolution page file for the share action; defaults to null if
 * not wired (share will silently do nothing).
 */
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
                        CircularProgressIndicator()
                        // Suppress cover overlay for in-place adjacent opens — the shared-element
                        // key and cover path describe the original comic, not the new one.
                        if (coverThumbPath != null && !currentState.isReopening) {
                            CoverOverlay(
                                coverPath = coverThumbPath,
                                sharedElementKey = sharedElementKey,
                            )
                        }
                    }
                }
                is ReaderUiState.Error ->
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(currentState.messageRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                        )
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
    }
}

/**
 * Static cover image shown during reader open — the landing surface for the shared-element
 * transition. Sized and cropped like a resting [CoverCard] (aspect-locked, [ContentScale.Crop])
 * rather than [ContentScale.Fit] against the full screen, so the flight never changes the image's
 * framing at hand-off (motion-grounding §1) — pillarboxed on black instead.
 */
@Composable
private fun CoverOverlay(
    coverPath: String,
    sharedElementKey: Any?,
) {
    Box(
        modifier =
            Modifier
                .fillMaxHeight()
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
