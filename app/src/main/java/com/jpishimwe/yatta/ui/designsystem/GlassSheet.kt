package com.jpishimwe.yatta.ui.designsystem

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

private val ScrimColor = Color.Black.copy(alpha = 0.5f)
private const val SHEET_COMMIT_FRACTION = 0.35f
private const val SHEET_FLING_VELOCITY = 1200f

/**
 * Progress-driven dismiss state for [EdgeGlassSheet], the same technique as the reader's
 * `ReaderGestureState.exitProgress` (synchronous writes during drag, [animate] only for the
 * release/predictive-back settle) — see that file for why a plain float, not an `Animatable`, is
 * driven from pointer events: routing every drag delta through `Animatable`'s mutex can drop
 * accumulation. Single-direction (down only), so it needs none of that class's grid/dismiss
 * disambiguation.
 */
private class SheetDismissState {
    var progress by mutableFloatStateOf(0f)
        private set

    /**
     * Set once the exit is committed and never cleared — the sheet is on its way out and the only
     * thing left to do is finish the animation. Guards the re-entry an idempotent dismiss needs:
     * a second scrim tap, or an action row firing while a drag release is already settling, must
     * not start a second [commit] racing the first to call `onDismiss`.
     */
    var isExiting by mutableStateOf(false)
        private set

    fun drag(deltaFraction: Float) {
        progress = (progress + deltaFraction).coerceIn(0f, 1f)
    }

    fun seek(value: Float) {
        progress = value.coerceIn(0f, 1f)
    }

    suspend fun springBack(reducedMotion: Boolean) {
        if (isExiting) return
        val spec: AnimationSpec<Float> = if (reducedMotion) tween(150) else spring(stiffness = 300f)
        animate(progress, 0f, animationSpec = spec) { v, _ -> progress = v }
    }

    /**
     * Plays the exit from wherever the sheet currently sits — 0 for a tap or a row, mid-travel for a
     * drag release or a predictive-back commit, so a gesture flows into its settle instead of
     * restarting. The caller's `onDismiss` runs *after* this returns; see [LocalModalDismissRequest].
     */
    suspend fun commit(reducedMotion: Boolean) {
        isExiting = true
        val spec: AnimationSpec<Float> = if (reducedMotion) tween(150) else Motion.spatial
        animate(progress, 1f, animationSpec = spec) { v, _ -> progress = v }
    }
}

/**
 * The bottom-sheet shell — shape, live-glass material, scrim, drag-to-dismiss, predictive back, and
 * IME/nav-bar insets. The primitive [YattaBottomSheet] delegates to (D1/§4a); a caller that wants a
 * bespoke near-full-height surface (the combined comic sheet) can use this directly.
 *
 * Rendered *inside* [GlassModalHost]'s overlay layer — [hazeState] defaults to the installed
 * [GlassModalController]'s shared state, which is only reachable there. Pass `hazeState = null`
 * explicitly (skipping the default) to preview this shell standalone, same escape hatch
 * [floatingGlassSurface] itself offers.
 *
 * [isTopmost] is [GlassModalController]'s stack fix (anchored-modals plan, Stage 1): the scrim and
 * the `PredictiveBackHandler` are only live for the topmost entry, so a dialog opened over this
 * sheet doesn't compound its scrim on top of the dialog's own, and Back resolves to the dialog
 * rather than racing two active handlers.
 *
 * [anchor] is the anchored-modals plan's Stage 3 dispatch: present [AnchoredGlassSheet] instead of
 * the edge-pinned shell whenever there's a real origin to grow from *and* the window is wide enough
 * for a floating panel to make sense (Stage 3 task 10) — a Compact window keeps today's edge sheet,
 * the honest idiom at phone width, regardless of whether the caller reported an anchor.
 */
@Composable
fun GlassSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = requireGlassModalController().hazeState,
    seedColor: Color? = null,
    isTopmost: Boolean = true,
    maxWidth: Dp? = null,
    anchor: ModalAnchor? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowWidthSizeClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    if (anchor != null && windowWidthSizeClass != WindowWidthSizeClass.COMPACT) {
        AnchoredGlassSheet(
            onDismiss = onDismiss,
            modifier = modifier,
            hazeState = hazeState,
            seedColor = seedColor,
            isTopmost = isTopmost,
            anchor = anchor,
            maxWidth = maxWidth,
            content = content,
        )
    } else {
        EdgeGlassSheet(
            onDismiss = onDismiss,
            modifier = modifier,
            hazeState = hazeState,
            seedColor = seedColor,
            isTopmost = isTopmost,
            content = content,
        )
    }
}

/**
 * Today's bottom-anchored shell, unchanged by the anchored-modals plan except for [isTopmost]
 * (Stage 1) — [GlassSheet]'s fallback for a Compact window or a caller with no anchor to report.
 */
@Composable
private fun EdgeGlassSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState?,
    seedColor: Color?,
    isTopmost: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowWidthSizeClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val isExpanded = windowWidthSizeClass == WindowWidthSizeClass.EXPANDED

    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val dismissState = remember { SheetDismissState() }
    var sizePx by remember { mutableFloatStateOf(1f) }
    var entryProgress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val spec: AnimationSpec<Float> = if (reducedMotion) tween(150) else Motion.effects
        animate(0f, 1f, animationSpec = spec) { v, _ -> entryProgress = v }
    }

    // The one way out. Every dismiss path — scrim tap, action row, drag release, predictive back —
    // plays the exit and only then tells the caller, because the caller's onDismiss is what stops
    // emitting this sheet: call it first and there is nothing left on screen to animate. That was
    // the scrim tap's bug (it called onDismiss directly and the sheet vanished in one frame) and
    // every action row's, which reach this through LocalModalDismissRequest below.
    //
    // Remembered rather than rebuilt per recomposition so it is a stable pointerInput key: the
    // scrim used to key on the caller's onDismiss, a fresh lambda every caller frame, which tore
    // down and restarted the gesture detector continuously.
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val requestDismiss: () -> Unit =
        remember(dismissState, scope, reducedMotion) {
            {
                if (!dismissState.isExiting) {
                    scope.launch {
                        dismissState.commit(reducedMotion)
                        currentOnDismiss()
                    }
                }
            }
        }

    val alignment = if (isExpanded) Alignment.CenterEnd else Alignment.BottomCenter
    val padding =
        if (isExpanded) {
            PaddingValues(top = Spacing.lg, bottom = Spacing.lg, end = Spacing.lg)
        } else {
            PaddingValues(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg)
        }
    val widthModifier =
        if (isExpanded) {
            Modifier.widthIn(max = 420.dp).fillMaxWidth().fillMaxHeight()
        } else {
            Modifier.widthIn(max = 620.dp).fillMaxWidth()
        }

    Box(modifier = modifier.fillMaxSize()) {
        if (isTopmost) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(
                                ScrimColor.copy(
                                    alpha =
                                        ScrimColor.alpha * entryProgress *
                                            (1f - dismissState.progress),
                                ),
                            )
                        }.pointerInput(requestDismiss) {
                            detectTapGestures { requestDismiss() }
                        },
            )
        }

        Column(
            modifier =
                Modifier
                    .align(alignment)
                    .then(widthModifier)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(padding)
                    .onSizeChanged {
                        sizePx =
                            (if (isExpanded) it.width else it.height).toFloat().coerceAtLeast(1f)
                    }.offset {
                        // Placement-time, not graphicsLayer translation: Haze only re-samples the
                        // backdrop when a placement pass moves the node (onGloballyPositioned ->
                        // positionOnScreen -> invalidateDraw). A draw-time translation would slide
                        // a frozen blur capture along with the sheet instead of live glass passing
                        // over the content behind it.
                        if (isExpanded) {
                            IntOffset((dismissState.progress * sizePx).roundToInt(), 0)
                        } else {
                            IntOffset(0, (dismissState.progress * sizePx).roundToInt())
                        }
                    }.graphicsLayer {
                        alpha = entryProgress
                    }.floatingGlassSurface(hazeState, RoundedCornerShape(28.dp))
                    .pointerInput(isExpanded, dismissState) {
                        val velocityTracker = VelocityTracker()
                        if (isExpanded) {
                            detectHorizontalDragGestures(
                                onDragStart = { velocityTracker.resetTracking() },
                                onDragEnd = {
                                    val flingRight = velocityTracker.calculateVelocity().x
                                    if (dismissState.progress > SHEET_COMMIT_FRACTION ||
                                        flingRight > SHEET_FLING_VELOCITY
                                    ) {
                                        requestDismiss()
                                    } else {
                                        scope.launch { dismissState.springBack(reducedMotion) }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { dismissState.springBack(reducedMotion) }
                                },
                            ) { change, dragAmount ->
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                change.consume()
                                dismissState.drag(dragAmount / sizePx)
                            }
                        } else {
                            detectVerticalDragGestures(
                                onDragStart = { velocityTracker.resetTracking() },
                                onDragEnd = {
                                    val flingDown = velocityTracker.calculateVelocity().y
                                    if (dismissState.progress > SHEET_COMMIT_FRACTION ||
                                        flingDown > SHEET_FLING_VELOCITY
                                    ) {
                                        requestDismiss()
                                    } else {
                                        scope.launch { dismissState.springBack(reducedMotion) }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { dismissState.springBack(reducedMotion) }
                                },
                            ) { change, dragAmount ->
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                change.consume()
                                dismissState.drag(dragAmount / sizePx)
                            }
                        }
                    },
        ) {
            // Content over glass needs GlassContentColor, not the LocalContentColor a caller's
            // ancestor happens to provide (often black — see FloatingGlassCircle/Pill/Panel, which
            // provide it for the same reason) — otherwise a Text() with no explicit color renders
            // invisible on this dark fill.
            CompositionLocalProvider(
                LocalContentColor provides GlassContentColor,
                LocalModalDismissRequest provides requestDismiss,
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth().then(
                            if (isExpanded) Modifier.fillMaxHeight() else Modifier,
                        ),
                ) {
                    SheetSeedGradient(seedColor)
                    Column(
                        modifier =
                            Modifier.fillMaxWidth().then(
                                if (isExpanded) Modifier.fillMaxHeight() else Modifier,
                            ),
                    ) {
                        DragHandle()
                        content()
                    }
                }
            }
        }
    }

    PredictiveBackHandler(enabled = isTopmost) { progressFlow ->
        try {
            progressFlow.collect { backEvent -> dismissState.seek(backEvent.progress) }
            requestDismiss()
        } catch (_: CancellationException) {
            scope.launch { dismissState.springBack(reducedMotion) }
        }
    }
}

/**
 * The soft seed-colour wash behind a sheet's header, shared by [EdgeGlassSheet] and
 * [AnchoredGlassSheet] — a no-op `Box` when [seedColor] is null.
 */
@Composable
internal fun SheetSeedGradient(seedColor: Color?) {
    if (seedColor != null) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                seedColor.copy(alpha = 0.32f),
                                Color.Transparent,
                            ),
                        ),
                    ),
        )
    }
}

/** The small centered pill Material's own `ModalBottomSheet` drew for free by default. */
@Composable
private fun DragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(top = Spacing.md, bottom = Spacing.xs),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 32.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(GlassMutedColor),
        )
    }
}
