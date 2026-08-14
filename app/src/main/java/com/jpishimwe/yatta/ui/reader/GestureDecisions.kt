package com.jpishimwe.yatta.ui.reader

/**
 * Fraction of the screen height the page must travel downward (it tracks the finger 1:1) before a
 * release commits the dismiss. A faster downward fling commits earlier regardless (see
 * [resolveDismiss]).
 */
const val DISMISS_COMMIT_FRACTION = 0.2f

/** Fraction of the screen height an upward drag must travel before the page grid opens. */
const val GRID_COMMIT_FRACTION = 0.15f

/**
 * Actions available in the long-press page actions sheet.
 *
 * `Info` and `Bookmark` are gone (polish-18 tasks 12–13): `Info`'s only content — the page count —
 * moved into the sheet's own identity header, the same fix `CoverActionsSheet`'s own `Info` row got
 * first; `Bookmark` was permanently `onClick = {}` behind a real-looking label and returns, as a row
 * that works, with [[reader-power-plan]].
 */
sealed interface PageAction {
    data object Share : PageAction

    data object SetAsCover : PageAction

    data object SaveToGallery : PageAction

    data object CopyImage : PageAction

    /** Opens the combined comic sheet (D8, unified-modals stage 6) for the comic being read. */
    data object ComicInfo : PageAction

    /** Opens the user-initiated bug-report sheet (crash-visibility-plan Layer 7, #41), pre-filled
     * with a live context snapshot of the page currently being read. */
    data object ReportProblem : PageAction
}

/** A [PageAction] paired with its availability. */
data class PageActionItem(
    val action: PageAction,
    val enabled: Boolean,
)

/**
 * Returns the ordered list of page actions. Pure: no side effects, no platform imports.
 * [comicId] gates Comic Info — omitted entirely (not shown disabled) when the comic has no library
 * record, matching [com.jpishimwe.yatta.ui.reader.ReaderUiState.Loaded.seriesVolumeLabel]'s same
 * fallback (task 14, polish-18: a silently-disabled row with no explanation is worse than no row).
 */
fun pageActions(comicId: Long?): List<PageActionItem> =
    buildList {
        add(PageActionItem(PageAction.Share, enabled = true))
        add(PageActionItem(PageAction.SaveToGallery, enabled = true))
        add(PageActionItem(PageAction.CopyImage, enabled = true))
        add(PageActionItem(PageAction.SetAsCover, enabled = true))
        if (comicId != null) add(PageActionItem(PageAction.ComicInfo, enabled = true))
        // Unlike ComicInfo, not gated on comicId — a ReportContext needs only ReaderUiState.Loaded
        // (always present here), not a library record (crash-visibility-plan task 20).
        add(PageActionItem(PageAction.ReportProblem, enabled = true))
    }

/**
 * Returns true to commit a dismiss (pop back), false to cancel (spring back).
 * [progress] is 0..1; [velocityPx] is the downward velocity in px/s; [flingThreshold] is the
 * minimum velocity to commit regardless of progress.
 */
fun resolveDismiss(
    progress: Float,
    velocityPx: Float,
    flingThreshold: Float,
): Boolean = progress >= DISMISS_COMMIT_FRACTION || velocityPx >= flingThreshold

/**
 * Returns true to expand the page-grid sheet, false to collapse. [velocityPx] is the upward
 * velocity in px/s (positive = upward); negative values are silently clamped.
 */
fun resolveGrid(
    progress: Float,
    velocityPx: Float,
    flingThreshold: Float,
): Boolean = progress >= GRID_COMMIT_FRACTION || velocityPx >= flingThreshold
