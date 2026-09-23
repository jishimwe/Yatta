package com.jpishimwe.yatta.ui.reader

import android.graphics.RuntimeShader
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.model.toReportString
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.comic.ComicSheet
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.YattaDialog
import com.jpishimwe.yatta.ui.designsystem.coverSharedElement
import com.jpishimwe.yatta.ui.settings.ReportProblemSheet
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

@Composable
private fun LoadedReader(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadCropBounds: suspend (Int) -> CropBounds,
    loadSpread: suspend (Int, Int) -> PageResult,
    thumbnailFile: suspend (Int) -> File?,
    spreadLayout: List<SpreadSlot>?,
    onBack: () -> Unit,
    getPageFile: suspend (Int) -> File? = { null },
    seedColor: Color,
    onOpenSeries: ((seriesId: Long) -> Unit)? = null,
    onMatchMetadata: ((seriesId: Long) -> Unit)? = null,
    sharpenShader: RuntimeShader? = null,
) {
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    var showComicInfo by remember { mutableStateOf(false) }
    var comicInfoAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var showDisplay by remember { mutableStateOf(false) }
    var displayAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var filtersAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var showReportProblem by remember { mutableStateOf(false) }
    var reportProblemAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var reportContext by remember { mutableStateOf<ReportContext?>(null) }
    // #32/N7: confirmation for the direction pill's long-press "use for all comics" promotion.
    var showDirectionDefaultPrompt by remember { mutableStateOf(false) }
    val isPagedMode = state.readingMode != ReadingMode.WebtoonVertical

    // Gesture state — recreated when the paged/webtoon mode boundary changes.
    val gestureState = remember(isPagedMode) { ReaderGestureState(isPagedMode) }
    var gridExpanded by rememberSaveable { mutableStateOf(false) }
    // Wire all callbacks via SideEffect so they always capture the current lambda values.
    SideEffect {
        gestureState.onDismiss = onBack
        gestureState.onGridExpand = { scope.launch { gridExpanded = true } }
        gestureState.onGridCollapse = { scope.launch { gridExpanded = false } }
        gestureState.isGridOpen = gridExpanded
    }

    // True immersive melt: hide/show system bars in lockstep with chrome.
    ImmersiveReaderEffect(chromeVisible = state.chromeVisible)

    val pageActionsIndex by gestureState.pageActionsIndex
    val pageActionsAnchor by gestureState.pageActionsAnchor

    // Suspend the 3-second chrome auto-hide while the grid, any open sheet, the Display panel, the
    // volume-switch prompt, or trackbar scrubbing has the user's attention. Without showDisplay here,
    // the top bar hides under an open panel and leaves it anchored to a button that is no longer on
    // screen (reader-display-panel plan task 8); showComicInfo had been missing from this list since
    // that sheet was added. showReportProblem joins proactively (crash-visibility-plan task 20)
    // rather than repeating that same omission a second time — showDirectionDefaultPrompt (#32/N7)
    // joins the same way.
    //
    // Deliberately not keyed on window size, width class, or orientation. A rotation or DeX
    // drag-resize must be a no-op for this countdown: it neither restarts it (chrome getting a fresh
    // 3 seconds because the device turned) nor fires it early. Chrome that was visible before a
    // config change stays visible after it purely because nothing here reacts to one — MainActivity
    // already survives config changes without recreating (window-adaptivity Task 0), so there is no
    // teardown/rebuild path that could reset `chromeVisible` either. Do not add windowSize /
    // windowWidthSizeClass here to "fix" chrome hiding mid-rotation — that both reintroduces rotation
    // as a reading interaction and, on a continuous DeX drag-resize, would restart on every frame.
    LaunchedEffect(
        state.chromeVisible,
        gridExpanded,
        pageActionsIndex,
        showDisplay,
        showFilters,
        showComicInfo,
        showReportProblem,
        showDirectionDefaultPrompt,
        state.pendingVolumeSwitch,
        gestureState.isScrubbing,
    ) {
        if (state.chromeVisible &&
            !gridExpanded &&
            pageActionsIndex == null &&
            !showDisplay &&
            !showFilters &&
            !showComicInfo &&
            !showReportProblem &&
            !showDirectionDefaultPrompt &&
            state.pendingVolumeSwitch == null &&
            !gestureState.isScrubbing
        ) {
            delay(3_000)
            onEvent(ReaderEvent.ToggleChrome)
        }
    }

    // Reveal chrome when an upward drag starts (grid gesture).
    val chromeVisibleState = rememberUpdatedState(state.chromeVisible)
    LaunchedEffect(gestureState) {
        snapshotFlow { gestureState.gridProgress > 0f }
            .collect { draggingUp ->
                if (draggingUp && !chromeVisibleState.value) {
                    onEvent(ReaderEvent.ToggleChrome)
                }
            }
    }

    // Window-driven spread⇄single default (Pillar A). Two pages need a wide *and* landscape-shaped
    // window: EXPANDED width alone isn't enough, because a large tablet (e.g. Tab S11 Ultra) is
    // EXPANDED-width even held in portrait and would otherwise show a cramped two-up. Device
    // orientation is not window aspect — a narrow split-screen / DeX window stays "landscape" but
    // isn't EXPANDED, so the width gate already excludes it. The resolver leaves a pinned/persisted
    // mode and continuous modes untouched; an auto switch neither pins nor persists. The current
    // content page is preserved automatically: the pagers re-init from state.currentPage (SinglePager
    // directly, SpreadPager via slotIndexForPage) and report it back through pageForSlot, so a slot
    // that still holds the current page doesn't rewrite it — a mid-read resize holds the reader's place.
    val windowWidthSizeClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val windowSize = currentWindowSize()
    val windowIsLandscape = windowSize.width >= windowSize.height
    LaunchedEffect(
        windowWidthSizeClass,
        windowIsLandscape,
        state.readingMode,
        state.readingModeUserPinned,
    ) {
        val resolved =
            resolveReadingMode(
                width = windowWidthSizeClass,
                isLandscape = windowIsLandscape,
                current = state.readingMode,
                userPinned = state.readingModeUserPinned,
            )
        if (resolved != state.readingMode) {
            onEvent(ReaderEvent.SetReadingMode(resolved, auto = true))
        }
    }

    // Collapse the page-grid on system back when expanded — without this, the PredictiveBackHandler
    // is disabled and NavHost's own back handling would pop the reader screen instead.
    BackHandler(enabled = gridExpanded) { gridExpanded = false }

    // PredictiveBackHandler — intercepts the system edge-swipe and drives the same exitProgress
    // visual as the in-content drag-down gesture (one exit, two triggers). Disabled while the grid
    // or any sheet owns back, so back dismisses those instead of the reader. `showComicInfo` joins
    // the list here: it had been in neither guard list since the sheet was added, so back over an
    // open comic sheet receded the whole reader. `showReportProblem` joins for the same reason
    // (crash-visibility-plan task 20). The volume-switch dialog owns back the same way — its own
    // GlassDialog PredictiveBackHandler resolves to "Resume" (see YattaDialog's onDismiss).
    PredictiveBackHandler(
        enabled =
            !gridExpanded &&
                pageActionsIndex == null &&
                !showDisplay &&
                !showFilters &&
                !showComicInfo &&
                !showReportProblem &&
                !showDirectionDefaultPrompt &&
                state.pendingVolumeSwitch == null,
    ) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                gestureState.seekExit(backEvent.progress)
            }
            // Committed. A real predictive-back gesture already drove exitProgress near 1 via
            // seekExit above, so this is a no-op animation; a plain button/three-button back
            // (no progress events) starts from 0 and plays the same recede here instead of
            // cutting straight to onBack() (motion-grounding §3 exit symmetry).
            gestureState.commitExit()
        } catch (_: CancellationException) {
            // System gesture cancelled — spring back.
            scope.launch { gestureState.springBackExit() }
        }
    }

    val hazeState = rememberHazeState()

    CompositionLocalProvider(
        LocalReaderGestureState provides gestureState,
        LocalSharpenShader provides sharpenShader,
        // The reader's own ambient glass backdrop — see LocalHazeState's doc. SinglePager/
        // SpreadPager/WebtoonReader/ContinuousHorizontalReader still take hazeState explicitly
        // (they own the hazeSource marking it), but ReaderTopBar/PageTracker/PageSelector below
        // no longer need it threaded through as a parameter.
        LocalHazeState provides hazeState,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(Color.Black.copy(alpha = 1f - gestureState.exitProgress))
                    },
        ) {
            // Reader surface — graphicsLayer driven by exitProgress for the dismiss gesture.
            // As the reader is dragged or recedes via predictive back, the alpha of the black
            // background fades to reveal the live library/series screen composed beneath.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Deferred read: only this layer re-evaluates as the drag updates.
                            val ep = gestureState.exitProgress
                            if (ep > 0f) {
                                // Track the finger 1:1 — ep is the downward drag as a fraction of
                                // screen height, so translationY == the actual distance dragged.
                                translationY = ep * size.height
                                val scale = lerp(1f, 0.92f, ep)
                                scaleX = scale
                                scaleY = scale
                                if (!reducedMotion) {
                                    shape =
                                        androidx.compose.foundation.shape.RoundedCornerShape(
                                            (lerp(0f, 24f, ep)).dp,
                                        )
                                    clip = true
                                }
                            }
                        },
            ) {
                when (state.readingMode) {
                    ReadingMode.Single ->
                        SinglePager(
                            state = state,
                            onEvent = onEvent,
                            loadPage = loadPage,
                            loadCropBounds = loadCropBounds,
                            thumbnailFile = thumbnailFile,
                            hazeState = hazeState,
                            gridExpanded = gridExpanded,
                            onGridExpandedChange = { gridExpanded = it },
                            seedColor = seedColor,
                        )
                    ReadingMode.Spread ->
                        SpreadPager(
                            state = state,
                            spreadLayout = spreadLayout,
                            onEvent = onEvent,
                            loadSpread = loadSpread,
                            thumbnailFile = thumbnailFile,
                            hazeState = hazeState,
                            gridExpanded = gridExpanded,
                            onGridExpandedChange = { gridExpanded = it },
                            seedColor = seedColor,
                        )
                    ReadingMode.WebtoonVertical ->
                        WebtoonReader(
                            state = state,
                            onEvent = onEvent,
                            loadPage = loadPage,
                            loadCropBounds = loadCropBounds,
                            thumbnailFile = thumbnailFile,
                            hazeState = hazeState,
                            gridExpanded = gridExpanded,
                            onGridExpandedChange = { gridExpanded = it },
                            seedColor = seedColor,
                        )
                    ReadingMode.ContinuousHorizontal ->
                        ContinuousHorizontalReader(
                            state = state,
                            onEvent = onEvent,
                            loadPage = loadPage,
                            loadCropBounds = loadCropBounds,
                            thumbnailFile = thumbnailFile,
                            hazeState = hazeState,
                            gridExpanded = gridExpanded,
                            onGridExpandedChange = { gridExpanded = it },
                            seedColor = seedColor,
                        )
                }
            }

            ReaderTopBar(
                state = state,
                // Same recede as drag-dismiss/predictive-back rather than an instant cut to
                // onBack() (motion-grounding §3 exit symmetry).
                onBack = { scope.launch { gestureState.commitExit() } },
                onEvent = onEvent,
                modifier = Modifier.align(Alignment.TopCenter),
                onOpenDisplay = { anchor ->
                    displayAnchor = anchor
                    showDisplay = true
                },
                onPromptDirectionDefault = { showDirectionDefaultPrompt = true },
            )
        }

        // Page-actions sheet — opened by long-press (anchored to the touch point) or the Display
        // panel's "Page actions…" row (anchored to that row); see PageImageSurface/ReaderDisplayPanel.
        if (pageActionsIndex != null) {
            PageActionsSheet(
                pageIndex = pageActionsIndex!!,
                pageCount = state.pageCount,
                comicId = state.comicId,
                seriesVolumeLabel = state.seriesVolumeLabel,
                comicKey = state.comicKey,
                writer = state.writer,
                year = state.year,
                thumbnailFile = thumbnailFile,
                onDismiss = { gestureState.hidePageActions() },
                onEvent = onEvent,
                onOpenComicInfo = { anchor ->
                    comicInfoAnchor = anchor
                    showComicInfo = true
                },
                onReportProblem = { anchor ->
                    reportProblemAnchor = anchor
                    // Captured now, from state.currentPage — not this sheet's own pageIndex param,
                    // which can differ when opened from the page grid on a different page than the
                    // one currently being read (task 20: "what I was looking at when I noticed the
                    // bug" means the latter).
                    reportContext =
                        ReportContext(
                            comicLabel = state.seriesVolumeLabel,
                            readingMode = state.readingMode.name,
                            pageIndex = state.currentPage,
                            pageCount = state.pageCount,
                            direction = state.direction.name,
                            windowWidthSizeClass = windowWidthSizeClass.toString(),
                            filterSpec = state.filterSpec.toReportString(),
                        )
                    showReportProblem = true
                },
                getPageFile = getPageFile,
                anchor = pageActionsAnchor,
            )
        }

        // The combined comic sheet (D8, unified-modals stage 6) — "Comic info…" from the page
        // actions sheet above, chained-anchored to that row (anchored-modals plan, Stage 4 task 15).
        // state.comicId is re-checked here (not just at dispatch time) since it's null until
        // resolveNeighbours completes.
        val comicId = state.comicId
        if (showComicInfo && comicId != null) {
            ComicSheet(
                comicId = comicId,
                onDismiss = { showComicInfo = false },
                anchor = comicInfoAnchor,
                // Both close the sheet before navigating away, same as every other in-tray
                // dismiss-then-act row (modal-grammar plan Stage 4, task 13) — the reader is
                // otherwise a dead end for reaching a comic's series or its match flow.
                onMatchMetadata = { seriesId ->
                    showComicInfo = false
                    onMatchMetadata?.invoke(seriesId)
                },
                onOpenSeries = { seriesId ->
                    showComicInfo = false
                    onOpenSeries?.invoke(seriesId)
                },
            )
        }

        // The user-initiated bug-report sheet (crash-visibility-plan Layer 7, #41) — "Report a
        // problem" from the page actions sheet above, chained-anchored to that row (anchored-modals
        // plan, Stage 4). reportContext is a frozen snapshot built at tap time (Approach: "the
        // context snapshot is captured at the call site, not read live by the sheet").
        if (showReportProblem) {
            ReportProblemSheet(
                context = reportContext,
                onDismiss = { showReportProblem = false },
                anchor = reportProblemAnchor,
            )
        }

        // Volume-switch resume prompt (#24) — a `Next` over-pull into a volume with saved progress
        // asks rather than silently resuming there; see ReaderUiState.Loaded.pendingVolumeSwitch.
        val pendingVolumeSwitch = state.pendingVolumeSwitch
        if (pendingVolumeSwitch != null) {
            YattaDialog(
                title =
                    stringResource(
                        R.string.reader_volume_switch_title,
                        pendingVolumeSwitch.title,
                    ),
                body =
                    stringResource(
                        R.string.reader_volume_switch_body,
                        pendingVolumeSwitch.savedPage + 1,
                    ),
                confirmLabel = stringResource(R.string.reader_volume_switch_start_over),
                onConfirm = { onEvent(ReaderEvent.ResolveVolumeSwitch(startFromBeginning = true)) },
                dismissLabel =
                    stringResource(
                        R.string.hero_cta_resume_page,
                        pendingVolumeSwitch.savedPage + 1,
                    ),
                onDismiss = {
                    onEvent(
                        ReaderEvent.ResolveVolumeSwitch(startFromBeginning = false),
                    )
                },
            )
        }

        // The direction pill's long-press confirmation (#32/N7) — promoting to the app-wide
        // default is a one-way write, so this gives it a beat to read before it commits, unlike the
        // plain tap (which just pins this comic, no dialog).
        if (showDirectionDefaultPrompt) {
            val directionName =
                stringResource(
                    if (state.direction == ReadingDirection.Ltr) {
                        R.string.reader_direction_ltr_name
                    } else {
                        R.string.reader_direction_rtl_name
                    },
                )
            YattaDialog(
                title = stringResource(R.string.reader_direction_default_title, directionName),
                body = stringResource(R.string.reader_direction_default_body),
                confirmLabel = stringResource(R.string.reader_direction_default_confirm),
                onConfirm = {
                    onEvent(ReaderEvent.PromoteDirectionToDefault)
                    showDirectionDefaultPrompt = false
                },
                dismissLabel = stringResource(R.string.reader_direction_default_cancel),
                onDismiss = { showDirectionDefaultPrompt = false },
            )
        }

        // The Display task panel — opened from ReaderTopBar's overflow button. "Page actions…"
        // chains its anchor into gestureState, an explicit callback from the owner of gestureState
        // rather than the panel reaching for LocalReaderGestureState the way the old dropdown did.
        if (showDisplay) {
            ReaderDisplayPanel(
                state = state,
                onEvent = onEvent,
                onOpenPageActions = { anchor ->
                    gestureState.showPageActions(state.currentPage, anchor)
                },
                onOpenFilters = { anchor ->
                    filtersAnchor = anchor
                    showFilters = true
                },
                onDismiss = { showDisplay = false },
                anchor = displayAnchor,
                seedColor = seedColor,
            )
        }

        // The filter task panel — one level down from the Display cluster's "Filters…" row, anchored
        // to it (chained anchoring). It sat inside the cluster for one iteration; eight rarely-used
        // colour controls were what made that surface tall enough to read as a settings screen.
        if (showFilters) {
            PageFilterPanel(
                spec = state.filterSpec,
                onEvent = onEvent,
                onDismiss = { showFilters = false },
                anchor = filtersAnchor,
                seedColor = seedColor,
            )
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
