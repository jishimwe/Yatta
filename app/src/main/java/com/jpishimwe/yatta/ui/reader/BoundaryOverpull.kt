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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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
 * Wraps a scrolling [content] and exposes a rubber-band over-pull that reveals a [previousNeighbour]
 * or [nextNeighbour] peek panel at the scroll boundary. A release past [OPEN_THRESHOLD_FRACTION] of
 * the panel fires [onOpen]; below threshold the panel springs back.
 *
 * Uses [NestedScrollConnection.onPreScroll] to capture boundary delta BEFORE the child's internal
 * overscroll effect sees it — so the peek replaces Android's stretch overscroll at the boundary.
 *
 * [isAtStart] / [isAtEnd] should be derived from the child's scroll state (e.g.,
 * `pagerState.settledPage == 0`). [isRtl] swaps which edge maps to "next" for RTL pagers.
 * [isVertical] switches the axis for [WebtoonReader].
 */
@Composable
fun BoundaryOverpull(
    previousNeighbour: NeighbourComic?,
    nextNeighbour: NeighbourComic?,
    isAtStart: Boolean,
    isAtEnd: Boolean,
    isRtl: Boolean = false,
    isVertical: Boolean = false,
    onOpen: (AdjacentDirection) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val panelSizePx = with(density) { PEEK_PANEL_SIZE_DP.toPx() }
    val openThreshold = panelSizePx * OPEN_THRESHOLD_FRACTION

    val scope = rememberCoroutineScope()
    val peekOffset = remember { Animatable(0f) }

    // Captured refs — updated by SideEffect so the connection never holds stale values.
    val atStartRef = remember { mutableStateOf(isAtStart) }
    val atEndRef = remember { mutableStateOf(isAtEnd) }
    val prevRef = remember { mutableStateOf(previousNeighbour) }
    val nextRef = remember { mutableStateOf(nextNeighbour) }
    SideEffect {
        atStartRef.value = isAtStart
        atEndRef.value = isAtEnd
        prevRef.value = previousNeighbour
        nextRef.value = nextNeighbour
    }

    val connection =
        remember(scope, panelSizePx, openThreshold, isRtl, isVertical, reducedMotion) {
            var peekRaw = 0f
            var peekDirection: AdjacentDirection? = null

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
                            scope.launch { peekOffset.snapTo(peekRaw) }
                            if (peekRaw <= 0f) peekDirection = null
                            val consumed =
                                axisDelta * (reduction / (abs(axisDelta) * RESISTANCE + 1e-6f))
                            return if (isVertical) Offset(0f, consumed) else Offset(consumed, 0f)
                        }
                    }

                    // Accumulate at boundary
                    val atStart = atStartRef.value
                    val atEnd = atEndRef.value
                    val prev = prevRef.value
                    val next = nextRef.value

                    return when {
                        towards == AdjacentDirection.Next && atEnd && next != null -> {
                            peekDirection = AdjacentDirection.Next
                            if (!reducedMotion) {
                                peekRaw += abs(axisDelta) * RESISTANCE
                                scope.launch { peekOffset.snapTo(peekRaw) }
                            }
                            available
                        }
                        towards == AdjacentDirection.Previous && atStart && prev != null -> {
                            peekDirection = AdjacentDirection.Previous
                            if (!reducedMotion) {
                                peekRaw += abs(axisDelta) * RESISTANCE
                                scope.launch { peekOffset.snapTo(peekRaw) }
                            }
                            available
                        }
                        else -> Offset.Zero
                    }
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity {
                    val dir = peekDirection
                    if (dir == null) return Velocity.Zero

                    if (peekRaw > openThreshold) {
                        peekOffset.snapTo(0f)
                        peekRaw = 0f
                        peekDirection = null
                        onOpen(dir)
                    } else {
                        peekOffset.animateTo(
                            0f,
                            spring(dampingRatio = 0.8f, stiffness = 300f),
                        )
                        peekRaw = 0f
                        peekDirection = null
                    }
                    return Velocity.Zero
                }
            }
        }

    Box(modifier = modifier.fillMaxSize().nestedScroll(connection)) {
        content()

        // Previous peek panel
        if (previousNeighbour != null) {
            PeekPanel(
                neighbour = previousNeighbour,
                direction = AdjacentDirection.Previous,
                peekOffset = peekOffset.value,
                panelSizePx = panelSizePx,
                isVertical = isVertical,
            )
        }

        // Next peek panel
        if (nextNeighbour != null) {
            PeekPanel(
                neighbour = nextNeighbour,
                direction = AdjacentDirection.Next,
                peekOffset = peekOffset.value,
                panelSizePx = panelSizePx,
                isVertical = isVertical,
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
    isVertical: Boolean,
) {
    val eyebrow =
        stringResource(
            if (direction == AdjacentDirection.Next) {
                R.string.reader_overpull_next
            } else {
                R.string.reader_overpull_previous
            },
        )

    val alignment =
        when {
            isVertical && direction == AdjacentDirection.Previous -> Alignment.TopCenter
            isVertical && direction == AdjacentDirection.Next -> Alignment.BottomCenter
            direction == AdjacentDirection.Previous -> Alignment.CenterStart
            else -> Alignment.CenterEnd
        }

    // Panel slides in as peekOffset grows; 0 = fully off-screen.
    val translationX =
        if (!isVertical) {
            when (direction) {
                AdjacentDirection.Previous -> peekOffset - panelSizePx // slides in from left
                AdjacentDirection.Next -> panelSizePx - peekOffset // slides in from right
            }
        } else {
            0f
        }
    val translationY =
        if (isVertical) {
            when (direction) {
                AdjacentDirection.Previous -> peekOffset - panelSizePx // slides in from top
                AdjacentDirection.Next -> panelSizePx - peekOffset // slides in from bottom
            }
        } else {
            0f
        }

    val alpha = (peekOffset / panelSizePx).coerceIn(0f, 1f)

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
                        this.translationX = translationX
                        this.translationY = translationY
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
