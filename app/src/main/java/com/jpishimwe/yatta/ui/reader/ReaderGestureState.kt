package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion

/**
 * Shared gesture state scoped to [LoadedReader] via [LocalReaderGestureState]. Holds the
 * progress floats driving dismiss/grid transforms and the page-actions sheet index. Provided once
 * at the [LoadedReader] level; read in [PageImageSurface] for gesture detection and long-press.
 *
 * [isPagedMode] gates the cross-axis detector — false in WebtoonVertical where the vertical
 * axis is fully taken by the reading direction.
 *
 * [exitProgress]/[gridProgress] are **plain snapshot floats written synchronously** from the
 * cross-axis detector (which already runs on the main thread). They are deliberately *not*
 * `Animatable`s during the drag: driving an `Animatable` from one `launch` per pointer event routes
 * every update through its `MutatorMutex`, which cancels the previous in-flight `snapTo` and can drop
 * accumulation — leaving the progress too low at release so the dismiss never commits. Only the
 * release spring-back is animated, from a single coroutine.
 *
 * All callbacks are wired by [LoadedReader] via SideEffect after creation.
 */
class ReaderGestureState(
    val isPagedMode: Boolean,
    var onDismiss: () -> Unit = {},
    var onGridExpand: () -> Unit = {},
    var onGridCollapse: () -> Unit = {},
) {
    /**
     * Mirrors [LoadedReader]'s gridExpanded boolean. Updated via SideEffect so the cross-axis
     * detector can check grid state without threading lambdas through every pager signature.
     * Written on the main thread only; safe to read in the gesture coroutine (same thread).
     */
    var isGridOpen: Boolean = false

    /** True while the user is actively scrubbing the page tracker slider. */
    var isScrubbing by mutableStateOf(false)

    /** 0 = reader fully visible; 1 = dismissed. Fraction of screen height dragged down. */
    var exitProgress by mutableFloatStateOf(0f)
        private set

    /** 0 = grid drag idle; grows with the upward drag (fraction of screen height). */
    var gridProgress by mutableFloatStateOf(0f)
        private set

    /**
     * Guards [commitExit] against re-entry. Holding a key (Escape, auto-repeating `KeyDown`s) fires
     * [commitExit] on every repeat; without this latch each call starts its own `exitProgress`
     * animation and they fight over the same float. Never reset: `commitExit` always ends by
     * calling [onDismiss], after which [LoadedReader] disposes the whole reader overlay — the next
     * open creates a fresh [ReaderGestureState] (`remember(isPagedMode)`-scoped). Plain `Boolean` is
     * safe here: every caller reaches [commitExit] via a `rememberCoroutineScope()` launch, which is
     * confined to the main thread, so there's no cross-thread race to guard against.
     */
    private var exiting = false

    /** Non-null while the page-actions sheet is open; contains the index of the long-pressed page. */
    val pageActionsIndex: MutableState<Int?> = mutableStateOf(null)

    /** The anchor the sheet opened with — the touch point or the chrome overflow button's bounds. */
    val pageActionsAnchor: MutableState<ModalAnchor?> = mutableStateOf(null)

    /**
     * Sets dismiss/grid progress from a vertical drag. [netFraction] is the **cumulative** signed
     * displacement since the drag began, as a fraction of screen height: positive = downward
     * (dismiss), negative = upward (grid). It is a net value (not a per-event delta) so a finger-lift
     * recoil — a few px in the opposite direction just before release — can't wipe accumulated
     * progress and abort the gesture. Called synchronously per pointer event.
     */
    fun onVerticalDrag(netFraction: Float) {
        if (netFraction >= 0f) {
            // Downward. If the grid is open, a downward drag collapses it instead of dismissing.
            if (isGridOpen) {
                onGridCollapse()
                return
            }
            exitProgress = netFraction.coerceIn(0f, 1f)
            gridProgress = 0f
        } else {
            // Upward. Open the grid the moment the drag crosses the threshold so it tracks the
            // gesture instead of only appearing on release.
            gridProgress = (-netFraction).coerceIn(0f, 1f)
            exitProgress = 0f
            if (gridProgress >= GRID_COMMIT_FRACTION && !isGridOpen) onGridExpand()
        }
    }

    /** Resets in-flight drag progress without committing (e.g. a second finger arrived). */
    fun cancelDrag() {
        exitProgress = 0f
        gridProgress = 0f
    }

    /** Directly seek the dismiss transform (0..1) — used by the predictive-back handler. */
    fun seekExit(progress: Float) {
        exitProgress = progress.coerceIn(0f, 1f)
    }

    /** Springs the dismiss transform back to rest (predictive-back cancel). */
    suspend fun springBackExit() {
        animate(exitProgress, 0f, animationSpec = spring(stiffness = 300f)) { v, _ ->
            exitProgress = v
        }
    }

    /**
     * Plays the same recede — scale down, round the corners, fade — that a committed drag-dismiss
     * or predictive-back gesture already produces via [exitProgress], then fires [onDismiss].
     * Used by button-back and by a non-gesture (three-button/no predictive-back-info) system back,
     * so every exit reads as one (motion-grounding §3). A no-op animation when [exitProgress] is
     * already near 1 — a real predictive-back gesture that drove it there via [seekExit].
     */
    suspend fun commitExit() {
        if (exiting) return
        exiting = true
        animate(exitProgress, 1f, animationSpec = Motion.spatial) { v, _ ->
            exitProgress = v
        }
        onDismiss()
    }

    /**
     * Called by the cross-axis detector on pointer-up. Resolves the current gesture and either
     * commits (fires [onDismiss]/[onGridExpand]) or cancels (springs back). [velocityY] is positive
     * downward, negative upward. On a dismiss commit, [onDismiss] is invoked **immediately** so the
     * back navigation can't be lost to a cancelled animation.
     */
    suspend fun onRelease(velocityY: Float) {
        when {
            exitProgress > 0f -> {
                val commit = resolveDismiss(exitProgress, velocityY, FLING_THRESHOLD)
                if (commit) {
                    onDismiss()
                } else {
                    animate(exitProgress, 0f, animationSpec = spring(stiffness = 300f)) { v, _ ->
                        exitProgress = v
                    }
                }
            }
            gridProgress > 0f -> {
                val upVelocity = (-velocityY).coerceAtLeast(0f)
                // A fast upward flick that didn't travel far enough during the drag still opens the
                // grid. Visibility is owned by gridExpanded, so gridProgress is always reset.
                if (resolveGrid(gridProgress, upVelocity, FLING_THRESHOLD)) onGridExpand()
                gridProgress = 0f
            }
        }
    }

    fun showPageActions(
        index: Int,
        anchor: ModalAnchor? = null,
    ) {
        pageActionsIndex.value = index
        pageActionsAnchor.value = anchor
    }

    fun hidePageActions() {
        pageActionsIndex.value = null
        pageActionsAnchor.value = null
    }

    companion object {
        private const val FLING_THRESHOLD = 1200f
    }
}

val LocalReaderGestureState = compositionLocalOf<ReaderGestureState?> { null }
