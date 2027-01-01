package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.theme.YattaTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val RESISTANCE = 0.4f
private const val OPEN_THRESHOLD_FRACTION = 0.45f
private val PEEK_PANEL_SIZE_DP = 200.dp

/**
 * Which *physical* edge a horizontal peek panel emerges from. Under LTR, Previous is on the left
 * and Next on the right; an RTL pager is reversed (page 0 on the right, the last page on the
 * left), so both swap — the panel must come in from the edge the reader is actually pulling at.
 */
internal fun overpullFromLeftEdge(
    direction: AdjacentDirection,
    isRtl: Boolean,
): Boolean = (direction == AdjacentDirection.Previous) != isRtl

/**
 * A peek panel's translation for [peekOffset] (0 = fully off-screen). Under [reducedMotion] the
 * panel never slides — it fades in place — but the gesture itself still accumulates and commits.
 */
internal fun overpullTranslation(
    direction: AdjacentDirection,
    peekOffset: Float,
    panelSizePx: Float,
    isRtl: Boolean,
    isVertical: Boolean,
    reducedMotion: Boolean,
): Offset {
    if (reducedMotion) return Offset.Zero
    return if (isVertical) {
        val ty =
            when (direction) {
                AdjacentDirection.Previous -> peekOffset - panelSizePx
                AdjacentDirection.Next -> panelSizePx - peekOffset
            }
        Offset(0f, ty)
    } else {
        val fromLeft = overpullFromLeftEdge(direction, isRtl)
        Offset(if (fromLeft) peekOffset - panelSizePx else panelSizePx - peekOffset, 0f)
    }
}

/**
 * Wraps a scrolling [content] and exposes a rubber-band over-pull that reveals a [previousNeighbour]
 * or [nextNeighbour] peek panel at the scroll boundary. A release past [OPEN_THRESHOLD_FRACTION] of
 * the panel fires [onOpen]; below threshold the panel springs back.
 *
 * Uses [NestedScrollConnection.onPreScroll] to capture boundary delta BEFORE the child's internal
 * overscroll effect sees it — so the peek replaces Android's stretch overscroll at the boundary.
 *
 * Only the panel for the direction actually being pulled moves: a mid-series volume has both
 * neighbours, and feeding one shared offset to both slid them in together. Reduce motion swaps the
 * slide for a fade but keeps the gesture working (it used to stop accumulating entirely, so the
 * over-pull could never commit). A haptic tick marks crossing the commit threshold.
 */
@Composable
fun BoundaryOverpull(
    previousNeighbour: NeighbourComic?,
    nextNeighbour: NeighbourComic?,
    isAtStart: Boolean,
    isAtEnd: Boolean,
    onOpen: (AdjacentDirection) -> Unit,
    modifier: Modifier = Modifier,
    isRtl: Boolean = false,
    isVertical: Boolean = false,
    content: @Composable () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val panelSizePx = with(density) { PEEK_PANEL_SIZE_DP.toPx() }
    val openThreshold = panelSizePx * OPEN_THRESHOLD_FRACTION

    val scope = rememberCoroutineScope()
    val peekOffset = remember { Animatable(0f) }
    var activeDirection by remember { mutableStateOf<AdjacentDirection?>(null) }

    // Captured refs — updated by SideEffect so the connection never holds stale values.
    val atStartRef = remember { mutableStateOf(isAtStart) }
    val atEndRef = remember { mutableStateOf(isAtEnd) }
    val prevRef = remember { mutableStateOf(previousNeighbour) }
    val nextRef = remember { mutableStateOf(nextNeighbour) }
    val reducedMotionRef = remember { mutableStateOf(reducedMotion) }
    SideEffect {
        atStartRef.value = isAtStart
        atEndRef.value = isAtEnd
        prevRef.value = previousNeighbour
        nextRef.value = nextNeighbour
        reducedMotionRef.value = reducedMotion
    }

    val connection =
        remember(scope, panelSizePx, openThreshold, isRtl, isVertical, haptic) {
            var peekRaw = 0f
            var peekDirection: AdjacentDirection? = null
            var aboveThreshold = false

            fun accumulate(
                dir: AdjacentDirection,
                axisDelta: Float,
            ) {
                peekDirection = dir
                activeDirection = dir
                peekRaw += abs(axisDelta) * RESISTANCE
                val nowAbove = peekRaw > openThreshold
                if (nowAbove && !aboveThreshold) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                aboveThreshold = nowAbove
                scope.launch { peekOffset.snapTo(peekRaw) }
            }

            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val axisDelta = if (isVertical) available.y else available.x

                    // One mapping, used by both tests below — see [overpullDirection]'s KDoc for
                    // why they must never be derived separately.
                    val towards = overpullDirection(axisDelta, isRtl)

                    // Cancel peek when dragging back
                    val dir = peekDirection
                    if (dir != null && peekRaw > 0f) {
                        val reversing = towards != null && towards != dir
                        if (reversing) {
                            val reduction = minOf(abs(axisDelta) * RESISTANCE, peekRaw)
                            peekRaw -= reduction
                            aboveThreshold = peekRaw > openThreshold
                            scope.launch { peekOffset.snapTo(peekRaw) }
                            if (peekRaw <= 0f) {
                                peekDirection = null
                                activeDirection = null
                            }
                            val consumed =
                                axisDelta * (reduction / (abs(axisDelta) * RESISTANCE + 1e-6f))
                            return if (isVertical) Offset(0f, consumed) else Offset(consumed, 0f)
                        }
                    }

                    // Accumulate at boundary
                    return when {
                        towards == AdjacentDirection.Next &&
                            atEndRef.value &&
                            nextRef.value != null -> {
                            accumulate(AdjacentDirection.Next, axisDelta)
                            available
                        }
                        towards == AdjacentDirection.Previous &&
                            atStartRef.value &&
                            prevRef.value != null -> {
                            accumulate(AdjacentDirection.Previous, axisDelta)
                            available
                        }
                        else -> Offset.Zero
                    }
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity {
                    val dir = peekDirection ?: return Velocity.Zero
                    val shouldOpen = peekRaw > openThreshold
                    peekRaw = 0f
                    peekDirection = null
                    aboveThreshold = false

                    if (shouldOpen) {
                        peekOffset.snapTo(0f)
                        activeDirection = null
                        onOpen(dir)
                    } else {
                        if (reducedMotionRef.value) {
                            peekOffset.snapTo(0f)
                        } else {
                            peekOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 300f))
                        }
                        activeDirection = null
                    }
                    return Velocity.Zero
                }
            }
        }

    Box(modifier = modifier.fillMaxSize().nestedScroll(connection)) {
        content()

        if (previousNeighbour != null) {
            PeekPanel(
                neighbour = previousNeighbour,
                direction = AdjacentDirection.Previous,
                peekOffset =
                    if (activeDirection == AdjacentDirection.Previous) peekOffset.value else 0f,
                panelSizePx = panelSizePx,
                openThreshold = openThreshold,
                isRtl = isRtl,
                isVertical = isVertical,
                reducedMotion = reducedMotion,
            )
        }

        if (nextNeighbour != null) {
            PeekPanel(
                neighbour = nextNeighbour,
                direction = AdjacentDirection.Next,
                peekOffset =
                    if (activeDirection == AdjacentDirection.Next) peekOffset.value else 0f,
                panelSizePx = panelSizePx,
                openThreshold = openThreshold,
                isRtl = isRtl,
                isVertical = isVertical,
                reducedMotion = reducedMotion,
            )
        }
    }
}

@Composable
private fun PeekPanel(
    neighbour: NeighbourComic,
    direction: AdjacentDirection,
    peekOffset: Float,
    panelSizePx: Float,
    openThreshold: Float,
    isRtl: Boolean,
    isVertical: Boolean,
    reducedMotion: Boolean,
) {
    val eyebrow =
        stringResource(
            if (direction == AdjacentDirection.Next) {
                R.string.reader_overpull_next
            } else {
                R.string.reader_overpull_previous
            },
        )

    // Absolute (never mirrored) alignment: translationX below is in physical pixels, so the panel's
    // resting edge must be physical too, whatever the system locale's layout direction is.
    val alignment =
        when {
            isVertical && direction == AdjacentDirection.Previous -> Alignment.TopCenter
            isVertical -> Alignment.BottomCenter
            overpullFromLeftEdge(direction, isRtl) -> AbsoluteAlignment.CenterLeft
            else -> AbsoluteAlignment.CenterRight
        }

    val translation =
        overpullTranslation(direction, peekOffset, panelSizePx, isRtl, isVertical, reducedMotion)
    // Under reduce motion the fade completes at the commit threshold, so the panel is fully
    // visible exactly when a release would open it.
    val fadeSpan = if (reducedMotion) openThreshold else panelSizePx
    val alpha = if (fadeSpan > 0f) (peekOffset / fadeSpan).coerceIn(0f, 1f) else 0f

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = alignment,
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.85f),
            modifier =
                Modifier
                    .then(
                        if (isVertical) {
                            Modifier.fillMaxWidth().wrapContentHeight()
                        } else {
                            Modifier.width(PEEK_PANEL_SIZE_DP).fillMaxHeight()
                        },
                    ).graphicsLayer {
                        this.translationX = translation.x
                        this.translationY = translation.y
                        this.alpha = alpha
                    },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(Spacing.lg),
            ) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
                if (neighbour.coverThumbPath != null) {
                    AsyncImage(
                        model = neighbour.coverThumbPath,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(120.dp, 160.dp).padding(top = Spacing.sm),
                    )
                }
                Text(
                    text = neighbour.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(top = Spacing.sm),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview
@Composable
private fun BoundaryOverpullAtStartPreview() {
    YattaTheme {
        BoundaryOverpull(
            previousNeighbour = null,
            nextNeighbour = fakeNeighbourComic("Next Volume"),
            isAtStart = true,
            isAtEnd = false,
            onOpen = {},
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Page content", color = Color.White)
            }
        }
    }
}

@Preview
@Composable
private fun BoundaryOverpullAtEndPreview() {
    YattaTheme {
        BoundaryOverpull(
            previousNeighbour = fakeNeighbourComic("Previous Volume"),
            nextNeighbour = null,
            isAtStart = false,
            isAtEnd = true,
            onOpen = {},
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Page content", color = Color.White)
            }
        }
    }
}
