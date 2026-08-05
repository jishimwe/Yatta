package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

@Composable
fun ReaderTopBar(
    state: ReaderUiState.Loaded,
    hazeState: HazeState,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** Whether the [ReaderDisplayCluster] is unfolded beneath this bar. Owned by `LoadedReader`
     * rather than here, because the flag has to join that composable's chrome-auto-hide and
     * predictive-back guard lists. */
    displayExpanded: Boolean = false,
    onToggleDisplay: () -> Unit = {},
    onOpenFilters: (ModalAnchor?) -> Unit = {},
    onOpenPageActions: (ModalAnchor?) -> Unit = {},
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    val reducedMotion = LocalReducedMotion.current
    val enterTransition =
        if (reducedMotion) {
            fadeIn(tween(150))
        } else {
            fadeIn(Motion.effects) + slideInVertically(Motion.spatialIntOffset) { -it }
        }
    val exitTransition =
        if (reducedMotion) {
            fadeOut(tween(150))
        } else {
            fadeOut(Motion.effects) + slideOutVertically(Motion.spatialIntOffset) { -it }
        }

    AnimatedVisibility(
        visible = state.chromeVisible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier.fillMaxWidth(),
    ) {
        TopBarContent(
            state = state,
            hazeState = hazeState,
            onBack = onBack,
            onEvent = onEvent,
            displayExpanded = displayExpanded,
            onToggleDisplay = onToggleDisplay,
            onOpenFilters = onOpenFilters,
            onOpenPageActions = onOpenPageActions,
            seedColor = seedColor,
        )
    }
}

/**
 * Four independent floating glass pieces instead of one shared bar: back (circle),
 * series/volume identity (pill, falls back to the numeric page count), direction toggle (pill,
 * hidden in webtoon mode), display toggle (circle). See
 * `docs/features/floating-glass-chrome/floating-glass-chrome-plan.md`.
 *
 * The display controls are not a separate surface — they are *this bar, continued*: pressing ⋮
 * unfolds [ReaderDisplayCluster] below this row on the same gutter and gap, and the ⋮ becomes a ✕
 * so the way out is where the way in was. See that file for why a menu was the wrong frame.
 */
@Composable
private fun TopBarContent(
    state: ReaderUiState.Loaded,
    hazeState: HazeState,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    displayExpanded: Boolean,
    onToggleDisplay: () -> Unit,
    onOpenFilters: (ModalAnchor?) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    seedColor: Color,
) {
    val numericLabel =
        stringResource(R.string.reader_page_indicator, state.currentPage + 1, state.pageCount)
    val identityLabel = state.seriesVolumeLabel

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingGlassCircle(onClick = onBack, hazeState = hazeState) {
                    Icon(
                        imageVector = YattaIcons.ArrowBack,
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
                // Direction stays here and is *not* mirrored into the cluster below. It is the one
                // display control worth a single tap mid-page, and once the cluster is the same bar
                // continued, a second copy three shapes away is just duplication.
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

                // Open and close are the same control, so the cluster never needs a header ✕ —
                // which was a third of the surface this replaces.
                FloatingGlassCircle(onClick = onToggleDisplay, hazeState = hazeState) {
                    Icon(
                        imageVector =
                            if (displayExpanded) YattaIcons.Close else YattaIcons.MoreVert,
                        contentDescription =
                            stringResource(
                                if (displayExpanded) {
                                    R.string.reader_display_close
                                } else {
                                    R.string.reader_display_open
                                },
                            ),
                    )
                }
            }
        }

        ReaderDisplayCluster(
            visible = displayExpanded,
            state = state,
            onEvent = onEvent,
            onOpenFilters = onOpenFilters,
            onOpenPageActions = onOpenPageActions,
            hazeState = hazeState,
            seedColor = seedColor,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Preview
@Composable
private fun ReaderTopBarPreview() {
    YattaTheme {
        // ReaderTopBar reaches requireGlassModalController() during composition — the display
        // cluster resolves it before its own AnimatedVisibility, so it is required whether or not
        // the cluster is unfolded. The preview must therefore mirror the real composition root
        // (YattaNavHost) by wrapping in GlassModalHost, or it throws instead of rendering.
        GlassModalHost {
            ReaderTopBar(
                state = fakeReaderStateLoaded(),
                hazeState = remember { HazeState() },
                onBack = {},
                onEvent = {},
            )
        }
    }
}

/** The bar with its display controls unfolded — the state that replaces the old Display panel. */
@Preview(heightDp = 260)
@Composable
private fun ReaderTopBarDisplayExpandedPreview() {
    YattaTheme {
        GlassModalHost {
            ReaderTopBar(
                state = fakeReaderStateLoaded(),
                hazeState = remember { HazeState() },
                onBack = {},
                onEvent = {},
                displayExpanded = true,
                seedColor = Color(0xFFC49BE0),
            )
        }
    }
}
