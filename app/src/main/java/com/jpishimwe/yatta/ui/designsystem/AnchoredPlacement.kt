package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/**
 * A modal's origin — where an anchored panel should grow from and collapse back into. Absent (null,
 * at the call sites that carry one) means "no identifiable origin for this open" — the panel centres
 * instead of anchoring.
 *
 * [Live] is the overwhelmingly common case, and the only one a caller should construct: a [key] the
 * pressed element continuously reports via [Modifier.modalAnchor], resolved to a window [Rect] at
 * *placement* time by [AnchoredGlassSheet] — not once when the caller decided to open the modal. That
 * distinction is what fixes a real bug: the manifest lists `orientation|screenSize|screenLayout` in
 * its `configChanges`, so a rotation is handled in place and never recreates the Activity —
 * composition, and any plain `Rect` a caller captured at press time, both survive it unchanged. Since
 * the rotated window is a different shape, re-placing against that stale `Rect` made the panel jump
 * to where the button used to sit, or land off-window entirely. Resolving the key again on every
 * placement, instead, tracks the button through anything that can move it while the modal is open.
 *
 * [Fixed] exists only for a caller with no persistent element to key off of — the reader's page
 * long-press opens on the *touch point* ([com.jpishimwe.yatta.ui.reader.ReaderPage]), a one-off
 * coordinate that [Modifier.modalAnchor] has nothing to continuously report for. Its bounds are
 * frozen at construction and never re-resolved, so it does not share [Live]'s rotation-safety — an
 * acceptable gap, since there is no live position for a point tap to track back to in the first
 * place.
 */
sealed interface ModalAnchor {
    data class Live(
        val key: Any,
    ) : ModalAnchor

    data class Fixed(
        val boundsInWindow: Rect,
    ) : ModalAnchor
}

/**
 * Where an anchored panel comes to rest, and where its entry/exit scale should pivot from.
 *
 * [rect] is the panel's resting bounds in window coordinates — same units as the anchor and window
 * passed to [AnchoredPlacement.solve]. [transformOrigin] is the anchor's centre expressed as a
 * *fraction* of [rect]'s size, panel-local — the value a caller hands straight to
 * `graphicsLayer { transformOrigin = TransformOrigin(origin.x, origin.y) }`. It is deliberately not
 * clamped to `[0, 1]`: an anchor much bigger than the panel, or one clamped away from its aligned
 * position, can legitimately sit outside the panel's own bounds, and the pivot follows it there
 * rather than snapping to the nearest edge.
 */
data class AnchoredPlacementResult(
    val rect: Rect,
    val transformOrigin: Offset,
    val flippedVertically: Boolean,
    val centered: Boolean,
)

/**
 * Pure placement geometry for an anchored modal (anchored-modals plan, Stage 0) — deliberately kept
 * apart from any composable so the part of this plan most likely to be wrong on a real device (the
 * math) is the part covered by unit tests, not on-device trial and error.
 *
 * **Align, flip, clamp** — in that order:
 * 1. Align the panel's leading edge (top-left) to the anchor's leading edge, so a panel that draws
 *    its own anchor-shaped slot at its own top-left lands that slot exactly on the pressed object —
 *    which is what makes this read as anchored rather than as a nearby popover, with no caret needed.
 * 2. If the panel would overflow the window's bottom edge, flip it to hang from the anchor's bottom
 *    edge instead of its top — but only if that fully resolves the overflow; a flip that would still
 *    need clamping is worse than not flipping, so it's rejected in favour of the clamp below.
 * 3. Clamp both axes into the window with [margin] to spare. When the panel doesn't fit at all (it's
 *    wider or taller than the window minus two margins), clamping degenerates to centering that axis
 *    — the honest answer when there is no valid resting position, rather than a crash or an
 *    off-screen panel.
 *
 * Direction-agnostic by design, and confirmed on a device with an RTL system locale (2026-08-12,
 * Tab S11 Ultra — a different thing from the app's reading-direction setting, which is the only RTL
 * support this codebase's tests otherwise exercise): "leading edge" here is the top-left corner,
 * unconditionally, and that is correct as-is. [anchor] and [windowSize] are already absolute
 * window-space (`boundsInWindow`), so under a mirrored layout the library's resting cluster moves to
 * the window's visual left and the anchor's own `left` legitimately reports that mirrored position —
 * `solve` aligning top-**left** to it needs no mirroring of its own.
 *
 * The bug this device check *did* find (#23) was not here: it was two direction-aware placements
 * downstream, both re-mirroring an already-absolute result. First, `Modifier.offset {}` applying
 * [AnchoredPlacementResult.rect] — `offset` is layout-direction-aware, so it mirrored x a second
 * time under RTL. Second, and less obvious: an un-`align()`ed child of a `Box` is positioned by that
 * `Box`'s default `contentAlignment` (`Alignment.TopStart`), which is *also* direction-aware and
 * mirrors independently of the offset. Both had to be pinned to absolute-space for [solve]'s result
 * to land correctly: `Modifier.absoluteOffset {}` in place of `Modifier.offset {}`, and
 * `Modifier.align(AbsoluteAlignment.TopLeft)` on the placed child in place of its parent `Box`'s
 * default alignment. The obligation on every caller of [solve]: apply [AnchoredPlacementResult.rect]
 * through *both* of those absolute variants, never their layout-direction-aware counterparts — see
 * [AnchoredGlassSheet]'s placement `Modifier` for the corrected call site.
 */
object AnchoredPlacement {
    fun solve(
        anchor: Rect?,
        contentSize: Size,
        windowSize: Size,
        margin: Float,
    ): AnchoredPlacementResult {
        val windowRect = Rect(Offset.Zero, windowSize)
        if (anchor == null || !anchor.overlaps(windowRect)) {
            return centered(contentSize, windowSize)
        }

        var left = anchor.left
        var top = anchor.top
        var flipped = false

        if (top + contentSize.height > windowSize.height - margin) {
            val flippedTop = anchor.bottom - contentSize.height
            if (flippedTop >= margin) {
                top = flippedTop
                flipped = true
            }
        }

        left = clampAxis(left, contentSize.width, windowSize.width, margin)
        top = clampAxis(top, contentSize.height, windowSize.height, margin)

        val rect = Rect(Offset(left, top), contentSize)
        val originPx = anchor.center - rect.topLeft
        val originFraction =
            Offset(
                if (contentSize.width > 0f) originPx.x / contentSize.width else 0.5f,
                if (contentSize.height > 0f) originPx.y / contentSize.height else 0.5f,
            )
        return AnchoredPlacementResult(rect, originFraction, flipped, centered = false)
    }

    private fun centered(
        contentSize: Size,
        windowSize: Size,
    ): AnchoredPlacementResult {
        val left = (windowSize.width - contentSize.width) / 2f
        val top = (windowSize.height - contentSize.height) / 2f
        return AnchoredPlacementResult(
            rect = Rect(Offset(left, top), contentSize),
            transformOrigin = Offset(0.5f, 0.5f),
            flippedVertically = false,
            centered = true,
        )
    }

    /** Clamps [value] so a [size]-long span stays within `[margin, windowSize - margin]`; when the
     * span itself doesn't fit in that range, centers it instead of throwing or leaving it clamped
     * to one edge. */
    private fun clampAxis(
        value: Float,
        size: Float,
        windowSize: Float,
        margin: Float,
    ): Float {
        val minPos = margin
        val maxPos = windowSize - margin - size
        return if (maxPos >= minPos) value.coerceIn(minPos, maxPos) else (windowSize - size) / 2f
    }
}
