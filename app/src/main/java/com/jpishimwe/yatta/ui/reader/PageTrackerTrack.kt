package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Sizing
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import kotlin.math.roundToInt

/**
 * The scrub rail itself: the horizontal rail carried by the page dock, the vertical rail that
 * floats at the screen edge in webtoon mode, and the [ScrubCard] readout both raise while a
 * drag is live. Split out of PageTracker.kt purely for size; the gesture math is unchanged.
 */
@Composable
internal fun HorizontalTrack(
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
        animationSpec = if (reducedMotion) snap() else Motion.fastDp,
        label = "horizontal_track_fill_height",
    )

    val cardAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else Motion.fast,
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
                    .background(seedColor, CircleShape)
                    .border(2.5.dp, Color.Black, CircleShape),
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
                            val maxCardX = (trackWidth - cardWidthPx).coerceAtLeast(0f)
                            translationX =
                                (cardXOffset - (cardWidthPx / 2f)).coerceIn(0f, maxCardX)
                            translationY = -68.dp.toPx()
                        }.onGloballyPositioned { coords ->
                            cardWidthPx = coords.size.width.toFloat()
                        },
            )
        }
    }
}

@Composable
internal fun VerticalTrack(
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
        animationSpec = if (reducedMotion) snap() else Motion.fastDp,
        label = "vertical_track_fill_width",
    )

    val cardAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else Motion.fast,
        label = "vertical_track_card_alpha",
    )

    Box(
        modifier =
            modifier
                .width(48.dp)
                .height(280.dp)
                .padding(horizontal = Spacing.lg)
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
                    .background(seedColor, CircleShape)
                    .border(2.5.dp, Color.Black, CircleShape),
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
                    shape = YattaShapes.card,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.6f),
                    spotColor = Color.Black.copy(alpha = 0.6f),
                ).background(Color(0xFF16171B), YattaShapes.card)
                // Same glass-edge hairline every other floating card border uses (#107); the fill
                // above already matches GlassFlatColor's base hue.
                .border(Sizing.hairline, GlassBorderColor, YattaShapes.card)
                .padding(vertical = 7.dp, horizontal = Spacing.md),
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
