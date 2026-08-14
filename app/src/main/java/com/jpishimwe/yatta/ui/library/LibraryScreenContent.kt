package com.jpishimwe.yatta.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.comic.ComicSheet
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.HeroCarousel
import com.jpishimwe.yatta.ui.designsystem.HeroGround
import com.jpishimwe.yatta.ui.designsystem.HeroGroundOverhang
import com.jpishimwe.yatta.ui.designsystem.MaxContentWidth
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.series.SeriesSheet
import com.jpishimwe.yatta.ui.settings.SettingsSheet

/**
 * Saves only a [ModalAnchor.Live]'s key — a plain `String`, already saveable with no custom
 * `Parcelable`/`@Serializable` wiring — so [manageLibrariesAnchor] and [settingsAnchor] survive
 * process death on the same lifetime as their paired `rememberSaveable` open flag
 * ([manageLibrariesOpen]/[settingsOpen]) instead of restoring open but anchorless and falling to the
 * full-height edge-sheet presentation on a tablet. Neither button this backs ever opens with a
 * [ModalAnchor.Fixed] (that variant has no key to save), so dropping one here on process death rather
 * than restoring it is not a real loss.
 */
private val ModalAnchorKeySaver =
    Saver<ModalAnchor?, String>(
        save = { anchor -> (anchor as? ModalAnchor.Live)?.key as? String },
        restore = { key -> ModalAnchor.Live(key) },
    )

@Composable
fun LibraryScreenContent(
    uiState: LibraryUiState,
    paletteCache: CoverPaletteCache,
    onSeriesTap: (seriesId: Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onRescan: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    modifier: Modifier = Modifier,
    onSeriesRead: (Long) -> Unit = {},
    onRemoveLibrary: (Long) -> Unit = {},
    onFindMetadata: (Long) -> Unit = {},
    onRescanLibrary: (Library) -> Unit = {},
    onRelinkLibrary: (Library) -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenCrashLogs: () -> Unit = {},
    relinkError: String? = null,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var actionsSheetSeries by remember { mutableStateOf<Series?>(null) }
    var actionsSheetComic by remember { mutableStateOf<ComicWithProgress?>(null) }
    var actionsSheetAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var manageLibrariesOpen by rememberSaveable { mutableStateOf(false) }
    var manageLibrariesAnchor by
        rememberSaveable(stateSaver = ModalAnchorKeySaver) { mutableStateOf<ModalAnchor?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsAnchor by
        rememberSaveable(stateSaver = ModalAnchorKeySaver) { mutableStateOf<ModalAnchor?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        // Keyed on the state's class, not the state itself, so a Loaded->Loaded refresh (a new
        // data-class instance on every scan tick / search keystroke) never restarts this
        // transition — only an actual Loading/Empty/Loaded crossing does. Content fades into
        // already-reserved space on Motion.effects instead of a hard `when` cut
        // (motion-grounding §4.1) — the skeleton below gives Loading the same architecture as
        // Loaded so nothing pops when the swap happens.
        AnimatedContent(
            targetState = uiState,
            contentKey = { it::class },
            transitionSpec = { fadeIn(Motion.effects).togetherWith(fadeOut(Motion.effects)) },
            label = "LibraryStateCrossfade",
        ) { currentState ->
            when (currentState) {
                LibraryUiState.Loading -> LibrarySkeleton()

                LibraryUiState.Empty ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = YattaIcons.Book,
                            title = stringResource(R.string.library_empty_title),
                            subtitle = stringResource(R.string.library_empty_subtitle),
                        )
                    }

                is LibraryUiState.Loaded -> {
                    val heroSubjects = currentState.heroSubjects
                    val heroHeight = rememberHeroHeight()
                    var heroPageIndex by remember { mutableIntStateOf(0) }
                    val currentSubject = heroSubjects?.subjects?.getOrNull(heroPageIndex)
                    val seedColor =
                        rememberCoverSeedColor(
                            coverPath = currentSubject?.coverPath,
                            paletteCache = paletteCache,
                        )

                    Box(Modifier.fillMaxSize()) {
                        LibraryGrid(
                            uiState = currentState,
                            heroSubjects = heroSubjects,
                            paletteCache = paletteCache,
                            onSeriesTap = onSeriesTap,
                            onComicTap = onComicTap,
                            onSeriesRead = onSeriesRead,
                            onSeriesLongPress = { series, anchor ->
                                actionsSheetSeries = series
                                actionsSheetAnchor = anchor
                            },
                            onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
                            // Clears the *ground*, not just the hero: the ground draws above the
                            // grid and runs HeroGroundOverhang past the hero's base, so a grid that
                            // only cleared heroHeight had its first item's top 120 dp painted over —
                            // on device that hid the recently-added rail's section header and the
                            // top half of its cover cards, which read as cropped art on a smear.
                            topPadding = heroHeight + HeroGroundOverhang,
                            modifier = Modifier.fillMaxSize(),
                        )

                        actionsSheetSeries?.let { series ->
                            SeriesSheet(
                                seriesId = series.id,
                                onDismiss = { actionsSheetSeries = null },
                                anchor = actionsSheetAnchor,
                                onReadNext = {
                                    onSeriesRead(series.id)
                                    actionsSheetSeries = null
                                },
                                onMatchMetadata = {
                                    onFindMetadata(series.id)
                                    actionsSheetSeries = null
                                },
                            )
                        }

                        actionsSheetComic?.let { cwp ->
                            ComicSheet(
                                comicId = cwp.comic.id,
                                onDismiss = { actionsSheetComic = null },
                                anchor = actionsSheetAnchor,
                                onRead = {
                                    onComicTap(cwp)
                                    actionsSheetComic = null
                                },
                            )
                        }

                        // The ground is a sibling *above* the grid, immediately beneath the hero it
                        // grounds — see HeroGround's own KDoc for why it can't live under the grid.
                        // It crossfades between pages while the pager slides: two different covers
                        // can't share one blurred layer, and a hard swap under a sliding foreground
                        // reads as a flicker rather than a change of subject.
                        Crossfade(
                            targetState = currentSubject?.coverPath,
                            animationSpec = Motion.effects,
                            label = "heroGroundCrossfade",
                            modifier = Modifier.align(Alignment.TopCenter),
                        ) { coverPath ->
                            HeroGround(
                                coverPath = coverPath,
                                seedColor = seedColor,
                                heroHeight = heroHeight,
                            )
                        }

                        if (heroSubjects != null) {
                            HeroCarousel(
                                heroSubjects = heroSubjects,
                                seedColor = seedColor,
                                heroHeight = heroHeight,
                                // A tome opens the reader; a series opens its page, where the
                                // marquee reappears as that series' own hero.
                                onPrimaryClick = { subject ->
                                    when (subject) {
                                        is HeroSubject.Tome -> onComicTap(subject.comic)
                                        is HeroSubject.Collection -> onSeriesTap(subject.series.id)
                                    }
                                },
                                onInfoClick = { subject, anchor ->
                                    actionsSheetAnchor = anchor
                                    when (subject) {
                                        is HeroSubject.Tome -> actionsSheetComic = subject.comic
                                        is HeroSubject.Collection ->
                                            actionsSheetSeries = subject.series
                                    }
                                },
                                onPageChanged = { page -> heroPageIndex = page },
                                modifier =
                                    Modifier
                                        .widthIn(max = MaxContentWidth)
                                        .align(Alignment.TopStart),
                            )
                        }

                        if (manageLibrariesOpen) {
                            ManageLibrariesSheet(
                                libraries = currentState.libraries,
                                libraryStats = currentState.libraryStats,
                                onRemove = onRemoveLibrary,
                                onRescan = onRescanLibrary,
                                onAddLibraryRoot = onAddLibraryRoot,
                                onDismiss = { manageLibrariesOpen = false },
                                anchor = manageLibrariesAnchor,
                                libraryHealth = currentState.libraryHealth,
                                onRelink = onRelinkLibrary,
                                relinkError = relinkError,
                            )
                        }
                    }
                }
            }
        }

        // One hoisted top bar for both Empty and Loaded, drawn above the hero/grid. Loading keeps
        // just its spinner (no chrome). Manage-libraries is offered only when a library is loaded.
        if (uiState !is LibraryUiState.Loading) {
            val loaded = uiState as? LibraryUiState.Loaded
            LibraryTopBar(
                searchActive = searchActive,
                searchQuery = loaded?.searchQuery ?: "",
                matchCount = loaded?.takeIf { it.searchQuery.isNotBlank() }?.series?.size,
                onSearchActivate = { searchActive = true },
                onSearchClose = {
                    searchActive = false
                    onSearchQueryChanged("")
                },
                onSearchQuery = onSearchQueryChanged,
                onRescan = onRescan,
                onAddLibraryRoot = onAddLibraryRoot,
                onManageLibraries =
                    loaded?.let {
                        { anchor: ModalAnchor? ->
                            manageLibrariesAnchor = anchor
                            manageLibrariesOpen = true
                        }
                    },
                onOpenSettings = { anchor ->
                    settingsAnchor = anchor
                    settingsOpen = true
                },
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        if (settingsOpen) {
            SettingsSheet(
                onDismiss = { settingsOpen = false },
                onOpenLicenses = onOpenLicenses,
                onOpenCrashLogs = onOpenCrashLogs,
                anchor = settingsAnchor,
            )
        }
    }
}
