package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.LocalGlassModalController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// Keyboard-navigation plumbing (Pillar C of window adaptivity — DeX / Book Cover Keyboard). Split
// out of SinglePager.kt so the four pagers there stay focused on layout; each pager wires
// Modifier.readerKeyboard onto its root Box and applies the resulting ReaderKeyAction to its own
// native index space (pagerState or lazyListState) via one of the handle*KeyAction functions below.

/**
 * Grabs keyboard focus for a pager's root node and turns hardware key events into
 * [ReaderKeyAction]s via [onAction]. Focus is released — not just stopped from being
 * re-requested — whenever [gridExpanded] is true or a [LocalGlassModalController] modal is open,
 * so the expandable thumbnail grid and any open sheet can claim the keys the pager would otherwise
 * keep swallowing (D13). The nullable local (not `requireGlassModalController()`) keeps this
 * working in previews and anywhere outside `GlassModalHost`.
 */
@Composable
internal fun Modifier.readerKeyboard(
    direction: ReadingDirection,
    gridExpanded: Boolean = false,
    onAction: (ReaderKeyAction) -> Unit,
): Modifier {
    val focusRequester = remember { FocusRequester() }
    val keysEnabled = !gridExpanded && LocalGlassModalController.current?.isModalOpen != true
    LaunchedEffect(keysEnabled) {
        if (keysEnabled) focusRequester.requestFocus()
    }
    return this
        .focusRequester(focusRequester)
        .focusable(enabled = keysEnabled)
        .onPreviewKeyEvent { event ->
            if (!keysEnabled) return@onPreviewKeyEvent false
            val action = keyToReaderAction(event.key, event.type, direction)
            if (action == null) {
                false
            } else {
                onAction(action)
                true
            }
        }
}

/**
 * Claims keyboard focus for the expanded page-thumbnail grid once [readerKeyboard]'s `keysEnabled`
 * gate has released it. `Escape` collapses the grid via [onCollapse]; every other key is left
 * unhandled so arrows/Enter fall through to the grid's own native focus traversal and each cell's
 * `clickable`. Applied at the [PageSelector] call site only — not inside `PageThumbnailGrid`
 * itself, which is shared with `SeriesPageGridScreen` and must not get this behaviour.
 */
@Composable
internal fun Modifier.pageGridKeyboard(onCollapse: () -> Unit): Modifier {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The pager's `readerKeyboard` disables its own focusable in this same recomposition
        // (gridExpanded flips true), which synchronously clears its focus. That clear can land
        // after this request fires, wiping it out and leaving nothing focused (found via
        // on-device testing: opening the grid dropped focus entirely — no Escape-to-collapse, no
        // arrow traversal). Waiting a frame guarantees this request is the last word.
        withFrameNanos {}
        focusRequester.requestFocus()
    }
    return this
        .focusRequester(focusRequester)
        .focusable()
        .onPreviewKeyEvent { event ->
            if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                onCollapse()
                true
            } else {
                false
            }
        }
}

/** Applies a [ReaderKeyAction] to a paged (Single/Spread) pager's own slot index. */
internal fun handlePagedKeyAction(
    action: ReaderKeyAction,
    pagerState: PagerState,
    scope: CoroutineScope,
    gestureState: ReaderGestureState?,
) {
    when (action) {
        ReaderKeyAction.Next, ReaderKeyAction.ScrollForward -> {
            val target = (pagerState.currentPage + 1).coerceAtMost(pagerState.pageCount - 1)
            scope.launch { pagerState.scrollToPage(target) }
        }
        ReaderKeyAction.Previous, ReaderKeyAction.ScrollBackward -> {
            val target = (pagerState.currentPage - 1).coerceAtLeast(0)
            scope.launch { pagerState.scrollToPage(target) }
        }
        ReaderKeyAction.First -> scope.launch { pagerState.scrollToPage(0) }
        ReaderKeyAction.Last -> scope.launch { pagerState.scrollToPage(pagerState.pageCount - 1) }
        ReaderKeyAction.Exit -> gestureState?.let { gs -> scope.launch { gs.commitExit() } }
    }
}

/**
 * Applies a [ReaderKeyAction] to the webtoon vertical scroller. Forward/backward advance ~one
 * viewport at a time (there's no page-sized item to step by — panels tile continuously), matching
 * how a "page down" reads in a continuous-scroll reader.
 */
internal fun handleWebtoonKeyAction(
    action: ReaderKeyAction,
    lazyListState: LazyListState,
    pageCount: Int,
    scope: CoroutineScope,
    gestureState: ReaderGestureState?,
) {
    val viewport =
        lazyListState.layoutInfo.viewportSize.height
            .toFloat()
    when (action) {
        ReaderKeyAction.Next, ReaderKeyAction.ScrollForward ->
            scope.launch { lazyListState.animateScrollBy(viewport) }
        ReaderKeyAction.Previous, ReaderKeyAction.ScrollBackward ->
            scope.launch { lazyListState.animateScrollBy(-viewport) }
        ReaderKeyAction.First -> scope.launch { lazyListState.scrollToItem(0) }
        ReaderKeyAction.Last ->
            scope.launch { lazyListState.scrollToItem((pageCount - 1).coerceAtLeast(0)) }
        ReaderKeyAction.Exit -> gestureState?.let { gs -> scope.launch { gs.commitExit() } }
    }
}

/**
 * Applies a [ReaderKeyAction] to the continuous-horizontal scroller. Unlike webtoon, each item is
 * one full-width page, so forward/backward step by item exactly like the paged readers.
 */
internal fun handleContinuousHorizontalKeyAction(
    action: ReaderKeyAction,
    lazyListState: LazyListState,
    pageCount: Int,
    scope: CoroutineScope,
    gestureState: ReaderGestureState?,
) {
    when (action) {
        ReaderKeyAction.Next, ReaderKeyAction.ScrollForward -> {
            val target = (lazyListState.firstVisibleItemIndex + 1).coerceAtMost(pageCount - 1)
            scope.launch { lazyListState.scrollToItem(target) }
        }
        ReaderKeyAction.Previous, ReaderKeyAction.ScrollBackward -> {
            val target = (lazyListState.firstVisibleItemIndex - 1).coerceAtLeast(0)
            scope.launch { lazyListState.scrollToItem(target) }
        }
        ReaderKeyAction.First -> scope.launch { lazyListState.scrollToItem(0) }
        ReaderKeyAction.Last ->
            scope.launch { lazyListState.scrollToItem((pageCount - 1).coerceAtLeast(0)) }
        ReaderKeyAction.Exit -> gestureState?.let { gs -> scope.launch { gs.commitExit() } }
    }
}
