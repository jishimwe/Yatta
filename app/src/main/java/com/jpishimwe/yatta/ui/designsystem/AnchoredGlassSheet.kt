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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

/**
 * The widest an anchored panel's content ever gets, on any window. `internal` rather than private
 * because it is the **only** honest width to pin a settings/panel screenshot golden at — a golden
 * that measures its content against the raw window records a layout the surface never has, which is
 * exactly what `SettingsSheetGoldenTest` was doing before it referenced this.
 */
internal val AnchoredSheetMaxWidth = 620.dp
private val AnchoredSheetMargin = Spacing.lg
private val AnchoredDismissDistance = 140.dp
private const val ANCHORED_SHEET_MAX_HEIGHT_FRACTION = 0.7f
private const val ANCHORED_COMMIT_FRACTION = 0.65f
private const val ANCHORED_COLLAPSE_FRACTION = 0.6f

/**
 * The panel's own container — position and size, before any content-internal (start/end-aware)
 * layout runs inside it. `internal` so a test can assert *placement* (this tag) independently of
 * *content alignment* (which legitimately differs under RTL — Column's default `Alignment.Start`
 * flips a child to the opposite physical edge, correctly, and is not part of what this tag proves).
 */
internal val AnchoredGlassSheetPanelTestTag = "anchored_glass_sheet_panel"

// The two fades the container transform runs on one clock (see [revealFraction]). The container —
// glass fill, border, shadow — is a plain rounded rect that reads fine at any size, so it fades in
// almost immediately and stays up for the whole morph, reaching zero exactly as the panel lands on
// the anchor. The *content* is text: the container crops it rather than squashing it, but a
// half-cropped paragraph still reads as damage, so it only starts arriving once the panel is a
// third of the way open and is gone well before the panel reaches the anchor.
private const val CONTAINER_FADE_END = 0.30f
private const val CONTENT_FADE_START = 0.35f
private const val CONTENT_FADE_END = 0.85f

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
 * window is wide enough (anchored-modals plan, Stage 3). Width is capped at [maxWidth]
 * ([AnchoredSheetMaxWidth] unless a caller asks for narrower — the reader's Display cluster does,
 * because a menu built from the chrome's own floating-glass vocabulary has to be small enough to
 * leave the page visible; at the default it is a wall); height is capped at [ANCHORED_SHEET_MAX_HEIGHT_FRACTION] of the window —
 * a genuine `heightIn(max = …)` constraint, not a forced outer scroll, so content that already
 * manages its own scrolling (a `LazyColumn` search list) isn't handed the double-scrollable crash
 * that an unconditional `Modifier.verticalScroll()` wrapper would cause; content that doesn't scroll
 * is simply clipped to the cap, same as any other over-tall composable.
 *
 * Position comes from [AnchoredPlacement.solve], fed a [ModalAnchor.Live] anchor's bounds resolved
 * fresh from [GlassModalController.anchorFor] on every recomposition — not the value [anchor] held
 * when the caller opened the modal — so a rotation (or anything else that moves the anchored element
 * while this panel is open) is picked up the same way an ordinary layout change would be. Entry,
 * spring-back, and commit all animate [AnchoredRectState.currentRect] with [Motion.spatialRect]
 * between that resting rect and a "collapsed" one. **The whole morph happens in the layout phase** —
 * a placement-time `Modifier.offset {}` for the translate, a measure-time `Modifier.layout {}` for
 * the size — so the glass panel is genuinely its animated size on every frame and Haze samples the
 * backdrop it is actually covering. Nothing here is a draw-time transform except the two alphas.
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
    maxWidth: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val controller = requireGlassModalController()

    // Resolved fresh on every recomposition this panel is open for, not memoized on `anchor` alone —
    // a [ModalAnchor.Live]'s underlying bounds move (most commonly a rotation) while `anchor` itself,
    // a stable key wrapper, does not change at all. Reading the controller's live map here, rather
    // than once when the caller opened the modal, is what lets a moved anchor reach this placement.
    // [ModalAnchor.Fixed] has no live source to track — its bounds are frozen at construction.
    val boundsInWindow: Rect? =
        when (anchor) {
            is ModalAnchor.Fixed -> anchor.boundsInWindow
            is ModalAnchor.Live -> controller.anchorFor(anchor.key)
        }

    val windowSizePx = LocalWindowInfo.current.containerSize
    val imeBottomPx =
        WindowInsets.ime
            .getBottom(density)
            .toFloat()
            .coerceAtLeast(0f)
    val availableHeightPx = (windowSizePx.height.toFloat() - imeBottomPx).coerceAtLeast(1f)
    val windowSize =
        remember(windowSizePx.width, availableHeightPx) {
            Size(windowSizePx.width.toFloat(), availableHeightPx)
        }
    val marginPx = with(density) { AnchoredSheetMargin.toPx() }
    val maxWidthPx = with(density) { (maxWidth ?: AnchoredSheetMaxWidth).toPx() }
    val contentWidthPx =
        (windowSize.width - 2 * marginPx)
            .coerceAtMost(
                maxWidthPx,
            ).coerceAtLeast(1f)
    val fullMaxHeightPx = windowSizePx.height.toFloat() * ANCHORED_SHEET_MAX_HEIGHT_FRACTION
    val maxHeightPx =
        if (imeBottomPx > 0f) {
            (availableHeightPx - 2 * marginPx).coerceAtMost(fullMaxHeightPx).coerceAtLeast(1f)
        } else {
            fullMaxHeightPx
        }

    // Integer forms of the two, for the constraints the content is measured against. Rounded once
    // here rather than per measure pass so the content's constraints are bit-identical every frame —
    // that identity is what lets Compose skip remeasuring the text while the panel morphs.
    val contentWidthRounded = contentWidthPx.roundToInt().coerceAtLeast(1)
    val maxHeightRounded = maxHeightPx.roundToInt().coerceAtLeast(1)

    var measuredHeightPx by remember {
        mutableFloatStateOf(maxHeightPx.coerceAtMost(with(density) { 220.dp.toPx() }))
    }
    val contentSize =
        remember(contentWidthPx, measuredHeightPx) { Size(contentWidthPx, measuredHeightPx) }

    val placement =
        remember(boundsInWindow, contentSize, windowSize, marginPx) {
            AnchoredPlacement.solve(boundsInWindow, contentSize, windowSize, marginPx)
        }
    val restingRect = placement.rect
    val collapsedRect =
        remember(boundsInWindow, restingRect, placement.centered) {
            if (placement.centered) {
                val center = restingRect.center
                val w = restingRect.width * ANCHORED_COLLAPSE_FRACTION
                val h = restingRect.height * ANCHORED_COLLAPSE_FRACTION
                Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f)
            } else {
                // Reached only when `!placement.centered`, which AnchoredPlacement.solve returns
                // only for a non-null, on-window boundsInWindow — see its `anchor == null ||
                // !anchor.overlaps(windowRect)` guard.
                boundsInWindow!!
            }
        }

    val rectState = remember { AnchoredRectState(initialRect = collapsedRect) }
    val settleSpec: AnimationSpec<Rect> = if (reducedMotion) tween(150) else Motion.spatialRect
    val exitSpec: AnimationSpec<Rect> = if (reducedMotion) tween(150) else Motion.exitRect
    val commitDistancePx = with(density) { AnchoredDismissDistance.toPx() }
    // Deliberately not keyed on reducedMotion: toggling Reduce motion inside Settings while the
    // sheet is already open must not flash its alpha back to 0.
    var reducedMotionAlpha by remember { mutableFloatStateOf(if (reducedMotion) 0f else 1f) }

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
        } else if (reducedMotion) {
            hasStartedEntry = true
            rectState.snapIdle(restingRect)
            animate(
                initialValue = reducedMotionAlpha,
                targetValue = 1f,
                animationSpec = tween(150),
            ) { value, _ -> reducedMotionAlpha = value }
            hasPlayedEntry = true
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
    val currentReducedMotion by rememberUpdatedState(reducedMotion)
    val requestDismiss: () -> Unit =
        remember(rectState, scope) {
            {
                if (!isExiting) {
                    isExiting = true
                    scope.launch {
                        if (currentReducedMotion) {
                            animate(
                                initialValue = reducedMotionAlpha,
                                targetValue = 0f,
                                animationSpec = tween(150),
                            ) { value, _ -> reducedMotionAlpha = value }
                        } else {
                            rectState.settle(
                                currentCollapsedRect,
                                currentExitSpec,
                                restAtEnd = false,
                            )
                        }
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
                    // This Box's own placement within the outer, window-filling Box is *also*
                    // direction-sensitive by default: an un-`align()`ed child there is positioned
                    // by Box's default `contentAlignment` (Alignment.TopStart), and `BiasAlignment`
                    // resolves `Start` against `layoutDirection` — under RTL it places the child
                    // flush to the *right* edge, not the left, the same absolute-vs-relative
                    // confusion `absoluteOffset` below exists to avoid. `AbsoluteAlignment.TopLeft`
                    // is `BiasAbsoluteAlignment`, which (per its own KDoc) "will not be mirrored in
                    // Rtl context" — pinning this Box to (0, 0) unconditionally, so the
                    // `absoluteOffset` translate below is the *only* thing that moves it.
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset {
                        // Translate is placement-time so Haze re-samples the backdrop under the
                        // panel every frame of the morph (see EdgeGlassSheet's offset comment).
                        // Must be the *absolute* variant, not the layout-direction-aware `offset {}`:
                        // `rect` comes from AnchoredPlacement.solve, which already works in absolute
                        // window-space coordinates (matching the boundsInWindow anchors it's given,
                        // which are themselves already RTL-correct — an anchor's own `left` legitimately
                        // becomes its mirrored position once the surrounding layout mirrors). The
                        // rtl-aware `offset {}` would place via `placeRelative`, mirroring that already-
                        // correct absolute value a second time and detaching the panel from its anchor.
                        val rect = if (rectState.isIdle) restingRect else rectState.currentRect
                        IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
                    }.layout { measurable, _ ->
                        // ...and so is the *size*. This was a draw-time `graphicsLayer` scale, and
                        // that is what produced the exit's transparency aberration: Haze samples an
                        // axis-aligned rect at the node's layout size, so a scaled-down node showed
                        // a full-size blur capture squashed into a fraction of the area — a
                        // compressed, misaligned ghost of the screen that no longer matched what was
                        // behind the panel. Sizing the node itself keeps the sampling window honest
                        // at every frame.
                        //
                        // The reason this doesn't reflow text (the objection that kept it a scale):
                        // the content below pins itself with requiredWidth/requiredHeightIn, so the
                        // constraints it receives never change and Compose skips remeasuring the
                        // subtree entirely. Only this one node re-measures per frame; the content is
                        // measured once at resting size and simply *cropped* by the glass surface's
                        // own clip as the panel closes in around it.
                        val rect = if (rectState.isIdle) restingRect else rectState.currentRect
                        val width = rect.width.roundToInt().coerceAtLeast(1)
                        val height = rect.height.roundToInt().coerceAtLeast(1)
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(width, height) { placeable.place(0, 0) }
                    }.graphicsLayer {
                        // All that is left in the draw phase: the container fade. Held at 1 for most
                        // of the morph — a rounded glass rect reads fine at any size — and reaching
                        // 0 exactly as the panel arrives on the anchor.
                        alpha =
                            when {
                                !hasMeasuredOnce -> 0f
                                rectState.isIdle -> reducedMotionAlpha
                                else ->
                                    fadeSegment(
                                        revealFraction(
                                            rectState.currentRect,
                                            restingRect,
                                            collapsedRect,
                                        ),
                                        0f,
                                        CONTAINER_FADE_END,
                                    )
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
                    }.testTag(AnchoredGlassSheetPanelTestTag),
        ) {
            CompositionLocalProvider(
                LocalContentColor provides GlassContentColor,
                LocalModalDismissRequest provides requestDismiss,
            ) {
                // The crop frame. The content is measured at the panel's *resting* size on every
                // frame — constant constraints, so Compose skips remeasuring the text subtree while
                // the container animates around it, which is what makes a layout-phase morph
                // affordable at all. All that changes is the size this node *reports* (the
                // container's current one) and where the content sits inside it.
                //
                // Deliberately not `requiredWidth`/`requiredHeightIn`, which would express the same
                // constraints in one line: those *centre* content that overflows, so the text drifts
                // down and left as the panel closes and the paragraph loses its own left margin
                // mid-word — it reads as damage rather than as occlusion. Pinning the content to the
                // edges this morph holds still (bottom-left when the placement flipped, top-left
                // otherwise, centre when there's no anchor) keeps the text stationary on screen and
                // lets the panel close over it like a shutter.
                Box(
                    modifier =
                        Modifier
                            .layout { measurable, constraints ->
                                val placeable =
                                    measurable.measure(
                                        Constraints(
                                            minWidth = contentWidthRounded,
                                            maxWidth = contentWidthRounded,
                                            maxHeight = maxHeightRounded,
                                        ),
                                    )
                                val frameWidth = constraints.maxWidth
                                val frameHeight = constraints.maxHeight
                                layout(frameWidth, frameHeight) {
                                    val x =
                                        if (placement.centered) {
                                            (frameWidth - placeable.width) / 2
                                        } else {
                                            0
                                        }
                                    val y =
                                        when {
                                            placement.centered ->
                                                (frameHeight - placeable.height) / 2
                                            placement.flippedVertically ->
                                                frameHeight - placeable.height
                                            else -> 0
                                        }
                                    placeable.place(x, y)
                                }
                            }.graphicsLayer {
                                // Runs ahead of the container's fade, so the content is gone before
                                // the panel is small enough for the crop to read as damage.
                                alpha =
                                    if (rectState.isIdle) {
                                        1f
                                    } else {
                                        fadeSegment(
                                            revealFraction(
                                                rectState.currentRect,
                                                restingRect,
                                                collapsedRect,
                                            ),
                                            CONTENT_FADE_START,
                                            CONTENT_FADE_END,
                                        )
                                    }
                            },
                ) {
                    // Sized by the constraints above, so this is the node whose height the resting
                    // rect is derived from: the content's own natural (capped) height, never
                    // whatever size the morph happens to be passing through.
                    Box(
                        modifier =
                            Modifier.fillMaxWidth().onSizeChanged {
                                measuredHeightPx = it.height.toFloat().coerceAtLeast(1f)
                                hasMeasuredOnce = true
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
