package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The shared header for the **task-panel family** — `SettingsSheet`,
 * `MetadataMatchSheetContent`, `MatchDiffSheet`: opened from a control, answering "do this job."
 * Contract (modal-grammar plan §Approach): a task title (sentence case, no seed wash) → an
 * optional 40 dp subject strip ([leading] + [supporting]) when the task is about one object → no
 * imported primary, no `SheetTray` — the panel's own controls carry the emphasis. Extracted
 * (Stage 3) from [YattaActionSheet]'s own private `SheetHeader`, so the two header families no
 * longer keep separate, drifting copies of the same "identity row + close" idea — see
 * [ObjectSheetHeader] for the sibling this deliberately does *not* look like (louder art, a
 * progress line, hand-off/edit glyphs — none of which a task panel has a use for).
 *
 * [onDismiss] backs the trailing close (✕), routed through [modalDismiss] (Stage 1) rather than
 * called directly, so it plays the sheet's exit animation instead of cutting straight to removal.
 */
@Composable
fun TaskPanelHeader(
    title: String,
    onDismiss: () -> Unit,
    closeContentDescription: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val dismiss = modalDismiss(onDismiss)
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = GlassContentColor,
            )
            supporting?.invoke(this)
        }
        SheetIconButton(
            icon = YattaIcons.Close,
            contentDescription = closeContentDescription,
            onClick = dismiss,
        )
    }
}

@Preview
@Composable
private fun TaskPanelHeaderPreview() {
    // No installed GlassModalController needed: modalDismiss() falls back to the raw onDismiss
    // outside a modal — see ModalDismiss.kt.
    YattaTheme {
        Surface(color = Color(0xFF1A1B1F)) {
            Column {
                TaskPanelHeader(
                    title = "Manage libraries",
                    onDismiss = {},
                    closeContentDescription = "Close",
                )
                TaskPanelHeader(
                    title = "Page filters",
                    onDismiss = {},
                    closeContentDescription = "Close",
                    supporting = {
                        Text(
                            text = "Grayscale · Sepia",
                            style = MaterialTheme.typography.bodySmall,
                            color = GlassMutedColor,
                        )
                    },
                )
            }
        }
    }
}
