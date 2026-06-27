package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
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
                        tints = listOf(HazeTint(Color.Black.copy(alpha = 0.55f))),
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
        ReaderControlSurface(hazeState = hazeState) {
            TopBarContent(state = state, onBack = onBack, onEvent = onEvent)
        }
    }
}

@Composable
fun ReaderBottomBar(
    state: ReaderUiState.Loaded,
    hazeState: HazeState,
    currentPage: Int,
    onSeekTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val slideSpec = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 400f)
    val enterTransition =
        if (reducedMotion) {
            fadeIn(tween(150))
        } else {
            fadeIn(Motion.effects) + slideInVertically(slideSpec) { it }
        }
    val exitTransition =
        if (reducedMotion) {
            fadeOut(tween(150))
        } else {
            fadeOut(Motion.effects) + slideOutVertically(slideSpec) { it }
        }

    AnimatedVisibility(
        visible = state.chromeVisible && state.pageCount > 1,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier.fillMaxWidth(),
    ) {
        ReaderControlSurface(hazeState = hazeState) {
            Slider(
                value = currentPage.toFloat(),
                onValueChange = { onSeekTo(it.toInt()) },
                valueRange = 0f..(state.pageCount - 1).toFloat(),
                steps = (state.pageCount - 2).coerceAtLeast(0),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBarContent(
    state: ReaderUiState.Loaded,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val gestureState = LocalReaderGestureState.current

    TopAppBar(
        title = {
            Text(
                text =
                    stringResource(
                        R.string.reader_page_indicator,
                        state.currentPage + 1,
                        state.pageCount,
                    ),
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
        },
        actions = {
            if (state.readingMode != ReadingMode.WebtoonVertical) {
                TextButton(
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
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.reader_menu_more),
                        tint = Color.White,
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
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = Color.White,
                navigationIconContentColor = Color.White,
                actionIconContentColor = Color.White,
            ),
        modifier = Modifier.statusBarsPadding(),
    )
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

@Preview
@Composable
private fun ReaderBottomBarPreview() {
    YattaTheme {
        ReaderBottomBar(
            state = fakeReaderStateLoaded(),
            hazeState = remember { HazeState() },
            currentPage = 4,
            onSeekTo = {},
        )
    }
}
