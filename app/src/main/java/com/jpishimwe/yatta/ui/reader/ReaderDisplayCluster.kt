package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.GlassSegmentedControl
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTransitions
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

private const val FILTERS_ANCHOR_KEY = "reader-display-filters-button"
private const val PAGE_ACTIONS_ANCHOR_KEY = "reader-display-page-actions-button"

/** The gap between chrome pieces, matching [ReaderTopBar]'s own row spacing — the cluster is the
 * top bar continued downward, so it cannot use a different rhythm. */
private val ChromeGap = 10.dp

/**
 * The reader's display controls — **chrome, not a menu**.
 *
 * Three passes tried to make a small panel of settings look like it belonged in this reader, and
 * each one fixed its stated defect and still read as a settings sheet. The framing was the problem:
 * a menu is a *list of the names of things*, and the reader's chrome is *the things themselves*.
 * Every other control in here wears its own value on its face and costs one tap — the direction
 * pill says `LTR`, the dock says `217/223` and `6 left`. This surface was the only place in the
 * reader you went to a page about settings.
 *
 * So there is no surface. Pressing the top bar's ⋮ unfolds the chrome: the same 44 dp floating
 * glass shapes already on screen, right-aligned under the button that opened them, on the same
 * 18 dp gutter and [ChromeGap] rhythm. No container, no header, no ✕ — the ⋮ itself becomes the
 * way out. Mode and fit are [GlassSegmentedControl]s that name their own selection, so the group
 * labels that made this read as a form are gone rather than restyled.
 *
 * **Reading direction is deliberately absent.** It already has a home three shapes away in
 * [ReaderTopBar]'s own pill; mirroring it into a panel made sense when the panel was a separate
 * place, and is plain duplication once the panel *is* the top bar.
 *
 * Colour and filters stay one level down behind [PageFilterPanel] — eight rarely-used sliders are
 * what made every previous version tall. [seedColor] is the comic's cover seed (§2 puts reader
 * chrome on the seed, not brand orange), already resolved by `LoadedReader` for the page dock.
 */
@Composable
fun ReaderDisplayCluster(
    visible: Boolean,
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    onOpenFilters: (ModalAnchor?) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    // Selected segments and the lit auto-crop circle are fills bearing a glyph and a label, so
    // clampSeedFill + onSeedColor, never clampSeed (§2's two-tier rule).
    val seedFill = clampSeedFill(seedColor)
    val onSeedFill = onSeedColor(seedFill)
    val modalController = requireGlassModalController()

    AnimatedVisibility(
        visible = visible,
        // Unfolds downward out of the ⋮ rather than arriving from nowhere — the same chrome
        // grammar the top bar and dock enter on (§7 rule 1), degrading to a fade under reduced
        // motion for free.
        enter = YattaTransitions.chromeIn { -it },
        exit = YattaTransitions.chromeOut { -it },
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(ChromeGap),
        ) {
            GlassSegmentedControl(
                options = ReadingMode.entries,
                selectedOption = state.readingMode,
                // Default `auto = false` — an explicit pick pins the mode, so the window-driven
                // spread⇄single resolver in `LoadedReader` then leaves it alone.
                onOptionSelected = { onEvent(ReaderEvent.SetReadingMode(it)) },
                groupName = stringResource(R.string.reader_menu_mode),
                iconProvider = { readerModeIcon(it) },
                labelProvider = { readerModeShortName(it) },
                nameProvider = { readerModeName(it) },
                selectedColor = seedFill,
                onSelectedColor = onSeedFill,
                hazeState = hazeState,
            )

            GlassSegmentedControl(
                options = FitMode.entries,
                selectedOption = state.fitMode,
                onOptionSelected = { onEvent(ReaderEvent.SetFitMode(it)) },
                groupName = stringResource(R.string.reader_menu_fit),
                iconProvider = { readerFitModeIcon(it) },
                labelProvider = { readerFitModeShortName(it) },
                nameProvider = { readerFitModeName(it) },
                selectedColor = seedFill,
                onSelectedColor = onSeedFill,
                hazeState = hazeState,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(ChromeGap)) {
                // Auto-crop is a framing decision, not a colour one, so it stays up here beside fit
                // rather than moving down with the filters. As a circle it wears its own state:
                // lit means on, which is the same contract as every other chrome control.
                FloatingGlassCircle(
                    onClick = {
                        onEvent(
                            ReaderEvent.SetFilter(
                                state.filterSpec.copy(autoCrop = !state.filterSpec.autoCrop),
                            ),
                        )
                    },
                    hazeState = hazeState,
                    selected = state.filterSpec.autoCrop,
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                ) {
                    Icon(
                        imageVector = YattaIcons.Crop,
                        contentDescription = stringResource(R.string.filter_auto_crop),
                    )
                }

                // Both of these open a real modal, anchored to their own circle. Unlike the panel
                // this replaces, the cluster is chrome and does not dismiss itself first, so the
                // anchor-before-dismiss ordering trap simply cannot arise here.
                FloatingGlassCircle(
                    onClick = { onOpenFilters(modalController.anchorFor(FILTERS_ANCHOR_KEY)) },
                    hazeState = hazeState,
                    modifier = Modifier.modalAnchor(FILTERS_ANCHOR_KEY),
                ) {
                    Icon(
                        imageVector = YattaIcons.Sliders,
                        contentDescription = stringResource(R.string.reader_filters_title),
                    )
                }

                FloatingGlassCircle(
                    onClick = {
                        onOpenPageActions(modalController.anchorFor(PAGE_ACTIONS_ANCHOR_KEY))
                    },
                    hazeState = hazeState,
                    modifier = Modifier.modalAnchor(PAGE_ACTIONS_ANCHOR_KEY),
                ) {
                    Icon(
                        imageVector = YattaIcons.MoreHoriz,
                        contentDescription = stringResource(R.string.reader_page_actions_open),
                    )
                }
            }
        }
    }
}

@Composable
private fun readerModeIcon(mode: ReadingMode) =
    when (mode) {
        ReadingMode.Single -> YattaIcons.ModeSingle
        ReadingMode.Spread -> YattaIcons.ModeSpread
        ReadingMode.WebtoonVertical -> YattaIcons.ModeWebtoon
        ReadingMode.ContinuousHorizontal -> YattaIcons.ModeContinuous
    }

@Composable
private fun readerFitModeIcon(fit: FitMode) =
    when (fit) {
        FitMode.Width -> YattaIcons.FitWidth
        FitMode.Height -> YattaIcons.FitHeight
        FitMode.Screen -> YattaIcons.FitScreen
        FitMode.Smart -> YattaIcons.FitSmart
    }

@Preview(widthDp = 420, heightDp = 220)
@Composable
private fun ReaderDisplayClusterPreview() {
    YattaTheme {
        // The cluster reaches requireGlassModalController() during composition (its two
        // modalAnchor circles), so the preview mirrors the real composition root the way
        // ReaderTopBarPreview does.
        GlassModalHost {
            Box(
                modifier =
                    Modifier
                        .background(Color(0xFF2B2E36))
                        .padding(18.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                ReaderDisplayCluster(
                    visible = true,
                    state = fakeReaderStateLoaded(),
                    onEvent = {},
                    onOpenFilters = {},
                    onOpenPageActions = {},
                    hazeState = dev.chrisbanes.haze.rememberHazeState(),
                    seedColor = Color(0xFFC49BE0),
                )
            }
        }
    }
}
