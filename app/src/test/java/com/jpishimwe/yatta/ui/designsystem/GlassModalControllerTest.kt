package com.jpishimwe.yatta.ui.designsystem

import dev.chrisbanes.haze.HazeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The stack state machine behind the anchored-modals plan's Stage 1 fix: push / dismiss /
 * dismiss-topmost / clear. No Compose test rule needed — [GlassModalController] holds plain
 * snapshot state, readable synchronously outside composition.
 */
class GlassModalControllerTest {
    private fun controller() = GlassModalController(HazeState())

    @Test
    fun `push opens the modal and adds one entry`() {
        val controller = controller()

        controller.push("a") { }

        assertTrue(controller.isModalOpen)
        assertEquals(listOf("a"), controller.stack.map { it.key })
    }

    @Test
    fun `pushing the same key again replaces the entry in place rather than duplicating`() {
        val controller = controller()

        controller.push("a") { }
        controller.push("a") { }

        assertEquals(1, controller.stack.size)
    }

    @Test
    fun `push appends after existing entries — a dialog opened over a sheet lands on top`() {
        val controller = controller()

        controller.push("sheet") { }
        controller.push("dialog") { }

        assertEquals(listOf("sheet", "dialog"), controller.stack.map { it.key })
    }

    @Test
    fun `dismiss removes only the entry with the matching key`() {
        val controller = controller()
        controller.push("sheet") { }
        controller.push("dialog") { }

        controller.dismiss("sheet")

        assertEquals(listOf("dialog"), controller.stack.map { it.key })
    }

    @Test
    fun `dismiss on an empty stack is a no-op`() {
        val controller = controller()

        controller.dismiss("missing")

        assertTrue(controller.stack.isEmpty())
        assertFalse(controller.isModalOpen)
    }

    @Test
    fun `dismissTopmost removes only the last entry`() {
        val controller = controller()
        controller.push("sheet") { }
        controller.push("dialog") { }

        controller.dismissTopmost()

        assertEquals(listOf("sheet"), controller.stack.map { it.key })
    }

    @Test
    fun `dismissTopmost on an empty stack is a no-op`() {
        val controller = controller()

        controller.dismissTopmost()

        assertTrue(controller.stack.isEmpty())
    }

    @Test
    fun `clear empties the whole stack regardless of depth`() {
        val controller = controller()
        controller.push("sheet") { }
        controller.push("dialog") { }

        controller.clear()

        assertTrue(controller.stack.isEmpty())
        assertFalse(controller.isModalOpen)
    }
}
