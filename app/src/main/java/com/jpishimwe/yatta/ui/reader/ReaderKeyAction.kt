package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import com.jpishimwe.yatta.model.ReadingDirection

/**
 * The reader intent produced by a hardware-keyboard key press — an intent, never a page number.
 * Each pager applies it to its own native index space (paged pagerState index or continuous-list
 * item index); see [SinglePager] / [SpreadPager] / [WebtoonReader] / [ContinuousHorizontalReader].
 * Pillar C of window adaptivity (DeX / Book Cover Keyboard navigation).
 */
enum class ReaderKeyAction {
    Next,
    Previous,
    First,
    Last,
    ScrollForward,
    ScrollBackward,
    Exit,
}

/**
 * Pure key → [ReaderKeyAction] mapper. Only [KeyEventType.KeyDown] produces an action — a
 * `KeyUp` (or any other event type) returns null so a single physical press doesn't fire twice.
 * An unmapped key also returns null so it is left unconsumed and can propagate normally.
 *
 * RTL (manga) swaps only the two arrow keys so the reading-forward key is always [Next] — the same
 * rule [BoundaryOverpull] uses for its swipe axis. Page Up/Down and Space read as book-style
 * "turn the page forward/back" rather than "move right/left", so they are direction-agnostic.
 * Up/Down (continuous-scroll modes) have no reading direction to swap against.
 */
fun keyToReaderAction(
    key: Key,
    type: KeyEventType,
    direction: ReadingDirection,
): ReaderKeyAction? {
    if (type != KeyEventType.KeyDown) return null
    val rtl = direction == ReadingDirection.Rtl
    return when (key) {
        Key.DirectionRight -> if (rtl) ReaderKeyAction.Previous else ReaderKeyAction.Next
        Key.DirectionLeft -> if (rtl) ReaderKeyAction.Next else ReaderKeyAction.Previous
        Key.PageDown, Key.Spacebar -> ReaderKeyAction.Next
        Key.PageUp -> ReaderKeyAction.Previous
        Key.MoveHome -> ReaderKeyAction.First
        Key.MoveEnd -> ReaderKeyAction.Last
        Key.DirectionDown -> ReaderKeyAction.ScrollForward
        Key.DirectionUp -> ReaderKeyAction.ScrollBackward
        Key.Escape -> ReaderKeyAction.Exit
        else -> null
    }
}
