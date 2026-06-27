package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf

/**
 * Shared gesture state scoped to [LoadedReader] via [LocalReaderGestureState]. Holds the
 * animatables driving dismiss/grid transforms and the page-actions sheet index. Provided once
 * at the [LoadedReader] level; read in [PageImageSurface] for gesture detection and long-press.
 *
 * [isPagedMode] gates the cross-axis detector — false in WebtoonVertical where the vertical
 * axis is fully taken by the reading direction.
 *
 * [onDismiss] and [onGridExpand] are wired by [LoadedReader] after creation.
 */
class ReaderGestureState(
    val isPagedMode: Boolean,
    var onDismiss: () -> Unit = {},
    var onGridExpand: () -> Unit = {},
) {
    /** 0 = reader fully visible; 1 = dismiss fully animated. Driven by downward drag + system back. */
    val exitProgress = Animatable(0f)

    /** 0 = grid collapsed; 1 = grid fully expanded. Driven by upward drag. */
    val gridProgress = Animatable(0f)

    /** Non-null while the page-actions sheet is open; contains the index of the long-pressed page. */
    val pageActionsIndex: MutableState<Int?> = mutableStateOf(null)

    /**
     * Called by the cross-axis detector on pointer-up. Resolves the current gesture (dismiss or
     * grid) and either commits (animates to 1 then fires [onDismiss]/[onGridExpand]) or cancels
     * (springs back to 0). [velocityY] is positive downward, negative upward.
     */
    suspend fun onRelease(velocityY: Float) {
        when {
            exitProgress.value > 0f -> {
                if (resolveDismiss(exitProgress.value, velocityY, FLING_THRESHOLD)) {
                    exitProgress.animateTo(1f)
                    onDismiss()
                    exitProgress.snapTo(0f)
                } else {
                    exitProgress.animateTo(0f, spring(stiffness = 300f))
                }
            }
            gridProgress.value > 0f -> {
                val upVelocity = (-velocityY).coerceAtLeast(0f)
                if (resolveGrid(gridProgress.value, upVelocity, FLING_THRESHOLD)) {
                    gridProgress.animateTo(1f)
                    onGridExpand()
                } else {
                    gridProgress.animateTo(0f, spring(stiffness = 300f))
                }
            }
        }
    }

    fun showPageActions(index: Int) {
        pageActionsIndex.value = index
    }

    fun hidePageActions() {
        pageActionsIndex.value = null
    }

    companion object {
        private const val FLING_THRESHOLD = 1500f
    }
}

val LocalReaderGestureState = compositionLocalOf<ReaderGestureState?> { null }
