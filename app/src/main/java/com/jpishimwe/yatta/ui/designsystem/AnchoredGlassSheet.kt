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

/**
 * Rect-typed analogue of [GlassSheet]'s `SheetDismissState`: [currentRect] interpolates between a
 * resting rect and a collapsed one (the anchor's own rect, or a small centre stand-in when there is
 * none), reusing [Motion.spatialRect] for every settle — entry, spring-back, commit — while an
 * active drag or predictive-back gesture writes [currentRect] synchronously instead, for the same
 * reason `ReaderGestureState` does: routing every drag delta through the settle animation's mutex
 * can drop accumulation.
 */
private class AnchoredRectState(
    initialRect: Rect,
) {
    var currentRect by mutableStateOf(initialRect)
        private set

    /** 0 = resting, 1 = fully collapsed — only meaningful mid-drag/mid-back-gesture. */
    var dragProgress by mutableFloatStateOf(0f)
        private set

    fun seek(
        fraction: Float,
        restingRect: Rect,
        collapsedRect: Rect,
    ) {
        dragProgress = fraction.coerceIn(0f, 1f)
        currentRect = lerp(restingRect, collapsedRect, dragProgress)
    }

    suspend fun settle(
        target: Rect,
        spec: AnimationSpec<Rect>,
    ) {
        animate(Rect.VectorConverter, currentRect, target, animationSpec = spec) { r, _ ->
            currentRect = r
        }
    }
}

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
 * "collapsed" one, rendered as a top-left-pivoted `graphicsLayer` scale + translate rather than a
 * real relayout — the same growth the plan calls for, without re-measuring content every frame.
 * Alpha rides the same scale (no separate fade timeline to keep in sync).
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
    val commitDistancePx = with(density) { AnchoredDismissDistance.toPx() }

    // The very first restingRect is computed from measuredHeightPx's placeholder guess, not the
    // content's real height — onSizeChanged corrects it moments later. Rather than visibly animate
    // to the guessed rect and then re-settle to the corrected one (the "opens at the wrong size,
    // then resizes" bug), the panel stays invisible (see the graphicsLayer's alpha below) and un-
    // animated until the first real measurement lands, then plays exactly one settle — from the
    // anchor to the now-correct restingRect. A later genuine resize (rotation, async image growing
    // the content) still re-settles in place same as before, since hasMeasuredOnce stays true.
    var hasMeasuredOnce by remember { mutableStateOf(false) }
    LaunchedEffect(restingRect, hasMeasuredOnce) {
        if (hasMeasuredOnce) rectState.settle(restingRect, settleSpec)
    }

    fun commitDismiss() {
        scope.launch {
            rectState.settle(collapsedRect, settleSpec)
            onDismiss()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isTopmost) {
            // No scrim drawn (task 11) — just an invisible full-size tap target.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .pointerInput(onDismiss) {
                            detectTapGestures { commitDismiss() }
                        },
            )
        }

        Box(
            modifier =
                Modifier
                    .offset {
                        IntOffset(
                            restingRect.left.roundToInt(),
                            restingRect.top.roundToInt(),
                        )
                    }.width(with(density) { contentWidthPx.toDp() })
                    .heightIn(max = with(density) { maxHeightPx.toDp() })
                    .onSizeChanged {
                        measuredHeightPx = it.height.toFloat().coerceAtLeast(1f)
                        hasMeasuredOnce = true
                    }.graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        val safeWidth = restingRect.width.coerceAtLeast(1f)
                        val safeHeight = restingRect.height.coerceAtLeast(1f)
                        val current = rectState.currentRect
                        val scaleXValue = current.width / safeWidth
                        val scaleYValue = current.height / safeHeight
                        scaleX = scaleXValue
                        scaleY = scaleYValue
                        translationX = current.left - restingRect.left
                        translationY = current.top - restingRect.top
                        alpha =
                            if (hasMeasuredOnce) {
                                ((scaleXValue + scaleYValue) / 2f).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                    }.floatingGlassSurface(hazeState, YattaShapes.dialog)
                    .pointerInput(restingRect, collapsedRect) {
                        var cumulative = Offset.Zero
                        detectDragGestures(
                            onDragStart = { cumulative = Offset.Zero },
                            onDragEnd = {
                                if (rectState.dragProgress > ANCHORED_COMMIT_FRACTION) {
                                    commitDismiss()
                                } else {
                                    scope.launch { rectState.settle(restingRect, settleSpec) }
                                }
                            },
                            onDragCancel = {
                                scope.launch { rectState.settle(restingRect, settleSpec) }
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
            CompositionLocalProvider(LocalContentColor provides GlassContentColor) {
                Box(modifier = Modifier.fillMaxWidth()) {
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
            rectState.settle(collapsedRect, settleSpec)
            onDismiss()
        } catch (_: CancellationException) {
            scope.launch { rectState.settle(restingRect, settleSpec) }
        }
    }
}
