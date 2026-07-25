package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import com.jpishimwe.yatta.model.ReadingDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * Unit coverage for the pure [keyToReaderAction] mapper — every mapped key in both reading
 * directions, the RTL arrow swap, a `KeyUp` event, and an unmapped key. Pillar C of window
 * adaptivity.
 */
class ReaderKeyActionTest {
    @Test
    fun `LTR maps DirectionRight, PageDown, and Spacebar to Next`() {
        for (key in listOf(Key.DirectionRight, Key.PageDown, Key.Spacebar)) {
            assertEquals(
                ReaderKeyAction.Next,
                keyToReaderAction(key, KeyEventType.KeyDown, ReadingDirection.Ltr),
            )
        }
    }

    @Test
    fun `LTR maps DirectionLeft and PageUp to Previous`() {
        for (key in listOf(Key.DirectionLeft, Key.PageUp)) {
            assertEquals(
                ReaderKeyAction.Previous,
                keyToReaderAction(key, KeyEventType.KeyDown, ReadingDirection.Ltr),
            )
        }
    }

    @Test
    fun `RTL swaps only the arrow keys, not PageDown, PageUp, or Spacebar`() {
        assertEquals(
            ReaderKeyAction.Previous,
            keyToReaderAction(Key.DirectionRight, KeyEventType.KeyDown, ReadingDirection.Rtl),
        )
        assertEquals(
            ReaderKeyAction.Next,
            keyToReaderAction(Key.DirectionLeft, KeyEventType.KeyDown, ReadingDirection.Rtl),
        )
        assertEquals(
            ReaderKeyAction.Next,
            keyToReaderAction(Key.PageDown, KeyEventType.KeyDown, ReadingDirection.Rtl),
        )
        assertEquals(
            ReaderKeyAction.Previous,
            keyToReaderAction(Key.PageUp, KeyEventType.KeyDown, ReadingDirection.Rtl),
        )
        assertEquals(
            ReaderKeyAction.Next,
            keyToReaderAction(Key.Spacebar, KeyEventType.KeyDown, ReadingDirection.Rtl),
        )
    }

    @Test
    fun `Home and End map to First and Last regardless of direction`() {
        for (direction in ReadingDirection.entries) {
            assertEquals(
                ReaderKeyAction.First,
                keyToReaderAction(Key.MoveHome, KeyEventType.KeyDown, direction),
            )
            assertEquals(
                ReaderKeyAction.Last,
                keyToReaderAction(Key.MoveEnd, KeyEventType.KeyDown, direction),
            )
        }
    }

    @Test
    fun `Up and Down map to ScrollBackward and ScrollForward with no RTL swap`() {
        for (direction in ReadingDirection.entries) {
            assertEquals(
                ReaderKeyAction.ScrollForward,
                keyToReaderAction(Key.DirectionDown, KeyEventType.KeyDown, direction),
            )
            assertEquals(
                ReaderKeyAction.ScrollBackward,
                keyToReaderAction(Key.DirectionUp, KeyEventType.KeyDown, direction),
            )
        }
    }

    @Test
    fun `Escape maps to Exit regardless of direction`() {
        for (direction in ReadingDirection.entries) {
            assertEquals(
                ReaderKeyAction.Exit,
                keyToReaderAction(Key.Escape, KeyEventType.KeyDown, direction),
            )
        }
    }

    @Test
    fun `a KeyUp event always returns null, even for mapped keys`() {
        for (
        key in
        listOf(
            Key.DirectionRight,
            Key.DirectionLeft,
            Key.DirectionUp,
            Key.DirectionDown,
            Key.PageUp,
            Key.PageDown,
            Key.Spacebar,
            Key.MoveHome,
            Key.MoveEnd,
            Key.Escape,
        )
        ) {
            assertNull(keyToReaderAction(key, KeyEventType.KeyUp, ReadingDirection.Ltr))
        }
    }

    @Test
    fun `an unmapped key returns null`() {
        for (direction in ReadingDirection.entries) {
            assertNull(keyToReaderAction(Key.A, KeyEventType.KeyDown, direction))
            assertNull(keyToReaderAction(Key.Tab, KeyEventType.KeyDown, direction))
        }
    }
}
