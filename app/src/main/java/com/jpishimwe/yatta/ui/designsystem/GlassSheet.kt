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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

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

    fun drag(deltaFraction: Float) {
        progress = (progress + deltaFraction).coerceIn(0f, 1f)
    }

    fun seek(value: Float) {
        progress = value.coerceIn(0f, 1f)
    }

    suspend fun springBack(reducedMotion: Boolean) {
        val spec: AnimationSpec<Float> = if (reducedMotion) tween(150) else spring(stiffness = 300f)
        animate(progress, 0f, animationSpec = spec) { v, _ -> progress = v }
    }

    suspend fun commit(
        reducedMotion: Boolean,
        onDismiss: () -> Unit,
    ) {
        val spec: AnimationSpec<Float> = if (reducedMotion) tween(150) else Motion.spatial
        animate(progress, 1f, animationSpec = spec) { v, _ -> progress = v }
        onDismiss()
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

    val alignment = if (isExpanded) Alignment.CenterEnd else Alignment.BottomCenter
    val padding =
        if (isExpanded) {
            PaddingValues(top = 16.dp, bottom = 16.dp, end = 16.dp)
        } else {
            PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)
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
                        }.pointerInput(onDismiss) {
                            detectTapGestures { onDismiss() }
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
                    }.graphicsLayer {
                        if (isExpanded) {
                            translationX = dismissState.progress * sizePx
                        } else {
                            translationY = dismissState.progress * sizePx
                        }
                        alpha = entryProgress
                    }.floatingGlassSurface(hazeState, RoundedCornerShape(28.dp))
                    .pointerInput(isExpanded, dismissState) {
                        val velocityTracker = VelocityTracker()
                        if (isExpanded) {
                            detectHorizontalDragGestures(
                                onDragStart = { velocityTracker.resetTracking() },
                                onDragEnd = {
                                    val flingRight = velocityTracker.calculateVelocity().x
                                    scope.launch {
                                        if (dismissState.progress > SHEET_COMMIT_FRACTION ||
                                            flingRight > SHEET_FLING_VELOCITY
                                        ) {
                                            dismissState.commit(reducedMotion, onDismiss)
                                        } else {
                                            dismissState.springBack(reducedMotion)
                                        }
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
                                    scope.launch {
                                        if (dismissState.progress > SHEET_COMMIT_FRACTION ||
                                            flingDown > SHEET_FLING_VELOCITY
                                        ) {
                                            dismissState.commit(reducedMotion, onDismiss)
                                        } else {
                                            dismissState.springBack(reducedMotion)
                                        }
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
            CompositionLocalProvider(LocalContentColor provides GlassContentColor) {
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
            dismissState.commit(reducedMotion, onDismiss)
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
        modifier = modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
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
