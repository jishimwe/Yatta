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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

/**
 * Back + series/volume identity + direction toggle + overflow, floating over the page. Reads its
 * backdrop from [LocalHazeState] (provided once by `ReaderScreenContent`) via
 * [FloatingGlassCircle]/[FloatingGlassPill]'s own defaults rather than taking a `hazeState`
 * parameter itself.
 */
@Composable
fun ReaderTopBar(
    state: ReaderUiState.Loaded,
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the Display task panel, anchored to the overflow button — mirrors how
     * `PageActionsSheet` reaches [LoadedReader] via [ReaderGestureState], but the panel has no
     * touch-point entry point, so a direct callback is simpler than a shared gesture-state channel. */
    onOpenDisplay: (ModalAnchor?) -> Unit = {},
    /** Long-press on the direction pill (#32/N7) — opens [LoadedReader]'s confirmation dialog
     * rather than dispatching [ReaderEvent.PromoteDirectionToDefault] directly, since promoting to
     * the app-wide default is a one-way write that deserves a beat to read before it commits. */
    onPromptDirectionDefault: () -> Unit = {},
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
            onBack = onBack,
            onEvent = onEvent,
            onOpenDisplay = onOpenDisplay,
            onPromptDirectionDefault = onPromptDirectionDefault,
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
    onBack: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    onOpenDisplay: (ModalAnchor?) -> Unit,
    onPromptDirectionDefault: () -> Unit = {},
) {
    val overflowAnchorKey = "reader-chrome-overflow-button"
    val numericLabel =
        stringResource(R.string.reader_page_indicator, state.currentPage + 1, state.pageCount)
    val identityLabel = state.seriesVolumeLabel

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = Spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false).padding(end = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingGlassCircle(onClick = onBack) {
                Icon(
                    imageVector = YattaIcons.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
            FloatingGlassPill {
                Text(
                    text = identityLabel ?: numericLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                    onLongClick = onPromptDirectionDefault,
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
                onClick = { onOpenDisplay(ModalAnchor.Live(overflowAnchorKey)) },
                // Modifier.modalAnchor lives on the button itself, not on the panel it opens: the
                // panel's content only composes once open, and this button must already be reporting
                // its bounds before the first tap that would need them.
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
        // LocalHazeState mirrors ReaderScreenContent's own provider — without it the glass falls
        // back to its flat-fill (non-blur) rendering, same as an unset hazeState always has.
        GlassModalHost {
            CompositionLocalProvider(LocalHazeState provides remember { HazeState() }) {
                ReaderTopBar(
                    state = fakeReaderStateLoaded(),
                    onBack = {},
                    onEvent = {},
                )
            }
        }
    }
}
