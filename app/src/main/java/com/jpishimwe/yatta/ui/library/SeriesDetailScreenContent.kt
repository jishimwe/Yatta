package com.jpishimwe.yatta.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.metadata.MatchMode
import com.jpishimwe.yatta.ui.metadata.MatchModeBar
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.rememberHazeState

/**
 * Selects the next read target for a series:
 * 1. Most-recently-read in-progress tome.
 * 2. First unread tome (in issue-number order).
 * 3. First tome (fallback when all are read).
 */
fun selectReadTarget(comics: List<ComicWithProgress>): ComicWithProgress? {
    if (comics.isEmpty()) return null

    // 1. Most-recently-read in-progress tome
    val inProgress =
        comics
            .filter { it.progress != null && !it.progress.completed && it.progress.page > 0 }
            .maxByOrNull { it.progress!!.lastReadAt }
    if (inProgress != null) return inProgress

    // 2. First unread tome (in issue-number order)
    val sortedComics =
        comics.sortedWith(
            compareBy<ComicWithProgress> {
                it.comic.issueNumber
            }.thenBy { it.comic.id },
        )
    val firstUnread =
        sortedComics.firstOrNull {
            val p = it.progress
            p == null || (p.page == 0 && !p.completed)
        }
    if (firstUnread != null) return firstUnread

    // 3. First tome
    return sortedComics.firstOrNull()
}

/**
 * Selects the featured comic for the series header: the in-progress tome (page > 0) with the most
 * recent [lastReadAt], falling back to the first tome. Returns null for an empty list.
 */
fun selectFeaturedComic(comics: List<ComicWithProgress>): ComicWithProgress? =
    selectReadTarget(comics)

@Composable
fun SeriesDetailScreenContent(
    uiState: SeriesDetailUiState,
    onComicTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    paletteCache: CoverPaletteCache,
    modifier: Modifier = Modifier,
    match: MatchMode? = null,
    onComicGridTap: (ComicWithProgress) -> Unit = {},
    onFindMetadata: ((ModalAnchor?) -> Unit)? = null,
) {
    val hazeState = rememberHazeState()
    val modalController = requireGlassModalController()
    val findMetadataAnchorKey = "find-metadata-button"
    val review = match?.review
    val density = LocalDensity.current
    var matchBarHeight by remember { mutableStateOf(0.dp) }
    val gridState = rememberLazyGridState()

    // In match mode, back exits the mode rather than the series — same semantics as the × button
    // below, but for system/predictive back, which would otherwise pop the nav route and silently
    // discard the in-progress match.
    BackHandler(enabled = review != null) { match?.onExit?.invoke() }

    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            SeriesDetailUiState.Loading ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

            is SeriesDetailUiState.Loaded ->
                SeriesDetailGrid(
                    state = uiState,
                    hazeState = hazeState,
                    paletteCache = paletteCache,
                    onComicTap = onComicTap,
                    gridState = gridState,
                    match = match,
                    onComicGridTap = onComicGridTap,
                    // The panel's height is dynamic (loading/error/edition-notice states all
                    // differ), so the grid can't reserve a fixed guess for it — it has to be
                    // measured. The extra Spacing.lg is breathing room above the panel, matching
                    // the gap its own .padding(Spacing.lg) already leaves below it.
                    matchBarInset = if (review != null) matchBarHeight + Spacing.lg else 0.dp,
                )
        }

        // Unlike the home hero (which is pinned), the series hero scrolls away with the grid —
        // once it has, scrolled-under covers slide beneath the status-bar icons with nothing to
        // hold contrast, since the hero's own top scrim (HeroBackdrop) leaves with it. Fades in
        // only past a small scroll threshold so it never doubles up with that scrim while the
        // hero is still fully visible.
        val reducedMotion = LocalReducedMotion.current
        val scrimThresholdPx = with(density) { Spacing.lg.toPx() }
        val scrimVisible by
            remember(gridState) {
                derivedStateOf {
                    gridState.firstVisibleItemIndex > 0 ||
                        gridState.firstVisibleItemScrollOffset > scrimThresholdPx
                }
            }
        val scrimAlpha by
            animateFloatAsState(
                targetValue = if (scrimVisible) 1f else 0f,
                animationSpec = if (reducedMotion) snap() else Motion.effects,
                label = "seriesStatusBarScrim",
            )
        val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(statusBarInset + Spacing.xl)
                    .align(Alignment.TopCenter)
                    .graphicsLayer(alpha = scrimAlpha)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                        ),
                    ),
        )

        // In match mode, back leaves the mode rather than the series — the covers underneath are
        // the thing being matched, so leaving the screen would throw the match away by surprise.
        FloatingGlassCircle(
            onClick = if (review != null) match.onExit else onBack,
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(Spacing.lg),
        ) {
            Icon(
                if (review != null) YattaIcons.Close else YattaIcons.ArrowBack,
                contentDescription =
                    stringResource(
                        if (review != null) R.string.metadata_match_close else R.string.reader_back,
                    ),
            )
        }

        if (onFindMetadata != null && match == null) {
            FloatingGlassCircle(
                onClick = { onFindMetadata(modalController.anchorFor(findMetadataAnchorKey)) },
                hazeState = hazeState,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(Spacing.lg)
                        .modalAnchor(findMetadataAnchorKey),
            ) {
                Icon(
                    YattaIcons.FindMetadata,
                    contentDescription = stringResource(R.string.metadata_find_action),
                )
            }
        }

        if (review != null) {
            MatchModeBar(
                review = review,
                onEvent = match.onEvent,
                hazeState = hazeState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(Spacing.lg)
                        .onSizeChanged { size ->
                            matchBarHeight = with(density) { size.height.toDp() }
                        },
            )
        }
    }
}

fun ComicWithProgress.toComicInput(): ComicInput {
    val uri = Uri.parse(comic.fileUri)
    return if (comic.format == "FOLDER") ComicInput.Folder(uri) else ComicInput.Archive(uri)
}

@Preview
@Composable
private fun SeriesDetailScreenContentLoadingPreview() {
    YattaTheme {
        SeriesDetailScreenContent(
            uiState = SeriesDetailUiState.Loading,
            onComicTap = {},
            onBack = {},
            paletteCache = CoverPaletteCache(),
        )
    }
}

@Preview
@Composable
private fun SeriesDetailScreenContentLoadedPreview() {
    YattaTheme {
        SeriesDetailScreenContent(
            uiState = fakeSeriesDetailUiStateLoaded(),
            onComicTap = {},
            onBack = {},
            paletteCache = CoverPaletteCache(),
        )
    }
}

/**
 * Phone-width, in-progress hero (code-review fix): below the hero's compact-width threshold the
 * bottom strip no longer has room beside a full-height cover — this is the exact case that used
 * to wrap the "Continue Reading" label and collapse the progress bar to zero width.
 */
@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun SeriesDetailScreenContentCompactInProgressPreview() {
    YattaTheme {
        SeriesDetailScreenContent(
            uiState =
                SeriesDetailUiState.Loaded(
                    series = fakeSeries(0),
                    comics =
                        listOf(
                            fakeComicWithReadState(0, page = 40),
                            fakeComicWithProgress(1),
                            fakeComicWithProgress(2),
                        ),
                ),
            onComicTap = {},
            onBack = {},
            paletteCache = CoverPaletteCache(),
        )
    }
}

/**
 * The card's busiest real combination (polish-10 findings C/D): unread, in-progress (badge +
 * progress bar), and completed (badge + inline read-check) volumes side by side, plus the grid ▦
 * primary action — the ⋮ overflow that used to occupy TopEnd here moved behind long-press
 * (polish-11), so this is the card face at its final, decided density.
 */
@Preview
@Composable
private fun SeriesDetailScreenContentMixedReadStatesPreview() {
    YattaTheme {
        SeriesDetailScreenContent(
            uiState =
                SeriesDetailUiState.Loaded(
                    series = fakeSeries(0),
                    comics =
                        listOf(
                            fakeComicWithProgress(0),
                            fakeComicWithReadState(1, page = 40),
                            fakeComicWithReadState(2, page = 119, completed = true),
                        ),
                ),
            onComicTap = {},
            onBack = {},
            paletteCache = CoverPaletteCache(),
        )
    }
}
