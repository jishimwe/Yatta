package com.jpishimwe.yatta.ui.reader

/**
 * Fraction of the screen height the page must travel downward (it tracks the finger 1:1) before a
 * release commits the dismiss. A faster downward fling commits earlier regardless (see
 * [resolveDismiss]).
 */
const val DISMISS_COMMIT_FRACTION = 0.2f

/** Fraction of the screen height an upward drag must travel before the page grid opens. */
const val GRID_COMMIT_FRACTION = 0.15f

/** Actions available in the long-press page actions sheet. */
sealed interface PageAction {
    data object Share : PageAction

    data class Info(
        val index: Int,
    ) : PageAction

    data object SetAsCover : PageAction

    data object Bookmark : PageAction // always stubbed/disabled
}

/** A [PageAction] paired with its availability. */
data class PageActionItem(
    val action: PageAction,
    val enabled: Boolean,
)

/**
 * Returns the ordered list of page actions for [pageIndex]. Pure: no side effects, no
 * platform imports. Bookmark is always disabled — it is a forward seam for Phase 4 metadata.
 */
fun pageActions(pageIndex: Int): List<PageActionItem> =
    listOf(
        PageActionItem(PageAction.Share, enabled = true),
        PageActionItem(PageAction.Info(pageIndex), enabled = true),
        PageActionItem(PageAction.SetAsCover, enabled = true),
        PageActionItem(PageAction.Bookmark, enabled = false),
    )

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
