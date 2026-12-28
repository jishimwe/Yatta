package com.jpishimwe.yatta.ui.reader

import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.io.File

/**
 * The loaded reader — pager host + chrome. Effects live in [ReaderEffects]'s functions; sheets and
 * dialogs live in [ReaderModalLayer]; every show/anchor flag below stays hoisted here (state
 * hoisting) and is threaded down as plain values + lambdas.
 */
@Composable
internal fun LoadedReader(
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
        gestureState.reducedMotion = reducedMotion
        gestureState.onCommitExitRequest = { scope.launch { gestureState.commitExit() } }
        gestureState.onGridExpand = { scope.launch { gridExpanded = true } }
        gestureState.onGridCollapse = { scope.launch { gridExpanded = false } }
        gestureState.isGridOpen = gridExpanded
    }

    // True immersive melt: hide/show system bars in lockstep with chrome.
    ImmersiveReaderEffect(chromeVisible = state.chromeVisible)

    val pageActionsIndex by gestureState.pageActionsIndex

    ReaderChromeAutoHideEffect(
        chromeVisible = state.chromeVisible,
        gridExpanded = gridExpanded,
        pageActionsOpen = pageActionsIndex != null,
        showDisplay = showDisplay,
        showFilters = showFilters,
        showComicInfo = showComicInfo,
        showReportProblem = showReportProblem,
        showDirectionDefaultPrompt = showDirectionDefaultPrompt,
        pendingVolumeSwitchActive = state.pendingVolumeSwitch != null,
        isScrubbing = gestureState.isScrubbing,
        onEvent = onEvent,
    )

    ReaderGridRevealEffect(
        gestureState = gestureState,
        chromeVisible = state.chromeVisible,
        onEvent = onEvent,
    )

    val windowWidthSizeClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val windowSize = currentWindowSize()
    val windowIsLandscape = windowSize.width >= windowSize.height
    ReaderModeResolverEffect(
        windowWidthSizeClass = windowWidthSizeClass,
        windowIsLandscape = windowIsLandscape,
        readingMode = state.readingMode,
        readingModeUserPinned = state.readingModeUserPinned,
        onEvent = onEvent,
    )

    ReaderBackHandling(
        gridExpanded = gridExpanded,
        onCollapseGrid = { gridExpanded = false },
        pageActionsOpen = pageActionsIndex != null,
        showDisplay = showDisplay,
        showFilters = showFilters,
        showComicInfo = showComicInfo,
        showReportProblem = showReportProblem,
        showDirectionDefaultPrompt = showDirectionDefaultPrompt,
        pendingVolumeSwitchActive = state.pendingVolumeSwitch != null,
        gestureState = gestureState,
        scope = scope,
    )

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
            ReaderPagerSurface(
                state = state,
                onEvent = onEvent,
                loadPage = loadPage,
                loadCropBounds = loadCropBounds,
                loadSpread = loadSpread,
                thumbnailFile = thumbnailFile,
                spreadLayout = spreadLayout,
                hazeState = hazeState,
                gridExpanded = gridExpanded,
                onGridExpandedChange = { gridExpanded = it },
                seedColor = seedColor,
                reducedMotion = reducedMotion,
                exitProgress = gestureState.exitProgress,
            )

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

        // The reader's sheets and dialogs — page-actions, comic info, report-a-problem,
        // volume-switch and direction-default prompt (moved to ReaderModalLayer, A3).
        ReaderModalLayer(
            state = state,
            onEvent = onEvent,
            gestureState = gestureState,
            thumbnailFile = thumbnailFile,
            getPageFile = getPageFile,
            windowWidthSizeClass = windowWidthSizeClass,
            showComicInfo = showComicInfo,
            comicInfoAnchor = comicInfoAnchor,
            onOpenComicInfo = { anchor ->
                comicInfoAnchor = anchor
                showComicInfo = true
            },
            onDismissComicInfo = { showComicInfo = false },
            showReportProblem = showReportProblem,
            reportProblemAnchor = reportProblemAnchor,
            reportContext = reportContext,
            onOpenReportProblem = { anchor, context ->
                reportProblemAnchor = anchor
                reportContext = context
                showReportProblem = true
            },
            onDismissReportProblem = { showReportProblem = false },
            showDirectionDefaultPrompt = showDirectionDefaultPrompt,
            onDismissDirectionDefaultPrompt = { showDirectionDefaultPrompt = false },
            onOpenSeries = onOpenSeries,
            onMatchMetadata = onMatchMetadata,
        )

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
