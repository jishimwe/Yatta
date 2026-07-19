package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/**
 * A modal's origin — the pressed object's bounds in window coordinates, captured at press time by
 * [Modifier.modalAnchor]. Absent (null, at the call sites that carry one) means "no identifiable
 * origin for this open" — the panel centres instead of anchoring.
 */
data class ModalAnchor(
    val boundsInWindow: Rect,
)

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
 * LTR only: "leading edge" is the top-left corner. No caller of this plan anchors in an RTL-mirrored
 * layout today (the app's RTL support is the reading direction, not modal placement).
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
