package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Glass-backed control surface for reader chrome. When [LocalReducedMotion] is true,
 * transitions degrade to a short fade. Backed by Haze backdrop blur (hardware RenderEffect path
 * on SDK 34); swap [useGlass] to false to fall back to a scrim+gradient with no call-site change.
 */
@Composable
fun ReaderControlSurface(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    useGlass: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val glassModifier =
        if (useGlass) {
            modifier.hazeEffect(
                state = hazeState,
                style =
                    HazeStyle(
                        blurRadius = 24.dp,
                        // Kept in step with FloatingGlass's GlassTint — see the note there on why
                        // the tint has to floor luminance rather than just darken.
                        tints = listOf(HazeTint(Color.Black.copy(alpha = 0.72f))),
                        noiseFactor = 0f,
                    ),
            )
        } else {
            modifier
        }
    Box(modifier = glassModifier, content = content)
}

@Composable
fun ReaderTopBar(
    state: ReaderUiState.Loaded,
    hazeState: HazeState,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val slideSpec = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 400f)
    val enterTransition =
        if (reducedMotion) {
            fadeIn(tween(150))
        } else {
            fadeIn(Motion.effects) + slideInVertically(slideSpec) { -it }
        }
    val exitTransition =
        if (reducedMotion) {
            fadeOut(tween(150))
        } else {
            fadeOut(Motion.effects) + slideOutVertically(slideSpec) { -it }
        }

    AnimatedVisibility(
        visible = state.chromeVisible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier.fillMaxWidth(),
    ) {
        TopBarContent(state = state, hazeState = hazeState, onBack = onBack, onEvent = onEvent)
    }
}

/**
 * Four independent floating glass pieces instead of one shared bar: back (circle),
 * series/volume identity (pill, falls back to the numeric page count), direction toggle (pill,
 * hidden in webtoon mode), overflow menu (circle). See
 * `docs/features/floating-glass-chrome/floating-glass-chrome-plan.md`.
 */
@Composable
private fun TopBarContent(
    state: ReaderUiState.Loaded,
    hazeState: HazeState,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val gestureState = LocalReaderGestureState.current
    val numericLabel =
        stringResource(R.string.reader_page_indicator, state.currentPage + 1, state.pageCount)
    val identityLabel = state.seriesVolumeLabel

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingGlassCircle(onClick = onBack, hazeState = hazeState) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
            FloatingGlassPill(hazeState = hazeState) {
                Text(
                    text = identityLabel ?: numericLabel,
                    style = MaterialTheme.typography.labelLarge,
                    modifier =
                        if (identityLabel != null) {
                            // Keep the numeric page position available to TalkBack even though
                            // the visible text is the series/volume identity.
                            Modifier.semantics {
                                contentDescription = "$identityLabel. $numericLabel"
                            }
                        } else {
                            Modifier
                        },
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.readingMode != ReadingMode.WebtoonVertical) {
                FloatingGlassPill(
                    hazeState = hazeState,
                    onClick = {
                        onEvent(
                            ReaderEvent.SetDirection(
                                if (state.direction == ReadingDirection.Ltr) {
                                    ReadingDirection.Rtl
                                } else {
                                    ReadingDirection.Ltr
                                },
                            ),
                        )
                    },
                ) {
                    Text(
                        text =
                            if (state.direction == ReadingDirection.Ltr) {
                                stringResource(R.string.reader_direction_ltr)
                            } else {
                                stringResource(R.string.reader_direction_rtl)
                            },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Box {
                FloatingGlassCircle(onClick = { menuExpanded = true }, hazeState = hazeState) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.reader_menu_more),
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.reader_menu_mode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {},
                        enabled = false,
                    )
                    ReadingMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(readerModeName(mode)) },
                            onClick = {
                                onEvent(ReaderEvent.SetReadingMode(mode))
                                menuExpanded = false
                            },
                            leadingIcon = {
                                if (state.readingMode == mode) {
                                    Text("✓", color = MaterialTheme.colorScheme.primary)
                                }
                            },
                        )
                    }

                    HorizontalDivider()

                    if (gestureState != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.reader_page_actions_open)) },
                            onClick = {
                                gestureState.showPageActions(state.currentPage)
                                menuExpanded = false
                            },
                        )
                        HorizontalDivider()
                    }

                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.reader_menu_fit),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {},
                        enabled = false,
                    )
                    FitMode.entries.forEach { fit ->
                        DropdownMenuItem(
                            text = { Text(readerFitModeName(fit)) },
                            onClick = {
                                onEvent(ReaderEvent.SetFitMode(fit))
                                menuExpanded = false
                            },
                            leadingIcon = {
                                if (state.fitMode == fit) {
                                    Text("✓", color = MaterialTheme.colorScheme.primary)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun readerModeName(mode: ReadingMode): String =
    stringResource(
        when (mode) {
            ReadingMode.Single -> R.string.reader_mode_single
            ReadingMode.Spread -> R.string.reader_mode_spread
            ReadingMode.WebtoonVertical -> R.string.reader_mode_webtoon
            ReadingMode.ContinuousHorizontal -> R.string.reader_mode_horizontal
        },
    )

@Composable
internal fun readerFitModeName(fit: FitMode): String =
    stringResource(
        when (fit) {
            FitMode.Width -> R.string.reader_fit_width
            FitMode.Height -> R.string.reader_fit_height
            FitMode.Screen -> R.string.reader_fit_screen
            FitMode.Smart -> R.string.reader_fit_smart
        },
    )

@Preview
@Composable
private fun ReaderControlSurfacePreview() {
    YattaTheme {
        ReaderControlSurface(
            hazeState = remember { HazeState() },
            useGlass = false,
        ) {
            Text(
                text = "Controls",
                color = Color.White,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview
@Composable
private fun ReaderTopBarPreview() {
    YattaTheme {
        ReaderTopBar(
            state = fakeReaderStateLoaded(),
            hazeState = remember { HazeState() },
            onBack = {},
            onEvent = {},
        )
    }
}
