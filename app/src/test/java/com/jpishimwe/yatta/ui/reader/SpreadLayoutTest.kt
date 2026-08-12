package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.ReadingDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Covers the spread layout that pairs portrait pages but lets an already-double (landscape) page
 * stand alone — and the slot/page mapping that seeds the spread pager on resume.
 */
class SpreadLayoutTest {
    @Test
    fun `portrait page is not a wide spread, landscape page is`() {
        assertFalse(IntSize(800, 1200).isWideSpread())
        assertFalse(IntSize(1000, 1000).isWideSpread()) // square is not wider than tall
        assertTrue(IntSize(2400, 1200).isWideSpread())
        assertTrue(IntSize(1201, 1200).isWideSpread())
    }

    @Test
    fun `all-portrait layout is cover alone then strict pairs`() {
        val layout = buildSpreadLayout(List(6) { false })
        assertEquals(
            listOf(
                SpreadSlot.Single(0),
                SpreadSlot.Pair(1, 2),
                SpreadSlot.Pair(3, 4),
                SpreadSlot.Single(5),
            ),
            layout,
        )
    }

    @Test
    fun `provisional layout matches the all-portrait layout`() {
        assertEquals(buildSpreadLayout(List(7) { false }), provisionalSpreadLayout(7))
    }

    @Test
    fun `a wide page stands alone and re-aligns the pairing after it`() {
        // pages: 0 cover, 1 portrait, 2 WIDE, 3 portrait, 4 portrait
        val wide = listOf(false, false, true, false, false)
        val layout = buildSpreadLayout(wide)
        assertEquals(
            listOf(
                SpreadSlot.Single(0), // cover
                SpreadSlot.Single(1), // can't pair with the wide page that follows
                SpreadSlot.Single(2), // the wide spread, alone
                SpreadSlot.Pair(3, 4), // pairing realigned
            ),
            layout,
        )
    }

    @Test
    fun `consecutive wide pages each stand alone`() {
        val layout = buildSpreadLayout(listOf(false, true, true, false))
        assertEquals(
            listOf(
                SpreadSlot.Single(0),
                SpreadSlot.Single(1),
                SpreadSlot.Single(2),
                SpreadSlot.Single(3),
            ),
            layout,
        )
    }

    @Test
    fun `unknown sizes are treated as portrait`() {
        val layout = buildSpreadLayout(listOf(null, null, null))
        assertEquals(listOf(SpreadSlot.Single(0), SpreadSlot.Pair(1, 2)), layout)
    }

    @Test
    fun `slotIndexForPage finds the slot containing a page`() {
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        assertEquals(0, layout.slotIndexForPage(0))
        assertEquals(1, layout.slotIndexForPage(1))
        assertEquals(2, layout.slotIndexForPage(2))
        assertEquals(3, layout.slotIndexForPage(3))
        assertEquals(3, layout.slotIndexForPage(4)) // pair (3,4) → same slot
    }

    @Test
    fun `leadPageForSlot returns lead page of the slot at given index`() {
        // layout: Single(0), Single(1), Single(2), Pair(3,4)
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        assertEquals(0, layout.leadPageForSlot(0))
        assertEquals(1, layout.leadPageForSlot(1))
        assertEquals(2, layout.leadPageForSlot(2))
        assertEquals(3, layout.leadPageForSlot(3)) // Pair(3,4).leadPage == 3
    }

    @Test
    fun `leadPageForSlot returns 0 for out-of-range index`() {
        val layout = buildSpreadLayout(listOf(false, false))
        assertEquals(0, layout.leadPageForSlot(99))
        assertEquals(0, layout.leadPageForSlot(-1))
    }

    @Test
    fun `pageForSlot returns the current page when the slot still contains it`() {
        // layout: Single(0), Single(1), Single(2), Pair(3,4)
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        // regression: entering the (3,4) slot from page 4 must not walk progress back to 3
        assertEquals(4, layout.pageForSlot(3, currentPage = 4))
        assertEquals(3, layout.pageForSlot(3, currentPage = 3))
    }

    @Test
    fun `pageForSlot returns the slot's lead page when the reader has moved to a different slot`() {
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        assertEquals(3, layout.pageForSlot(3, currentPage = 0)) // was on slot 0, now viewing slot 3
        assertEquals(2, layout.pageForSlot(2, currentPage = 4)) // was on slot 3, now viewing slot 2
    }

    @Test
    fun `pageForSlot returns 0 for out-of-range slot index`() {
        val layout = buildSpreadLayout(listOf(false, false))
        assertEquals(0, layout.pageForSlot(99, currentPage = 1))
        assertEquals(0, layout.pageForSlot(-1, currentPage = 1))
    }

    @Test
    fun `resolveSettledPage honours a seek target inside the settled slot`() {
        // layout: Single(0), Single(1), Single(2), Pair(3,4)
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        // seeking to page 4 (the companion of the lead page 3) must resolve to 4, not the slot's
        // lead — this is the #42 fix: a seek names a content page, not a slot.
        assertEquals(4, layout.resolveSettledPage(slotIdx = 3, seekTarget = 4, currentPage = 3))
    }

    @Test
    fun `resolveSettledPage ignores a seek target not inside the settled slot`() {
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        // seekTarget names a page in a different slot than the one that actually settled — a stale
        // intent, so it must be ignored in favour of pageForSlot's regular resolution.
        assertEquals(
            2,
            layout.resolveSettledPage(slotIdx = 2, seekTarget = 4, currentPage = 4),
        )
    }

    @Test
    fun `resolveSettledPage falls back to pageForSlot when there is no seek target`() {
        // layout: Single(0), Single(1), Single(2), Pair(3,4)
        val layout = buildSpreadLayout(listOf(false, false, true, false, false))
        // regression guard on 958b04d: currentPage is still returned when the slot contains it.
        assertEquals(4, layout.resolveSettledPage(slotIdx = 3, seekTarget = null, currentPage = 4))
        assertEquals(3, layout.resolveSettledPage(slotIdx = 3, seekTarget = null, currentPage = 0))
    }

    @Test
    fun `display indices put the lower page on the right for RTL pairs`() {
        val pair = SpreadSlot.Pair(3, 4)
        assertEquals(kotlin.Pair(3, 4), pair.displayIndices(ReadingDirection.Ltr))
        assertEquals(kotlin.Pair(4, 3), pair.displayIndices(ReadingDirection.Rtl))
    }

    @Test
    fun `display indices for a single slot leave the second side blank`() {
        val single = SpreadSlot.Single(2)
        assertEquals(kotlin.Pair(2, -1), single.displayIndices(ReadingDirection.Ltr))
        assertEquals(kotlin.Pair(2, -1), single.displayIndices(ReadingDirection.Rtl))
    }
}
