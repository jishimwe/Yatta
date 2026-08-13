package com.jpishimwe.yatta.ui.reader

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Unit coverage for the cause-chain match behind the reader's "can't reach this file" branch (#47).
 *
 * The shape that mattered on device is the wrapped one: an unmounted volume surfaces as
 * `IllegalArgumentException: Failed to determine if … is child of …` whose *cause* is
 * `FileNotFoundException: No root for 1B45-B9F0`. Matching only the top type missed it and the
 * reader fell through to the generic "Couldn't open this comic".
 */
class ThrowableCauseChainTest {
    @Test
    fun `matches the exception itself`() {
        assertTrue(FileNotFoundException("gone").hasCauseOfType<FileNotFoundException>())
    }

    @Test
    fun `matches a wrapped cause - the real unmounted-volume shape`() {
        val error =
            IllegalArgumentException(
                "Failed to determine if 1B45-B9F0:x is child of 1B45-B9F0:",
                FileNotFoundException("No root for 1B45-B9F0"),
            )
        assertTrue(error.hasCauseOfType<FileNotFoundException>())
    }

    @Test
    fun `matches a deeply nested cause`() {
        val error = RuntimeException("a", IllegalStateException("b", FileNotFoundException("c")))
        assertTrue(error.hasCauseOfType<FileNotFoundException>())
    }

    @Test
    fun `matches a subtype through its supertype`() {
        assertTrue(FileNotFoundException("gone").hasCauseOfType<IOException>())
    }

    @Test
    fun `does not match an unrelated chain`() {
        val error = IllegalArgumentException("bad", IllegalStateException("worse"))
        assertFalse(error.hasCauseOfType<FileNotFoundException>())
    }

    @Test
    fun `does not match a SecurityException, which has its own branch`() {
        assertFalse(SecurityException("denied").hasCauseOfType<FileNotFoundException>())
    }

    @Test
    fun `terminates on a self-referential chain`() {
        val error = RuntimeException("loop")
        error.initCause(error.let { RuntimeException("inner", it) })
        assertFalse(error.hasCauseOfType<FileNotFoundException>())
    }
}
