package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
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
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

@Composable
fun ReaderTopBar(
    state: ReaderUiState.Loaded,
    hazeState: HazeState,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the Display task panel, anchored to the overflow button — mirrors how
     * `PageActionsSheet` reaches [LoadedReader] via [ReaderGestureState], but the panel has no
     * touch-point entry point, so a direct callback is simpler than a shared gesture-state channel. */
    onOpenDisplay: (ModalAnchor?) -> Unit = {},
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
            onOpenDisplay = onOpenDisplay,
        )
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
    onOpenDisplay: (ModalAnchor?) -> Unit,
) {
    // requireGlassModalController() stays here rather than moving into ReaderDisplayPanel: the
    // panel's content only composes once open, so calling it there would change *when* the
    // controller is required — and Modifier.modalAnchor below needs it during this composition
    // regardless of whether the panel is open.
    val modalController = requireGlassModalController()
    val overflowAnchorKey = "reader-chrome-overflow-button"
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

            FloatingGlassCircle(
                onClick = { onOpenDisplay(modalController.anchorFor(overflowAnchorKey)) },
                hazeState = hazeState,
                modifier = Modifier.modalAnchor(overflowAnchorKey),
            ) {
                Icon(
                    imageVector = YattaIcons.MoreVert,
                    contentDescription = stringResource(R.string.reader_display_open),
                )
            }
        }
    }
}

@Preview
@Composable
private fun ReaderTopBarPreview() {
    YattaTheme {
        // ReaderTopBar reaches requireGlassModalController() during composition (its overflow
        // menu's modalAnchor), so the preview must mirror the real composition root
        // (YattaNavHost) by wrapping in GlassModalHost — otherwise it throws instead of rendering.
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
