package com.jpishimwe.yatta.reader.decode

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MemoryBudgetTest {
    @Test
    fun `page dimension uses display longest edge times headroom when heap allows`() {
        val budget =
            computeMemoryBudget(displayWidthPx = 1600, displayHeightPx = 2560, heapClassMb = 512)
        // 2560 * 2.0 headroom = 5120, and a 512MB heap allows a larger square, so headroom wins.
        assertEquals(5120, budget.maxPageDimensionPx)
    }

    @Test
    fun `page dimension is capped by heap on a small heap`() {
        val budget =
            computeMemoryBudget(displayWidthPx = 2000, displayHeightPx = 2000, heapClassMb = 64)
        // 64MB heap → 25% = 16MB → /4 bytes = 4M px → sqrt ≈ 2048, below the 4000px headroom target
        // and above the 2000px display floor, so the heap cap binds.
        assertTrue(budget.maxPageDimensionPx in 2000..2100, "was ${budget.maxPageDimensionPx}")
    }

    @Test
    fun `page dimension never falls below the display longest edge`() {
        val budget =
            computeMemoryBudget(displayWidthPx = 3000, displayHeightPx = 4000, heapClassMb = 16)
        assertTrue(budget.maxPageDimensionPx >= 4000, "was ${budget.maxPageDimensionPx}")
    }

    @Test
    fun `disk cache respects the floor`() {
        val budget =
            computeMemoryBudget(displayWidthPx = 100, displayHeightPx = 100, heapClassMb = 64)
        assertTrue(budget.maxDiskCacheBytes >= 64L * 1024 * 1024)
    }

    @Test
    fun `rejects non-positive inputs`() {
        assertThrows(IllegalArgumentException::class.java) {
            computeMemoryBudget(0, 100, 128)
        }
        assertThrows(IllegalArgumentException::class.java) {
            computeMemoryBudget(100, 100, 0)
        }
    }
}
