package com.jpishimwe.yatta.ui.reader

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor

/**
 * The reader chrome's overflow menu — reading mode, page actions, filters, fit mode. Split out of
 * [ReaderTopBar] (which had grown past the 300-line cap once the filters row landed); this is a
 * pure extraction, no behaviour change.
 *
 * [anchor] is deliberately a lambda rather than a resolved [ModalAnchor]: it is evaluated at press
 * time, and the caller keeps ownership of the `requireGlassModalController()` call so the
 * controller is still reached during [ReaderTopBar]'s composition exactly as before, not only once
 * the menu opens.
 */
@Composable
internal fun ReaderOverflowMenu(
    expanded: Boolean,
    state: ReaderUiState.Loaded,
    anchor: () -> ModalAnchor?,
    onEvent: (ReaderEvent) -> Unit,
    onOpenFilters: (ModalAnchor?) -> Unit,
    onDismiss: () -> Unit,
) {
    val gestureState = LocalReaderGestureState.current

    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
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
                    onDismiss()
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
                    gestureState.showPageActions(state.currentPage, anchor())
                    onDismiss()
                },
            )
            HorizontalDivider()
        }

        DropdownMenuItem(
            text = { Text(stringResource(R.string.reader_filters_open)) },
            onClick = {
                onOpenFilters(anchor())
                onDismiss()
            },
        )
        HorizontalDivider()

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
                    onDismiss()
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
