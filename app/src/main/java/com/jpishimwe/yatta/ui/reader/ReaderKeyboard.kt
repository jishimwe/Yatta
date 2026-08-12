package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
 * gate has released it, and keeps `Escape` reachable for the lifetime of the grid. Applied at the
 * [PageSelector] call site only — not inside `PageThumbnailGrid` itself, which is shared with
 * `SeriesPageGridScreen` and must not get this behaviour.
 *
 * Real, cell-level focus is put on the current page's thumbnail by `PageThumbnailGrid` itself (#22)
 * — this modifier does not fight that by requesting focus up front. Its job is the #43 safety net:
 * arrow-key 2D focus search can walk *out* of the grid entirely (there is no guarantee a directional
 * search stays inside a lazily-composed subtree), which leaves nothing focused and, since
 * `onPreviewKeyEvent` only fires for ancestors of the focused node, makes `Escape` unreachable.
 * `hasFocusWithin` tracks whether *any* descendant (the wrapping node or a grid cell) currently
 * holds focus; whenever that goes false while this modifier is still composed (i.e. the grid is
 * still expanded), focus is reclaimed here — not on a cell, deliberately, since that guarantees a
 * live node in this subtree for the `Escape` handler below to fire on regardless of what the
 * cell-focus path is doing.
 *
 * `onFocusChanged` **must precede** `focusRequester`/`focusable` in the chain below: its own KDoc
 * says it "listens to the state of the first `focusTarget` *following* this modifier", so it has to
 * sit upstream of the focus target it means to observe. Placing it after (as a first pass at this
 * fix once did — #43 follow-up review) makes this node's own focus target invisible to it: the
 * wrapper's `hasFocus` transitions (exactly the ones this reclaim produces) go unheard, so once
 * focus escapes a second time in the same grid-open session there is nothing left to flip
 * `hasFocusWithin` back to `false` and re-trigger the `LaunchedEffect` above — the safety net fires
 * once and goes permanently quiet. In the order below, `hasFocus` is read straight off this node's
 * own `focusable()` target, which Compose already reports as `true` whenever *it* is focused *or* a
 * descendant (a grid cell) is — an `ActiveParent` state — so cell-level focus is still observed
 * exactly as before.
 */
@Composable
internal fun Modifier.pageGridKeyboard(onCollapse: () -> Unit): Modifier {
    val focusRequester = remember { FocusRequester() }
    var hasFocusWithin by remember { mutableStateOf(false) }

    LaunchedEffect(hasFocusWithin) {
        if (!hasFocusWithin) {
            // Give any concurrent, separately-timed cell-focus request (PageThumbnailGrid's own
            // effect, or the pager's readerKeyboard releasing focus on the same recomposition that
            // expanded the grid) a frame to land first, so this fallback doesn't fight and undo it —
            // it only fires as a last resort, re-checked below.
            withFrameNanos {}
            if (!hasFocusWithin) {
                // requestFocus() throws if this node's FocusRequester hasn't attached yet (e.g. the
                // grid collapsed again inside that awaited frame).
                runCatching { focusRequester.requestFocus() }
            }
        }
    }

    return this
        .onFocusChanged { hasFocusWithin = it.hasFocus }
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
