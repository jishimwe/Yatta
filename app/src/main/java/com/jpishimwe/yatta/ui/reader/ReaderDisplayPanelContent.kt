package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassChoiceChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetGroupLabel
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaSlidingPillToggle
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController

private const val PAGE_ACTIONS_ROW_ANCHOR_KEY = "reader-display-panel-page-actions-row"

/**
 * The testable content behind [ReaderDisplayPanel] — state and events are already hoisted from
 * `ReaderViewModel` by `LoadedReader`, same as `PageActionsSheet`/[PageFilterSection].
 *
 * Sections in order: Reading mode (2×2 chips) → Fit (pill) → Auto-crop row → Filters
 * ([PageFilterSection], folded in from the old standalone `FilterSheet`) → a [SheetTray] with
 * "Page actions…". The scrollable region above the tray is
 * `Modifier.weight(1f, fill = false).verticalScroll(…)`, built directly inside this function's own
 * outer [Column] (the recipe `ComicSheetContent`'s `ComicSheetViewBody` already uses) so
 * `YattaActionSheet`'s `maxHeightFraction` caps the panel instead of pushing it off-screen, and the
 * tray stays pinned below whatever scrolls.
 *
 * [onOpenPageActions] chains the anchor from the "Page actions…" row into `PageActionsSheet` — the
 * only discoverable, keyboard-reachable route to it now that the overflow dropdown is gone.
 */
@Composable
fun ReaderDisplayPanelContent(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val modalController = requireGlassModalController()
    // Closes through the sheet's exit animation — see LocalModalDismissRequest.
    val dismiss = modalDismiss(onDismiss)

    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
        ) {
            val modeGroupLabel = stringResource(R.string.reader_menu_mode)
            SheetGroupLabel(modeGroupLabel)
            ReadingModeChips(
                selected = state.readingMode,
                onSelect = { onEvent(ReaderEvent.SetReadingMode(it)) },
            )
            // Mirrored from the top-bar pill (one event, two surfaces) — that pill stays as the
            // one display control worth a single tap mid-page. Hidden in webtoon exactly as the
            // top bar's own pill already gates itself.
            if (state.readingMode != ReadingMode.WebtoonVertical) {
                val directionOptionName =
                    if (state.direction == ReadingDirection.Ltr) {
                        stringResource(R.string.reader_direction_ltr)
                    } else {
                        stringResource(R.string.reader_direction_rtl)
                    }
                val directionSemantics =
                    stringResource(
                        R.string.reader_toggle_semantics,
                        modeGroupLabel,
                        directionOptionName,
                    )
                YattaSlidingPillToggle(
                    options = listOf(ReadingDirection.Ltr, ReadingDirection.Rtl),
                    selectedOption = state.direction,
                    onOptionSelected = { onEvent(ReaderEvent.SetDirection(it)) },
                    labelProvider = {
                        stringResource(
                            if (it == ReadingDirection.Ltr) {
                                R.string.reader_direction_ltr
                            } else {
                                R.string.reader_direction_rtl
                            },
                        )
                    },
                    modifier =
                        Modifier
                            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                            .semantics { contentDescription = directionSemantics },
                )
            }

            val fitGroupLabel = stringResource(R.string.reader_menu_fit)
            SheetGroupLabel(
                title = fitGroupLabel,
                modifier = Modifier.padding(top = Spacing.lg),
            )
            val fitSemantics =
                stringResource(
                    R.string.reader_toggle_semantics,
                    fitGroupLabel,
                    readerFitModeName(state.fitMode),
                )
            YattaSlidingPillToggle(
                options = FitMode.entries,
                selectedOption = state.fitMode,
                onOptionSelected = { onEvent(ReaderEvent.SetFitMode(it)) },
                labelProvider = { readerFitModeShortName(it) },
                modifier =
                    Modifier
                        .padding(horizontal = Spacing.lg)
                        .semantics { contentDescription = fitSemantics },
            )

            AutoCropRow(
                checked = state.filterSpec.autoCrop,
                onToggle = { onEvent(ReaderEvent.SetFilter(state.filterSpec.copy(autoCrop = it))) },
                modifier = Modifier.padding(top = Spacing.sm),
            )

            SheetGroupLabel(
                title = stringResource(R.string.reader_display_filters_group),
                modifier = Modifier.padding(top = Spacing.lg),
            )
            PageFilterSection(spec = state.filterSpec, onEvent = onEvent)
        }

        SheetTray(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        ) {
            SheetAction(
                icon = YattaIcons.CaretRight,
                label = stringResource(R.string.reader_page_actions_open),
                enabled = true,
                onClick = {
                    onOpenPageActions(modalController.anchorFor(PAGE_ACTIONS_ROW_ANCHOR_KEY))
                    dismiss()
                },
                modifier = Modifier.modalAnchor(PAGE_ACTIONS_ROW_ANCHOR_KEY),
                dense = true,
            )
        }
    }
}

/** Reading mode as a 2×2 selectable-chip group — full labels (they can breathe, unlike the fit
 * pill's four evenly-divided slots; see the plan's "why chips for mode and a pill for fit"). */
@Composable
private fun ReadingModeChips(
    selected: ReadingMode,
    onSelect: (ReadingMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        maxItemsInEachRow = 2,
    ) {
        ReadingMode.entries.forEach { mode ->
            GlassChoiceChip(
                label = readerModeName(mode),
                selected = selected == mode,
                onClick = { onSelect(mode) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Trims the page's white/black scanner margins — a framing decision, not a colour one, so it sits
 * next to Fit rather than inside [PageFilterSection] below. Same [ListItem] recipe that section's
 * own toggle rows use. */
@Composable
private fun AutoCropRow(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
            ),
        headlineContent = { Text(stringResource(R.string.filter_auto_crop)) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                colors =
                    SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
            )
        },
        modifier = modifier.clickable { onToggle(!checked) },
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

/** The fit pill's short face — "Width"/"Height"/"Screen"/"Smart". [YattaSlidingPillToggle] divides
 * its width evenly across four options, so the full [readerFitModeName] strings would overflow a
 * ~320dp panel; the toggle's `contentDescription` (built from `reader_toggle_semantics`) pairs this
 * with the group label so TalkBack still hears the full name. */
@Composable
internal fun readerFitModeShortName(fit: FitMode): String =
    stringResource(
        when (fit) {
            FitMode.Width -> R.string.reader_fit_width_short
            FitMode.Height -> R.string.reader_fit_height_short
            FitMode.Screen -> R.string.reader_fit_screen_short
            FitMode.Smart -> R.string.reader_fit_smart_short
        },
    )
