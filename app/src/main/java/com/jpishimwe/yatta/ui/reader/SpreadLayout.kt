package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.ReadingDirection

/**
 * One slot in the spread pager. A [Single] occupies the full width (the cover, or a page that is
 * already a two-page spread); a [Pair] shows two portrait pages side by side. The layout is built
 * once from per-page dimensions so the pairing of every page stays stable as you read.
 */
sealed interface SpreadSlot {
    /** Representative (lowest) content page — drives the page slider and resume seeking. */
    val leadPage: Int

    fun contains(page: Int): Boolean

    data class Single(
        val page: Int,
    ) : SpreadSlot {
        override val leadPage get() = page

        override fun contains(page: Int) = this.page == page
    }

    data class Pair(
        val left: Int,
        val right: Int,
    ) : SpreadSlot {
        override val leadPage get() = left

        override fun contains(page: Int) = page == left || page == right
    }
}

/** Aspect ratio above which a page is treated as an already-double spread (i.e. landscape). */
const val WIDE_PAGE_MIN_RATIO = 1.0f

/** True when this page is wider than [WIDE_PAGE_MIN_RATIO]× its height — an already-double spread. */
fun IntSize.isWideSpread(): Boolean =
    height > 0 && width.toFloat() / height.toFloat() > WIDE_PAGE_MIN_RATIO

/**
 * Builds the spread layout from per-page wide flags. The cover (page 0) always stands alone; after
 * it, two consecutive portrait pages pair up, while any wide page (an already-double spread) takes a
 * slot to itself — which also re-aligns the pairing of every page that follows it.
 *
 * `wide[i]` is the wide flag for content page `i`; `null` means unknown and is treated as portrait.
 */
fun buildSpreadLayout(wide: List<Boolean?>): List<SpreadSlot> {
    val n = wide.size
    if (n == 0) return emptyList()
    val slots = ArrayList<SpreadSlot>(n)
    slots += SpreadSlot.Single(0) // cover always stands alone
    var i = 1
    while (i < n) {
        val thisWide = wide[i] == true
        val nextWide = i + 1 < n && wide[i + 1] == true
        when {
            thisWide -> {
                slots += SpreadSlot.Single(i)
                i += 1
            }
            i + 1 < n && !nextWide -> {
                slots += SpreadSlot.Pair(i, i + 1)
                i += 2
            }
            else -> {
                slots += SpreadSlot.Single(i)
                i += 1
            }
        }
    }
    return slots
}

/** All-portrait layout (cover alone, then strict pairs). Used until the header scan refines it. */
fun provisionalSpreadLayout(pageCount: Int): List<SpreadSlot> =
    buildSpreadLayout(List(pageCount) { false })

/** Index of the slot showing [page]; 0 if not found (defensive). */
fun List<SpreadSlot>.slotIndexForPage(page: Int): Int =
    indexOfFirst { it.contains(page) }.let { if (it >= 0) it else 0 }

/** The lead content page for a slot index; 0 if [slotIdx] is out of range (defensive). */
fun List<SpreadSlot>.leadPageForSlot(slotIdx: Int): Int = getOrNull(slotIdx)?.leadPage ?: 0

/**
 * The content page to report for a slot, given the page the reader is already on. A slot that still
 * shows [currentPage] means the reader has not moved — reporting the slot's lead page there would
 * silently walk progress back to the left page of a pair every time spread mode is entered. Any
 * other slot is represented by its lead page, as before.
 */
fun List<SpreadSlot>.pageForSlot(
    slotIdx: Int,
    currentPage: Int,
): Int {
    val slot = getOrNull(slotIdx) ?: return 0
    return if (slot.contains(currentPage)) currentPage else slot.leadPage
}

/**
 * The content page to report when the pager settles on [slotIdx], given a seek's intended target
 * (if any) and the page the reader was already on. A seek names a content page, but the pager only
 * understands slots — [seekTarget] recovers which half of the settled slot was actually asked for.
 * It only wins when [slotIdx]'s slot still contains it (a stale intent from an unrelated, later
 * settle must never be honoured); otherwise this defers to [pageForSlot].
 */
fun List<SpreadSlot>.resolveSettledPage(
    slotIdx: Int,
    seekTarget: Int?,
    currentPage: Int,
): Int {
    val intent = seekTarget?.takeIf { getOrNull(slotIdx)?.contains(it) == true }
    return intent ?: pageForSlot(slotIdx, currentPage)
}

/**
 * The two display indices for this slot, accounting for reading direction. A [SpreadSlot.Single]
 * yields `(page, -1)` so the spread renderer shows one centred page; an RTL [SpreadSlot.Pair] swaps
 * sides so the lower page index sits on the right.
 */
fun SpreadSlot.displayIndices(direction: ReadingDirection): kotlin.Pair<Int, Int> =
    when (this) {
        is SpreadSlot.Single -> kotlin.Pair(page, -1)
        is SpreadSlot.Pair ->
            if (direction == ReadingDirection.Rtl) {
                kotlin.Pair(right, left)
            } else {
                kotlin.Pair(left, right)
            }
    }
