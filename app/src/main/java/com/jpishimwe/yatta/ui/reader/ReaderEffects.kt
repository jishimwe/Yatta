package com.jpishimwe.yatta.ui.reader

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.window.core.layout.WindowSizeClass
import com.jpishimwe.yatta.model.ReadingMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// LoadedReader's side effects, split out so the pager/chrome layout composable itself stays
// readable. Each function takes the hoisted state it needs as plain parameters — the state
// itself stays owned by LoadedReader (state hoisting).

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
@Composable
internal fun ReaderChromeAutoHideEffect(
    chromeVisible: Boolean,
    gridExpanded: Boolean,
    pageActionsOpen: Boolean,
    showDisplay: Boolean,
    showFilters: Boolean,
    showComicInfo: Boolean,
    showReportProblem: Boolean,
    showDirectionDefaultPrompt: Boolean,
    pendingVolumeSwitchActive: Boolean,
    isScrubbing: Boolean,
    onEvent: (ReaderEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(
        chromeVisible,
        gridExpanded,
        pageActionsOpen,
        showDisplay,
        showFilters,
        showComicInfo,
        showReportProblem,
        showDirectionDefaultPrompt,
        pendingVolumeSwitchActive,
        isScrubbing,
    ) {
        if (chromeVisible &&
            !gridExpanded &&
            !pageActionsOpen &&
            !showDisplay &&
            !showFilters &&
            !showComicInfo &&
            !showReportProblem &&
            !showDirectionDefaultPrompt &&
            !pendingVolumeSwitchActive &&
            !isScrubbing
        ) {
            delay(3_000)
            currentOnEvent(ReaderEvent.ToggleChrome)
        }
    }
}

/** Reveal chrome when an upward drag starts (grid gesture). */
@Composable
internal fun ReaderGridRevealEffect(
    gestureState: ReaderGestureState,
    chromeVisible: Boolean,
    onEvent: (ReaderEvent) -> Unit,
) {
    val chromeVisibleState = rememberUpdatedState(chromeVisible)
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(gestureState) {
        snapshotFlow { gestureState.gridProgress > 0f }
            .collect { draggingUp ->
                if (draggingUp && !chromeVisibleState.value) {
                    currentOnEvent(ReaderEvent.ToggleChrome)
                }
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
@Composable
internal fun ReaderModeResolverEffect(
    windowSizeClass: WindowSizeClass,
    windowIsLandscape: Boolean,
    readingMode: ReadingMode,
    readingModeUserPinned: Boolean,
    onEvent: (ReaderEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(
        windowSizeClass,
        windowIsLandscape,
        readingMode,
        readingModeUserPinned,
    ) {
        val resolved =
            resolveReadingMode(
                windowSizeClass = windowSizeClass,
                isLandscape = windowIsLandscape,
                current = readingMode,
                userPinned = readingModeUserPinned,
            )
        if (resolved != readingMode) {
            currentOnEvent(ReaderEvent.SetReadingMode(resolved, auto = true))
        }
    }
}

/**
 * `BackHandler`/`PredictiveBackHandler` wiring for [LoadedReader]. Collapses the page-grid on
 * system back when expanded — without this, the [PredictiveBackHandler] is disabled and NavHost's
 * own back handling would pop the reader screen instead. The predictive handler intercepts the
 * system edge-swipe and drives the same exitProgress visual as the in-content drag-down gesture
 * (one exit, two triggers). Disabled while the grid or any sheet owns back, so back dismisses
 * those instead of the reader. `showComicInfo` joins the list here: it had been in neither guard
 * list since the sheet was added, so back over an open comic sheet receded the whole reader.
 * `showReportProblem` joins for the same reason (crash-visibility-plan task 20). The volume-switch
 * dialog owns back the same way — its own GlassDialog PredictiveBackHandler cancels the prompt
 * via `CancelVolumeSwitch` (see YattaDialog's `onCancel`).
 */
@Composable
internal fun ReaderBackHandling(
    gridExpanded: Boolean,
    onCollapseGrid: () -> Unit,
    pageActionsOpen: Boolean,
    showDisplay: Boolean,
    showFilters: Boolean,
    showComicInfo: Boolean,
    showReportProblem: Boolean,
    showDirectionDefaultPrompt: Boolean,
    pendingVolumeSwitchActive: Boolean,
    gestureState: ReaderGestureState,
    scope: CoroutineScope,
) {
    BackHandler(enabled = gridExpanded) { onCollapseGrid() }

    PredictiveBackHandler(
        enabled =
            !gridExpanded &&
                !pageActionsOpen &&
                !showDisplay &&
                !showFilters &&
                !showComicInfo &&
                !showReportProblem &&
                !showDirectionDefaultPrompt &&
                !pendingVolumeSwitchActive,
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
}
