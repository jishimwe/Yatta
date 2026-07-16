package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPanel
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

@Composable
fun PageTracker(
    pageCount: Int,
    currentPage: Int,
    onSeekTo: (Int) -> Unit,
    onExpand: () -> Unit,
    readingMode: ReadingMode,
    direction: ReadingDirection,
    seedColor: Color,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit)? = null,
) {
    val reducedMotion = LocalReducedMotion.current
    val lastIndex = (pageCount - 1).coerceAtLeast(1)

    // Local state for tracking scrubbing/dragging
    var isScrubbing by remember { mutableStateOf(false) }
    val gestureState = LocalReaderGestureState.current
    LaunchedEffect(isScrubbing) {
        gestureState?.isScrubbing = isScrubbing
    }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var scrubPage by remember { mutableIntStateOf(0) }

    // Page release commit hand-off hold
    var committedHoldPage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(currentPage) {
        if (committedHoldPage != null && currentPage == committedHoldPage) {
            committedHoldPage = null
        }
    }

    val displayPage =
        when {
            isScrubbing -> scrubPage
            committedHoldPage != null -> committedHoldPage!!
            else -> currentPage
        }

    val currentFraction =
        when {
            isScrubbing -> scrubFraction
            committedHoldPage != null -> committedHoldPage!!.toFloat() / lastIndex
            else -> currentPage.toFloat() / lastIndex
        }

    val animatedFraction by animateFloatAsState(
        targetValue = currentFraction,
        animationSpec =
            if (isScrubbing) {
                androidx.compose.animation.core
                    .snap()
            } else {
                tween(
                    durationMillis = if (reducedMotion) 0 else 120,
                    easing = FastOutSlowInEasing,
                )
            },
        label = "page_tracker_fraction",
    )

    PageTrackerContent(
        pageCount = pageCount,
        displayPage = displayPage + 1, // 1-based page for UI presentation
        animatedFraction = animatedFraction,
        isScrubbing = isScrubbing,
        onScrubStateChange = { scrubbing, fraction, page ->
            isScrubbing = scrubbing
            if (scrubbing) {
                scrubFraction = fraction
                scrubPage = page
                committedHoldPage = null
            } else {
                committedHoldPage = page
                onSeekTo(page)
            }
        },
        onExpand = onExpand,
        readingMode = readingMode,
        direction = direction,
        seedColor = seedColor,
        hazeState = hazeState,
        modifier = modifier,
        content = content,
    )
}

@Composable
fun PageTrackerContent(
    pageCount: Int,
    displayPage: Int,
    animatedFraction: Float,
    isScrubbing: Boolean,
    onScrubStateChange: (Boolean, Float, Int) -> Unit,
    onExpand: () -> Unit,
    readingMode: ReadingMode,
    direction: ReadingDirection,
    seedColor: Color,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit)? = null,
) {
    val lastIndex = (pageCount - 1).coerceAtLeast(1)
    val isVertical = readingMode == ReadingMode.WebtoonVertical

    Box(modifier = modifier.fillMaxSize()) {
        // 1. The page dock — one floating panel holding the rail and the rail's own readouts.
        // Inset to the same 18dp gutter as the top chrome so its edge lines up with the back
        // circle above it, and floated clear of the gesture bar rather than wrapping it.
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            FloatingGlassPanel(hazeState = hazeState, modifier = Modifier.fillMaxWidth()) {
                if (content != null) {
                    content()
                    // A thin divider between content and slider
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.1f)),
                    )
                }

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Numerals Row
                    NumeralsRow(
                        currentPage = displayPage,
                        pageCount = pageCount,
                        direction = direction,
                        seedColor = seedColor,
                        onExpand = onExpand,
                    )

                    if (!isVertical) {
                        Spacer(modifier = Modifier.height(4.dp))
                        // Horizontal track
                        HorizontalTrack(
                            animatedFraction = animatedFraction,
                            isScrubbing = isScrubbing,
                            lastIndex = lastIndex,
                            direction = direction,
                            seedColor = seedColor,
                            onScrubStateChange = onScrubStateChange,
                            displayPage = displayPage,
                            pageCount = pageCount,
                            readingMode = readingMode,
                        )
                    }
                }
            }
        }

        // 2. Vertical track (Webtoon mode only)
        if (isVertical) {
            VerticalTrack(
                animatedFraction = animatedFraction,
                isScrubbing = isScrubbing,
                lastIndex = lastIndex,
                direction = direction,
                seedColor = seedColor,
                onScrubStateChange = onScrubStateChange,
                displayPage = displayPage,
                pageCount = pageCount,
                modifier =
                    Modifier
                        .align(
                            if (direction ==
                                ReadingDirection.Rtl
                            ) {
                                Alignment.CenterStart
                            } else {
                                Alignment.CenterEnd
                            },
                        ),
            )
        }
    }
}

@Composable
private fun NumeralsRow(
    currentPage: Int,
    pageCount: Int,
    direction: ReadingDirection,
    seedColor: Color,
    onExpand: () -> Unit,
) {
    val isRtl = direction == ReadingDirection.Rtl
    val remaining = (pageCount - currentPage).coerceAtLeast(0)

    // Grid button sits between the two readouts, so the row reads position -> jump -> remaining
    // in reading order. The two readouts are near enough in width that SpaceBetween lands it
    // within a couple of dp of the dock's centre without pinning it there.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isRtl) {
            // Remaining-count leads on the left in RTL; numerals land under the reading hand
            LeftCountPill(remaining = remaining, seedColor = seedColor)
            GridButton(onExpand = onExpand)
            NumeralsGroup(currentPage = currentPage, pageCount = pageCount)
        } else {
            NumeralsGroup(currentPage = currentPage, pageCount = pageCount)
            GridButton(onExpand = onExpand)
            LeftCountPill(remaining = remaining, seedColor = seedColor)
        }
    }
}

@Composable
private fun NumeralsGroup(
    currentPage: Int,
    pageCount: Int,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = "$currentPage",
            style =
                MaterialTheme.typography.titleLarge.copy(
                    fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    fontFeatureSettings = "tnum",
                ),
            color = GlassContentColor,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = stringResource(R.string.reader_page_slash_total, pageCount),
            style =
                MaterialTheme.typography.bodySmall.copy(
                    fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    fontFeatureSettings = "tnum",
                ),
            color = GlassMutedColor,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/**
 * "X left" pill. Solid seed, not a 12% wash: a wash of the seed is indistinguishable from the
 * glass beneath it on a bright page. Black ink is safe on any seed because the reader passes its
 * seed through `clampSeed`, whose guarantee is >= 4.5:1 against black.
 */
@Composable
private fun LeftCountPill(
    remaining: Int,
    seedColor: Color,
) {
    Box(
        modifier =
            Modifier
                .background(seedColor, RoundedCornerShape(999.dp))
                .padding(vertical = 5.dp, horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.reader_pages_left, remaining),
            style =
                MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HankenGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                ),
            color = Color.Black,
        )
    }
}

/** The dock's one independently tappable control — 44dp, matching the chrome module up top. */
@Composable
private fun GridButton(onExpand: () -> Unit) {
    IconButton(
        onClick = onExpand,
        modifier = Modifier.size(44.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.GridView,
            contentDescription = stringResource(R.string.reader_page_grid_open),
            tint = GlassContentColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun HorizontalTrack(
    animatedFraction: Float,
    isScrubbing: Boolean,
    lastIndex: Int,
    direction: ReadingDirection,
    seedColor: Color,
    onScrubStateChange: (Boolean, Float, Int) -> Unit,
    displayPage: Int,
    pageCount: Int,
    readingMode: ReadingMode,
) {
    val reducedMotion = LocalReducedMotion.current
    var trackWidth by remember { mutableFloatStateOf(0f) }
    var cardWidthPx by remember { mutableFloatStateOf(0f) }

    val isRtl = direction == ReadingDirection.Rtl

    val fillHeight by animateDpAsState(
        targetValue = if (isScrubbing) 3.dp else 2.dp,
        animationSpec =
            tween(
                durationMillis = if (reducedMotion) 0 else 120,
                easing = FastOutSlowInEasing,
            ),
        label = "horizontal_track_fill_height",
    )

    val cardAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec =
            tween(
                durationMillis = if (reducedMotion) 0 else 120,
                easing = FastOutSlowInEasing,
            ),
        label = "horizontal_track_card_alpha",
    )

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onGloballyPositioned { coordinates ->
                    trackWidth = coordinates.size.width.toFloat()
                }.pointerInput(direction, lastIndex, readingMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onScrubStateChange(true, 0f, 0)

                        fun updatePosition(positionX: Float) {
                            val fraction = (positionX / size.width).coerceIn(0f, 1f)
                            val targetFraction = if (isRtl) 1f - fraction else fraction
                            val targetPage =
                                (targetFraction * lastIndex).roundToInt().coerceIn(
                                    0,
                                    lastIndex,
                                )
                            val snappedFraction =
                                if (readingMode == ReadingMode.Single ||
                                    readingMode == ReadingMode.Spread
                                ) {
                                    targetPage.toFloat() / lastIndex
                                } else {
                                    targetFraction
                                }
                            onScrubStateChange(true, snappedFraction, targetPage)
                        }

                        updatePosition(down.position.x)
                        down.consume()

                        var lastX = down.position.x
                        while (true) {
                            val event = awaitPointerEvent()
                            val anyDown = event.changes.any { it.pressed }
                            if (!anyDown) break
                            val pointer =
                                event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.first()
                            lastX = pointer.position.x
                            updatePosition(lastX)
                            pointer.consume()
                        }

                        val finalFraction =
                            if (isRtl) {
                                1f - (lastX / size.width)
                            } else {
                                lastX /
                                    size.width
                            }
                        val finalPage =
                            (
                                finalFraction.coerceIn(
                                    0f,
                                    1f,
                                ) * lastIndex
                            ).roundToInt().coerceIn(0, lastIndex)
                        val finalSnappedFraction =
                            if (readingMode == ReadingMode.Single ||
                                readingMode == ReadingMode.Spread
                            ) {
                                finalPage.toFloat() / lastIndex
                            } else {
                                finalFraction.coerceIn(0f, 1f)
                            }
                        onScrubStateChange(false, finalSnappedFraction, finalPage)
                    }
                },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Base rail — 42% carries 3:1 against the floored glass; 14% did not survive a white page.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.42f)),
        )

        // Fill rail (cover-seeded)
        val fillWidthFraction = animatedFraction
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(fillWidthFraction)
                    .height(fillHeight)
                    .align(if (isRtl) Alignment.CenterEnd else Alignment.CenterStart)
                    .background(seedColor),
        )

        // Playhead (14dp circle)
        val playheadOffset =
            if (isRtl) {
                trackWidth * (1f - animatedFraction)
            } else {
                trackWidth * animatedFraction
            }
        Box(
            modifier =
                Modifier
                    .graphicsLayer {
                        translationX = playheadOffset - 7.dp.toPx()
                    }.size(14.dp)
                    .background(seedColor, RoundedCornerShape(50))
                    .border(2.5.dp, Color.Black, RoundedCornerShape(50)),
        )

        // Page-number card rising 30dp above
        if (isScrubbing || cardAlpha > 0f) {
            val cardXOffset =
                if (isRtl) {
                    trackWidth * (1f - animatedFraction)
                } else {
                    trackWidth * animatedFraction
                }
            ScrubCard(
                page = displayPage,
                totalPages = pageCount,
                modifier =
                    Modifier
                        .graphicsLayer {
                            alpha = cardAlpha
                            translationX = cardXOffset - (cardWidthPx / 2f)
                            translationY = -68.dp.toPx()
                        }.onGloballyPositioned { coords ->
                            cardWidthPx = coords.size.width.toFloat()
                        },
            )
        }
    }
}

@Composable
private fun VerticalTrack(
    animatedFraction: Float,
    isScrubbing: Boolean,
    lastIndex: Int,
    direction: ReadingDirection,
    seedColor: Color,
    onScrubStateChange: (Boolean, Float, Int) -> Unit,
    displayPage: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    var trackHeight by remember { mutableFloatStateOf(0f) }
    var cardHeightPx by remember { mutableFloatStateOf(0f) }

    val isRtl = direction == ReadingDirection.Rtl

    val fillWidth by animateDpAsState(
        targetValue = if (isScrubbing) 3.dp else 2.dp,
        animationSpec =
            tween(
                durationMillis = if (reducedMotion) 0 else 120,
                easing = FastOutSlowInEasing,
            ),
        label = "vertical_track_fill_width",
    )

    val cardAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec =
            tween(
                durationMillis = if (reducedMotion) 0 else 120,
                easing = FastOutSlowInEasing,
            ),
        label = "vertical_track_card_alpha",
    )

    Box(
        modifier =
            modifier
                .width(48.dp)
                .height(280.dp)
                .padding(horizontal = 16.dp)
                .onGloballyPositioned { coordinates ->
                    trackHeight = coordinates.size.height.toFloat()
                }.pointerInput(lastIndex) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onScrubStateChange(true, 0f, 0)

                        fun updatePosition(positionY: Float) {
                            val fraction = (positionY / size.height).coerceIn(0f, 1f)
                            val targetPage =
                                (fraction * lastIndex).roundToInt().coerceIn(
                                    0,
                                    lastIndex,
                                )
                            onScrubStateChange(true, fraction, targetPage)
                        }

                        updatePosition(down.position.y)
                        down.consume()

                        var lastY = down.position.y
                        while (true) {
                            val event = awaitPointerEvent()
                            val anyDown = event.changes.any { it.pressed }
                            if (!anyDown) break
                            val pointer =
                                event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.first()
                            lastY = pointer.position.y
                            updatePosition(lastY)
                            pointer.consume()
                        }

                        val finalFraction = (lastY / size.height).coerceIn(0f, 1f)
                        val finalPage =
                            (finalFraction * lastIndex).roundToInt().coerceIn(
                                0,
                                lastIndex,
                            )
                        onScrubStateChange(false, finalFraction, finalPage)
                    }
                },
        contentAlignment = Alignment.TopCenter,
    ) {
        // Base rail — 42% carries 3:1 against the floored glass; 14% did not survive a white page.
        Box(
            modifier =
                Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.42f)),
        )

        // Fill rail (cover-seeded from top)
        val fillHeightFraction = animatedFraction
        Box(
            modifier =
                Modifier
                    .width(fillWidth)
                    .fillMaxHeight(fillHeightFraction)
                    .align(Alignment.TopCenter)
                    .background(seedColor),
        )

        // Playhead (14dp circle)
        val playheadOffset = trackHeight * animatedFraction
        Box(
            modifier =
                Modifier
                    .graphicsLayer {
                        translationY = playheadOffset - 7.dp.toPx()
                    }.size(14.dp)
                    .background(seedColor, RoundedCornerShape(50))
                    .border(2.5.dp, Color.Black, RoundedCornerShape(50)),
        )

        // Page-number card showing to the side
        if (isScrubbing || cardAlpha > 0f) {
            val cardYOffset = trackHeight * animatedFraction
            ScrubCard(
                page = displayPage,
                totalPages = pageCount,
                modifier =
                    Modifier
                        .graphicsLayer {
                            alpha = cardAlpha
                            translationX =
                                if (isRtl) {
                                    32.dp.toPx()
                                } else {
                                    -132.dp.toPx()
                                }
                            translationY = cardYOffset - (cardHeightPx / 2f)
                        }.onGloballyPositioned { coords ->
                            cardHeightPx = coords.size.height.toFloat()
                        },
            )
        }
    }
}

@Composable
private fun ScrubCard(
    page: Int,
    totalPages: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(12.dp),
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.6f),
                    spotColor = Color.Black.copy(alpha = 0.6f),
                ).background(Color(0xFF16171B), RoundedCornerShape(12.dp))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                .padding(vertical = 7.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "$page",
                style =
                    MaterialTheme.typography.titleLarge.copy(
                        fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        fontFeatureSettings = "tnum",
                    ),
                color = Color.White,
            )
            Text(
                text = stringResource(R.string.reader_page_of_total, totalPages),
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = HankenGrotesk,
                        fontWeight = FontWeight.Normal,
                        fontSize = 10.sp,
                    ),
                color = Color(0xFF6B7079),
            )
        }
    }
}

@Preview
@Composable
private fun PageTrackerHorizontalPreview() {
    YattaTheme {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(16.dp),
        ) {
            PageTracker(
                pageCount = 533,
                currentPage = 356,
                onSeekTo = {},
                onExpand = {},
                readingMode = ReadingMode.Single,
                direction = ReadingDirection.Ltr,
                seedColor = Color(0xFFC49BE0),
                hazeState = remember { HazeState() },
            )
        }
    }
}
