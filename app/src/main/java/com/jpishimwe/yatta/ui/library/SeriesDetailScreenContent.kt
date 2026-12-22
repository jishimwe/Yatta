package com.jpishimwe.yatta.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.HeroGround
import com.jpishimwe.yatta.ui.designsystem.HeroGroundOverhang
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.MaxContentWidth
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaHero
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.metadata.MatchMode
import com.jpishimwe.yatta.ui.metadata.MatchModeBar
import com.jpishimwe.yatta.ui.series.SeriesSheet
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun SeriesDetailScreenContent(
    uiState: SeriesDetailUiState,
    onComicTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    paletteCache: CoverPaletteCache,
    modifier: Modifier = Modifier,
    match: MatchMode? = null,
    onComicGridTap: (ComicWithProgress) -> Unit = {},
    /** See [SeriesDetailGrid]'s parameter of the same name (task 2, completed-latch fix). */
    onReadAgain: (ComicWithProgress) -> Unit = {},
    onFindMetadata: ((ModalAnchor?) -> Unit)? = null,
    onRescanLibrary: () -> Unit = {},
) {
    val hazeState = rememberHazeState()
    val review = match?.review
    val density = LocalDensity.current
    var matchBarHeight by remember { mutableStateOf(0.dp) }
    val gridState = rememberLazyGridState()
    val loadedSeries = (uiState as? SeriesDetailUiState.Loaded)?.series
    val matchBarInset = if (review != null) matchBarHeight + Spacing.lg else 0.dp

    // The hero's info glyph always opens the *series* sheet — the subject on this screen is a
    // Collection by construction, so there is no comic case to branch on.
    var seriesSheetOpen by remember { mutableStateOf(false) }
    var seriesSheetAnchor by remember { mutableStateOf<ModalAnchor?>(null) }

    // In match mode, back exits the mode rather than the series — same semantics as the × button
    // below, but for system/predictive back, which would otherwise pop the nav route and silently
    // discard the in-progress match.
    BackHandler(enabled = review != null) { match?.onExit?.invoke() }

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
        ) {
            val heroSubject = (uiState as? SeriesDetailUiState.Loaded)?.heroSubject
            val heroHeight = rememberHeroHeight()
            val seedColor =
                rememberCoverSeedColor(
                    coverPath = heroSubject?.coverPath,
                    paletteCache = paletteCache,
                )

            // Keyed on the state's class, not the state itself, so a Loaded->Loaded refresh (a new
            // data-class instance on every write-state tick) never restarts this transition — only
            // an actual Loading/Loaded crossing does. Mirrors the library's own crossfade
            // (motion-grounding §4.1).
            AnimatedContent(
                targetState = uiState,
                contentKey = { it::class },
                transitionSpec = { fadeIn(Motion.effects).togetherWith(fadeOut(Motion.effects)) },
                label = "SeriesDetailStateCrossfade",
            ) { currentState ->
                when (currentState) {
                    SeriesDetailUiState.Loading -> SeriesDetailSkeleton()

                    is SeriesDetailUiState.Loaded ->
                        SeriesDetailGrid(
                            state = currentState,
                            hazeState = hazeState,
                            onComicTap = onComicTap,
                            gridState = gridState,
                            match = match,
                            onComicGridTap = onComicGridTap,
                            onReadAgain = onReadAgain,
                            onRescanLibrary = onRescanLibrary,
                            // Dynamic panel height must be measured, plus Spacing.lg gap.
                            matchBarInset = matchBarInset,
                            // Clears the ground's overhang too, not just the hero.
                            topPadding = heroHeight + HeroGroundOverhang,
                        )
                }
            }

            // Drawn above the grid so art reaches screen edges while covers scroll beneath the
            // pinned hero. See [HeroGround].
            HeroGround(
                coverPath = heroSubject?.coverPath,
                seedColor = seedColor,
                heroHeight = heroHeight,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            if (heroSubject != null) {
                YattaHero(
                    subject = heroSubject,
                    seedColor = seedColor,
                    onPrimaryClick = { heroSubject.next?.let(onComicTap) },
                    onInfoClick = { anchor ->
                        seriesSheetAnchor = anchor
                        seriesSheetOpen = true
                    },
                    // Claims the shared-element morph from the library card (motion-grounding §1).
                    sharedElementKey = heroSubject.sharedElementKey,
                    // Disabled during match review so tapping Read doesn't discard the session.
                    primaryEnabled = review == null,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .widthIn(max = MaxContentWidth)
                            .height(heroHeight),
                )
            }

            if (seriesSheetOpen && heroSubject != null) {
                SeriesSheet(
                    seriesId = heroSubject.series.id,
                    onDismiss = { seriesSheetOpen = false },
                    anchor = seriesSheetAnchor,
                    onReadNext = {
                        heroSubject.next?.let(onComicTap)
                        seriesSheetOpen = false
                    },
                    onMatchMetadata = {
                        onFindMetadata?.invoke(seriesSheetAnchor)
                        seriesSheetOpen = false
                    },
                )
            }

            SeriesDetailTopChrome(
                match = match,
                showUnmatchedDot = loadedSeries?.matched == false,
                onBack = onBack,
                onFindMetadata = onFindMetadata,
            )

            if (review != null) {
                MatchModeBar(
                    review = review,
                    onEvent = match.onEvent,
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
}

@Preview
@Composable
private fun SeriesDetailScreenContentLoadingPreview() {
    YattaTheme {
        // SeriesDetailScreenContent reaches requireGlassModalController() during composition
        // (modalAnchor on the header/covers), so the preview must mirror the real composition
        // root (YattaNavHost) by wrapping in GlassModalHost — otherwise it throws instead of
        // rendering.
        GlassModalHost {
            SeriesDetailScreenContent(
                uiState = SeriesDetailUiState.Loading,
                onComicTap = {},
                onBack = {},
                paletteCache = CoverPaletteCache(),
            )
        }
    }
}

@Preview
@Composable
private fun SeriesDetailScreenContentLoadedPreview() {
    YattaTheme {
        // See SeriesDetailScreenContentLoadingPreview above for why GlassModalHost is required.
        GlassModalHost {
            SeriesDetailScreenContent(
                uiState = fakeSeriesDetailUiStateLoaded(),
                onComicTap = {},
                onBack = {},
                paletteCache = CoverPaletteCache(),
            )
        }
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
        // See SeriesDetailScreenContentLoadingPreview above for why GlassModalHost is required.
        GlassModalHost {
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
        // See SeriesDetailScreenContentLoadingPreview above for why GlassModalHost is required.
        GlassModalHost {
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
}
