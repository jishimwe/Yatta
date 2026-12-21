package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPanel
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Sizing
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

/**
 * [hazeState] defaults to [LocalHazeState] — the reader screen's own ambient backdrop, provided
 * once by `ReaderScreenContent` and consumed here and by [FloatingGlassPanel] without either of
 * [PageSelector]/[SinglePager] having to thread it through as a parameter.
 */
@Composable
fun PageTracker(
    pageCount: Int,
    currentPage: Int,
    onSeekTo: (Int) -> Unit,
    onExpand: () -> Unit,
    readingMode: ReadingMode,
    direction: ReadingDirection,
    seedColor: Color,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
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
        animationSpec = if (isScrubbing || reducedMotion) snap() else Motion.fast,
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

/** [hazeState] defaults to [LocalHazeState]; see [PageTracker]'s doc. */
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
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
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
                    .padding(horizontal = 18.dp, vertical = Spacing.md),
        ) {
            FloatingGlassPanel(hazeState = hazeState, modifier = Modifier.fillMaxWidth()) {
                if (content != null) {
                    content()
                    // A thin divider between content and slider — the same glass-edge hairline
                    // every other divider on glass uses (#107).
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(Sizing.hairline)
                                .background(GlassBorderColor),
                    )
                }

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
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
                        Spacer(modifier = Modifier.height(Spacing.xs))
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
                .background(seedColor, YattaShapes.button)
                .padding(vertical = 5.dp, horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = pluralStringResource(R.plurals.reader_pages_left, remaining, remaining),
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

/**
 * The dock's one independently tappable control — 44dp, matching the chrome module up top.
 * The caller's `modifier = Modifier.size(Sizing.chrome)` used to be the outermost link in the chain,
 * which fixed [IconButton]'s incoming constraints at 44dp and clobbered its own internal
 * `minimumInteractiveComponentSize()` before it ever ran; `minimumInteractiveComponentSize()`
 * ahead of `.size(Sizing.chrome)` here restores the 48dp touch target while the icon still draws at 44dp
 * (#107).
 */
@Composable
private fun GridButton(onExpand: () -> Unit) {
    IconButton(
        onClick = onExpand,
        modifier = Modifier.minimumInteractiveComponentSize().size(Sizing.chrome),
    ) {
        Icon(
            imageVector = YattaIcons.Grid,
            contentDescription = stringResource(R.string.reader_page_grid_open),
            tint = GlassContentColor,
            modifier = Modifier.size(20.dp),
        )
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
                    .padding(Spacing.lg),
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
