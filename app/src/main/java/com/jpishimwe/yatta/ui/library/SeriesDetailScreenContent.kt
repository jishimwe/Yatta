package com.jpishimwe.yatta.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.HeroGround
import com.jpishimwe.yatta.ui.designsystem.HeroGroundOverhang
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.MaxContentWidth
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaHero
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.metadata.MatchMode
import com.jpishimwe.yatta.ui.metadata.MatchModeBar
import com.jpishimwe.yatta.ui.series.SeriesSheet
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.rememberHazeState

/**
 * Selects the next read target for a series:
 * 1. Most-recently-read in-progress tome.
 * 2. First unread tome, in [comics]' own order.
 * 3. First tome (fallback when all are read).
 *
 * Contract: [comics] is assumed to already be in series order — the order
 * `ComicDao.getComicsWithProgressForSeries`/`getComicsForSeries` return it in
 * (`issue_number ASC NULLS LAST, title ASC`). This function does **not** re-sort — a prior
 * version did (`compareBy { it.comic.issueNumber }`), but Kotlin's nullable `compareBy` puts
 * nulls *first*, the opposite of the DAO's `NULLS LAST`, so an unnumbered volume could jump
 * ahead of a numbered one. Every caller must pass a repository/DAO-ordered list; see the
 * `selectReadTarget` call sites (`LibraryViewModel.onSeriesRead`, `SeriesDetailViewModel`'s hero
 * subject) for the two that currently exist, both already DAO-ordered.
 */
fun selectReadTarget(comics: List<ComicWithProgress>): ComicWithProgress? {
    if (comics.isEmpty()) return null

    // 1. Most-recently-read in-progress tome
    val inProgress =
        comics
            .filter { it.progress != null && !it.progress.completed && it.progress.page > 0 }
            .maxByOrNull { it.progress!!.lastReadAt }
    if (inProgress != null) return inProgress

    // 2. First unread tome, in the incoming (series) order
    val firstUnread =
        comics.firstOrNull {
            val p = it.progress
            p == null || (p.page == 0 && !p.completed)
        }
    if (firstUnread != null) return firstUnread

    // 3. First tome
    return comics.firstOrNull()
}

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
    val findMetadataAnchorKey = "find-metadata-button"
    val review = match?.review
    val density = LocalDensity.current
    var matchBarHeight by remember { mutableStateOf(0.dp) }
    val gridState = rememberLazyGridState()
    val loadedSeries = (uiState as? SeriesDetailUiState.Loaded)?.series
    // Hoisted out of the tree below, where the deeper CompositionLocalProvider indent pushed these
    // past ktlint's 100-col wrap.
    val matchBarInset = if (review != null) matchBarHeight + Spacing.lg else 0.dp
    val closeButtonDescriptionRes =
        if (review != null) R.string.metadata_match_close else R.string.reader_back

    // The hero's info glyph always opens the *series* sheet — the subject on this screen is a
    // Collection by construction, so there is no comic case to branch on.
    var seriesSheetOpen by remember { mutableStateOf(false) }
    var seriesSheetAnchor by remember { mutableStateOf<ModalAnchor?>(null) }

    // In match mode, back exits the mode rather than the series — same semantics as the × button
    // below, but for system/predictive back, which would otherwise pop the nav route and silently
    // discard the in-progress match.
    BackHandler(enabled = review != null) { match?.onExit?.invoke() }

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Box(modifier = modifier.fillMaxSize()) {
            val heroSubject = (uiState as? SeriesDetailUiState.Loaded)?.heroSubject
            val heroHeight = rememberHeroHeight()
            val seedColor =
                rememberCoverSeedColor(
                    coverPath = heroSubject?.coverPath,
                    paletteCache = paletteCache,
                )

            // Keyed on the state's class, not the state itself, so a Loaded->Loaded refresh (a new
            // data-class instance on every write-state tick) never restarts this transition — only an
            // actual Loading/Loaded crossing does. Mirrors the library's own crossfade
            // (motion-grounding §4.1) — the skeleton below gives Loading the same architecture as
            // Loaded so nothing pops when the swap happens.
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
                            // The panel's height is dynamic (loading/error/edition-notice states all
                            // differ), so the grid can't reserve a fixed guess for it — it has to be
                            // measured. The extra Spacing.lg is breathing room above the panel,
                            // matching the gap its own .padding(Spacing.lg) already leaves below it.
                            matchBarInset = matchBarInset,
                            // Clears the ground's overhang too, not just the hero — see the library's
                            // identical call for what happens when it doesn't.
                            topPadding = heroHeight + HeroGroundOverhang,
                        )
                }
            }

            // The page's ground: hoisted out of the hero so the art reaches the true screen edges without
            // a full-span grid item clawing back the grid's own contentPadding (what the deleted
            // `gridHorizontalBleed` existed to do), but drawn *above* the grid — the hero is pinned and
            // the covers scroll under it, so a ground beneath the grid would be replaced by whatever row
            // happens to be passing. See [HeroGround].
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
                    // Series detail is the one place this series' cover is on screen, so it claims the
                    // key and receives the morph from the library card that opened it (motion-grounding
                    // §1) — the library's own hero can't, since the grid behind it shows the same series.
                    sharedElementKey = heroSubject.sharedElementKey,
                    // Match mode's primary would open the reader on top of the in-progress match session
                    // and silently discard it (item 6, series-page review). The name, cover and facts
                    // stay; only the one destructive affordance goes.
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

            // In match mode, back leaves the mode rather than the series — the covers underneath are
            // the thing being matched, so leaving the screen would throw the match away by surprise.
            FloatingGlassCircle(
                onClick = if (review != null) match.onExit else onBack,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(Spacing.lg),
            ) {
                Icon(
                    if (review != null) YattaIcons.Close else YattaIcons.ArrowBack,
                    contentDescription = stringResource(closeButtonDescriptionRes),
                )
            }

            if (onFindMetadata != null && match == null) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(Spacing.lg),
                ) {
                    FloatingGlassCircle(
                        onClick = { onFindMetadata(ModalAnchor.Live(findMetadataAnchorKey)) },
                        modifier = Modifier.modalAnchor(findMetadataAnchorKey),
                    ) {
                        Icon(
                            YattaIcons.FindMetadata,
                            contentDescription = stringResource(R.string.metadata_find_action),
                        )
                    }
                    // The match signal moved off the hero's text column onto the action that would
                    // fix it (item 1, series-page review): a plain, non-interactive dot — not a
                    // second button — so it costs no extra tap target and no layout shift.
                    if (loadedSeries?.matched == false) {
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .size(7.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                }
            }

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

/**
 * Loading's structural stand-in for the hero + grid it's about to become — a dim hero-height block
 * plus one row of cover placeholders, so the page's architecture is stable from frame one and the
 * [SeriesDetailUiState.Loaded] crossfade lands into already-reserved space instead of a hard cut.
 * Mirrors the library's own `LibrarySkeleton` (motion-grounding §4.1).
 */
@Composable
private fun SeriesDetailSkeleton() {
    val heroHeight = rememberHeroHeight()
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(heroHeight).background(placeholderColor))
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover)
                        .background(placeholderColor),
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
