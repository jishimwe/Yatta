package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private class FakeFrameClock(
    private val stepNanos: Long = 16_000_000L,
) : MonotonicFrameClock {
    private var timeNanos = 0L

    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        timeNanos += stepNanos
        return onFrame(timeNanos)
    }
}

class ReaderGestureStateTest {
    @Test
    fun `commitExit animates to 1 and dismisses once when reducedMotion is false`() =
        runTest {
            var dismissCount = 0
            val state =
                ReaderGestureState(
                    isPagedMode = true,
                    onDismiss = { dismissCount++ },
                )
            state.reducedMotion = false

            withContext(FakeFrameClock()) {
                state.commitExit()
                state.commitExit()
            }

            assertEquals(1f, state.exitProgress)
            assertEquals(1, dismissCount)
        }

    @Test
    fun `commitExit dismisses immediately without moving when reducedMotion is true`() =
        runTest {
            var dismissCount = 0
            val state =
                ReaderGestureState(
                    isPagedMode = true,
                    onDismiss = { dismissCount++ },
                )
            state.reducedMotion = true

            state.commitExit()

            assertEquals(0f, state.exitProgress)
            assertEquals(1, dismissCount)
        }

    @Test
    fun `onRelease delegates committed drag-dismiss to onCommitExitRequest when set`() =
        runTest {
            var requested = false
            var dismissedImmediately = false
            val state =
                ReaderGestureState(
                    isPagedMode = true,
                    onDismiss = { dismissedImmediately = true },
                )
            state.onCommitExitRequest = { requested = true }
            state.onVerticalDrag(0.5f)

            state.onRelease(velocityY = 0f)

            assertTrue(requested)
            assertEquals(false, dismissedImmediately)
        }
}
