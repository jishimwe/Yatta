package com.jpishimwe.yatta.ui.designsystem

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.adaptive.currentWindowSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

private val AnchoredSheetMaxWidth = 620.dp
private val AnchoredSheetMargin = 16.dp
private val AnchoredDismissDistance = 140.dp
private const val ANCHORED_SHEET_MAX_HEIGHT_FRACTION = 0.7f
private const val ANCHORED_COMMIT_FRACTION = 0.65f
private const val ANCHORED_COLLAPSE_FRACTION = 0.6f

// The two fades the container transform runs on one clock (see [revealFraction]). The container —
// glass fill, border, shadow — is a plain rounded rect that survives being scaled, so it fades in
// almost immediately and stays up for the whole morph. The *content* is text: it must never be on
// screen while the panel is small enough to distort it, so it only starts arriving once the panel
// is a third of the way open, and on the way out it is gone long before the panel reaches the
// anchor. Without this split the whole sheet stayed legible all the way down into a cover-sized
// card — the "shrunk to a card" exit.
private const val CONTAINER_FADE_END = 0.30f
private const val CONTENT_FADE_START = 0.35f
private const val CONTENT_FADE_END = 0.85f

// Ceiling on the content layer's counter-scale (see the content graphicsLayer). 1/scale diverges as
// the panel collapses; past this point the content is fully faded out anyway, so clamping only
// bounds the size of a layer nobody can see.
private const val MAX_CONTENT_COUNTER_SCALE = 4f

/**
 * Rect-typed analogue of [GlassSheet]'s `SheetDismissState`: [currentRect] interpolates between a
 * resting rect and a collapsed one (the anchor's own rect, or a small centre stand-in when there is
 * none), reusing [Motion.spatialRect] for the entry and spring-back settles — [Motion.exitRect] for
 * the commit — while an active drag or predictive-back gesture writes [currentRect] synchronously
 * instead, for the same reason `ReaderGestureState` does: routing every drag delta through the
 * settle animation's mutex can drop accumulation.
 *
 * [isIdle] is the resting state, and it is a distinct state rather than "[currentRect] happens to
 * equal the resting rect". At rest the panel renders as a plain identity transform, so a resting
 * rect that *changes* — content finishing an async load and growing the sheet — is absorbed by the
 * layout alone. Comparing rects instead would leave the panel scaled by the ratio between the old
 * and new sizes until something re-settled it, and re-settling is worse still: a spring on the
 * transform stretches live text, where a relayout just moves it.
 */
private class AnchoredRectState(
    initialRect: Rect,
) {
    var currentRect by mutableStateOf(initialRect)
        private set

    /** True once a settle has landed: render identity and ignore [currentRect] entirely. */
    var isIdle by mutableStateOf(false)
        private set

    /** 0 = resting, 1 = fully collapsed — only meaningful mid-drag/mid-back-gesture. */
    var dragProgress by mutableFloatStateOf(0f)
        private set

    fun seek(
        fraction: Float,
        restingRect: Rect,
        collapsedRect: Rect,
    ) {
        isIdle = false
        dragProgress = fraction.coerceIn(0f, 1f)
        currentRect = lerp(restingRect, collapsedRect, dragProgress)
    }

    /** Jumps to [rect] with no animation — the entry's starting pose, once the real one is known. */
    fun snapTo(rect: Rect) {
        isIdle = false
        dragProgress = 0f
        currentRect = rect
    }

    /** Drops straight to rest, absorbing a resting-rect change the layout has already applied. */
    fun snapIdle(rect: Rect) {
        currentRect = rect
        dragProgress = 0f
        isIdle = true
    }

    /**
     * [restAtEnd] separates the settles that land the panel at rest (entry, spring-back) from the
     * one that lands it collapsed and on its way out of composition (commit), which must keep
     * rendering its transform until the caller's `onDismiss` actually removes it.
     */
    suspend fun settle(
        target: Rect,
        spec: AnimationSpec<Rect>,
        restAtEnd: Boolean,
    ) {
        isIdle = false
        animate(Rect.VectorConverter, currentRect, target, animationSpec = spec) { r, _ ->
            currentRect = r
        }
        if (restAtEnd) snapIdle(target)
    }
}

/**
 * The morph's shared clock: 0 with the panel at [collapsedRect], 1 with it at [restingRect].
 *
 * Deliberately *not* the raw scale factor. The collapsed rect is the anchor — a real cover card, not
 * a point — so raw scale bottoms out somewhere around 0.3, and an alpha driven off it (as this used
 * to be) can never reach zero: the sheet popped out of existence at a quarter opacity. Normalising
 * against the collapsed scale gives both fades a range that actually ends.
 */
private fun revealFraction(
    current: Rect,
    restingRect: Rect,
    collapsedRect: Rect,
): Float {
    val restWidth = restingRect.width.coerceAtLeast(1f)
    val restHeight = restingRect.height.coerceAtLeast(1f)
    val raw = (current.width / restWidth + current.height / restHeight) / 2f
    val floor = (collapsedRect.width / restWidth + collapsedRect.height / restHeight) / 2f
    val span = 1f - floor
    return if (span <= 0.001f) 1f else ((raw - floor) / span).coerceIn(0f, 1f)
}

/** Maps [revealFraction] onto one fade's own slice of the timeline. */
private fun fadeSegment(
    fraction: Float,
    start: Float,
    end: Float,
): Float = ((fraction - start) / (end - start)).coerceIn(0f, 1f)

/**
 * The floating, content-sized panel [GlassSheet] dispatches to when there's a real anchor and the
 * window is wide enough (anchored-modals plan, Stage 3). Width is capped at
 * [AnchoredSheetMaxWidth]; height is capped at [ANCHORED_SHEET_MAX_HEIGHT_FRACTION] of the window —
 * a genuine `heightIn(max = …)` constraint, not a forced outer scroll, so content that already
 * manages its own scrolling (a `LazyColumn` search list) isn't handed the double-scrollable crash
 * that an unconditional `Modifier.verticalScroll()` wrapper would cause; content that doesn't scroll
 * is simply clipped to the cap, same as any other over-tall composable.
 *
 * Position comes from [AnchoredPlacement.solve]; entry, spring-back, and commit all animate
 * [AnchoredRectState.currentRect] with [Motion.spatialRect] between that resting rect and a
 * "collapsed" one. The translate half of that growth is placement-time (a `Modifier.offset {}`),
 * so Haze live-samples the backdrop under the moving panel; only the scale is a top-left-pivoted
 * `graphicsLayer` transform, not a real relayout — the same growth the plan calls for, without
 * re-measuring content every frame. Alpha rides the same scale (no separate fade timeline to keep
 * in sync).
 *
 * No scrim (task 11) — focus comes from the blur [hazeState] is already computing. The invisible
 * tap-catcher below the panel still dismisses on an outside tap, animating the same collapse as a
 * drag release or predictive back rather than cutting straight to [onDismiss] (task 9).
 */
@Composable
internal fun AnchoredGlassSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState?,
    seedColor: Color?,
    isTopmost: Boolean,
    anchor: ModalAnchor,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val windowSizePx = currentWindowSize()
    val windowSize =
        remember(windowSizePx) { Size(windowSizePx.width.toFloat(), windowSizePx.height.toFloat()) }
    val marginPx = with(density) { AnchoredSheetMargin.toPx() }
    val maxWidthPx = with(density) { AnchoredSheetMaxWidth.toPx() }
    val contentWidthPx =
        (windowSize.width - 2 * marginPx)
            .coerceAtMost(
                maxWidthPx,
            ).coerceAtLeast(1f)
    val maxHeightPx = windowSize.height * ANCHORED_SHEET_MAX_HEIGHT_FRACTION

    var measuredHeightPx by remember {
        mutableFloatStateOf(maxHeightPx.coerceAtMost(with(density) { 220.dp.toPx() }))
    }
    val contentSize =
        remember(contentWidthPx, measuredHeightPx) { Size(contentWidthPx, measuredHeightPx) }

    val placement =
        remember(anchor, contentSize, windowSize, marginPx) {
            AnchoredPlacement.solve(anchor.boundsInWindow, contentSize, windowSize, marginPx)
        }
    val restingRect = placement.rect
    val collapsedRect =
        remember(anchor, restingRect, placement.centered) {
            if (placement.centered) {
                val center = restingRect.center
                val w = restingRect.width * ANCHORED_COLLAPSE_FRACTION
                val h = restingRect.height * ANCHORED_COLLAPSE_FRACTION
                Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f)
            } else {
                anchor.boundsInWindow
            }
        }

    val rectState = remember { AnchoredRectState(initialRect = collapsedRect) }
    val settleSpec: AnimationSpec<Rect> = if (reducedMotion) tween(150) else Motion.spatialRect
    val exitSpec: AnimationSpec<Rect> = if (reducedMotion) tween(150) else Motion.exitRect
    val commitDistancePx = with(density) { AnchoredDismissDistance.toPx() }

    // The very first restingRect is computed from measuredHeightPx's placeholder guess, not the
    // content's real height — onSizeChanged corrects it moments later. Rather than visibly animate
    // to the guessed rect and then re-settle to the corrected one (the "opens at the wrong size,
    // then resizes" bug), the panel stays invisible (see the graphicsLayer's alpha below) and un-
    // animated until the first real measurement lands, then plays exactly one settle — from the
    // anchor to the now-correct restingRect.
    var hasMeasuredOnce by remember { mutableStateOf(false) }

    // Exactly one grow-from-anchor per open. Every restingRect change *after* it lands — an async
    // load growing the body, a rotation, an image arriving — is absorbed by the layout instead
    // (snapIdle), because animating it would mean springing the transform, and a spring on the
    // transform stretches text that is sitting right there being read. See AnchoredRectState.isIdle.
    //
    // Two flags, not one: hasStartedEntry stops a mid-entry resting-rect change from re-snapping
    // back to the anchor, while hasPlayedEntry is only set once the settle *returns*. A resting rect
    // that changes while the entry is still in flight (the common case — the body's real height
    // arriving a frame or two in) therefore re-targets the same growth at the corrected rect and
    // flows on from wherever it is, rather than being cut short into a pop.
    var hasStartedEntry by remember { mutableStateOf(false) }
    var hasPlayedEntry by remember { mutableStateOf(false) }

    // Set once the collapse is committed, never cleared — see GlassSheet's SheetDismissState.
    // Beyond guarding a second dismiss, it stops the resting-rect effect below from yanking the
    // panel back open: content settling its height mid-exit would otherwise re-target restingRect
    // and fight the collapse.
    var isExiting by remember { mutableStateOf(false) }

    LaunchedEffect(restingRect, hasMeasuredOnce, isExiting) {
        if (!hasMeasuredOnce || isExiting) return@LaunchedEffect
        if (hasPlayedEntry) {
            rectState.snapIdle(restingRect)
        } else {
            if (!hasStartedEntry) {
                hasStartedEntry = true
                // Start from the collapsed rect as computed *now* — the one remembered at
                // construction was derived from the placeholder height, and for a centred
                // (anchor-less) open that makes it the wrong point to grow from.
                rectState.snapTo(collapsedRect)
            }
            rectState.settle(restingRect, settleSpec, restAtEnd = true)
            hasPlayedEntry = true
        }
    }

    // The one way out, matching EdgeGlassSheet: collapse to the anchor first, tell the caller last,
    // because the caller's onDismiss is what stops emitting this panel. Remembered so it is a
    // stable pointerInput key — the tap-catcher used to key on the caller's onDismiss, a fresh
    // lambda every caller frame, restarting the detector continuously.
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentCollapsedRect by rememberUpdatedState(collapsedRect)
    val currentExitSpec by rememberUpdatedState(exitSpec)
    val requestDismiss: () -> Unit =
        remember(rectState, scope) {
            {
                if (!isExiting) {
                    isExiting = true
                    scope.launch {
                        rectState.settle(
                            currentCollapsedRect,
                            currentExitSpec,
                            restAtEnd = false,
                        )
                        currentOnDismiss()
                    }
                }
            }
        }

    Box(modifier = modifier.fillMaxSize()) {
        if (isTopmost) {
            // No scrim drawn (task 11) — just an invisible full-size tap target.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .pointerInput(requestDismiss) {
                            detectTapGestures { requestDismiss() }
                        },
            )
        }

        Box(
            modifier =
                Modifier
                    .offset {
                        // The translate half of the morph is placement-time so Haze re-samples the
                        // backdrop under the panel every frame of the morph (see EdgeGlassSheet's
                        // offset comment). The scale half stays in the graphicsLayer below — Haze
                        // samples an axis-aligned rect at the node's *layout* size, so a draw-time
                        // scale compresses a fresh sample rather than shrinking the sampling window;
                        // truly live scaling would need per-frame relayout, which reflows the
                        // content text (rejected — see the content counter-scale).
                        val rect = if (rectState.isIdle) restingRect else rectState.currentRect
                        IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
                    }.width(with(density) { contentWidthPx.toDp() })
                    .heightIn(max = with(density) { maxHeightPx.toDp() })
                    .onSizeChanged {
                        measuredHeightPx = it.height.toFloat().coerceAtLeast(1f)
                        hasMeasuredOnce = true
                    }.graphicsLayer {
                        // The container half of the morph: the glass panel scales between the
                        // anchor's rect and its resting one (translate is handled by the offset
                        // above). At rest this is a plain identity transform, so a resting-rect
                        // change is pure layout.
                        transformOrigin = TransformOrigin(0f, 0f)
                        if (rectState.isIdle) {
                            scaleX = 1f
                            scaleY = 1f
                            alpha = 1f
                        } else {
                            val current = rectState.currentRect
                            scaleX = current.width / restingRect.width.coerceAtLeast(1f)
                            scaleY = current.height / restingRect.height.coerceAtLeast(1f)
                            alpha =
                                if (!hasMeasuredOnce) {
                                    0f
                                } else {
                                    fadeSegment(
                                        revealFraction(current, restingRect, collapsedRect),
                                        0f,
                                        CONTAINER_FADE_END,
                                    )
                                }
                        }
                    }.floatingGlassSurface(hazeState, YattaShapes.dialog)
                    .pointerInput(restingRect, collapsedRect) {
                        var cumulative = Offset.Zero
                        detectDragGestures(
                            onDragStart = { cumulative = Offset.Zero },
                            onDragEnd = {
                                if (rectState.dragProgress > ANCHORED_COMMIT_FRACTION) {
                                    requestDismiss()
                                } else if (!isExiting) {
                                    scope.launch {
                                        rectState.settle(
                                            restingRect,
                                            settleSpec,
                                            restAtEnd = true,
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                if (!isExiting) {
                                    scope.launch {
                                        rectState.settle(
                                            restingRect,
                                            settleSpec,
                                            restAtEnd = true,
                                        )
                                    }
                                }
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            cumulative += dragAmount
                            rectState.seek(
                                cumulative.getDistance() / commitDistancePx,
                                restingRect,
                                collapsedRect,
                            )
                        }
                    },
        ) {
            CompositionLocalProvider(
                LocalContentColor provides GlassContentColor,
                LocalModalDismissRequest provides requestDismiss,
            ) {
                // The content half of the morph. It counter-scales the container's transform, so
                // the text inside is drawn at its true size for the whole animation and the
                // shrinking panel *crops* it (the container clips, one layer out) rather than
                // squashing it — a cover anchor and a wide sheet have nothing like the same aspect
                // ratio, so scaling content with the container distorted every glyph on the way
                // out. Its fade also runs ahead of the container's, so the content is gone before
                // the panel is small enough for the crop to read as damage.
                Box(
                    modifier =
                        Modifier.fillMaxWidth().graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0f)
                            if (rectState.isIdle) {
                                scaleX = 1f
                                scaleY = 1f
                                alpha = 1f
                            } else {
                                val current = rectState.currentRect
                                val containerScaleX =
                                    (
                                        current.width / restingRect.width.coerceAtLeast(1f)
                                    ).coerceAtLeast(0.001f)
                                val containerScaleY =
                                    (
                                        current.height / restingRect.height.coerceAtLeast(1f)
                                    ).coerceAtLeast(0.001f)
                                scaleX =
                                    (1f / containerScaleX).coerceAtMost(MAX_CONTENT_COUNTER_SCALE)
                                scaleY =
                                    (1f / containerScaleY).coerceAtMost(MAX_CONTENT_COUNTER_SCALE)
                                alpha =
                                    fadeSegment(
                                        revealFraction(current, restingRect, collapsedRect),
                                        CONTENT_FADE_START,
                                        CONTENT_FADE_END,
                                    )
                            }
                        },
                ) {
                    SheetSeedGradient(seedColor)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        content()
                    }
                }
            }
        }
    }

    PredictiveBackHandler(enabled = isTopmost) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                rectState.seek(backEvent.progress, restingRect, collapsedRect)
            }
            requestDismiss()
        } catch (_: CancellationException) {
            if (!isExiting) {
                scope.launch {
                    rectState.settle(
                        restingRect,
                        settleSpec,
                        restAtEnd = true,
                    )
                }
            }
        }
    }
}
