package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * A destructive action's confirmation, revealed in place rather than behind a second scrim or
 * dialog — [body] first, then a `Cancel`/destructive-confirm pair right-aligned underneath. First
 * built inline and private to `SettingsLibrarySection`'s remove-root row and
 * `SettingsStorageSection`'s clear-cover-thumbnails row (`ManageLibrariesSheet`'s original pattern);
 * pulled out here (#81) so a third destructive action — `SeriesSheet`'s "Mark series unread" —
 * doesn't copy-paste it a third time.
 *
 * Carries no padding, sizing, or entrance/exit animation of its own — every existing call site
 * scrolls or positions itself slightly differently (see [SettingsLibrarySection]'s and
 * [SettingsStorageSection]'s own `AnimatedVisibility` + `onGloballyPositioned` wrappers), so
 * [modifier] is where a caller supplies its own inset and any `onGloballyPositioned` it needs.
 */
@Composable
fun InlineConfirmStrip(
    body: String,
    cancelLabel: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = GlassMutedColor,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.End,
        ) {
            YattaTextButton(
                text = cancelLabel,
                onClick = onCancel,
                contentColor = GlassContentColor,
            )
            YattaTextButton(
                text = confirmLabel,
                onClick = onConfirm,
                contentColor = GlassErrorColor,
            )
        }
    }
}

@Preview
@Composable
private fun InlineConfirmStripPreview() {
    YattaTheme {
        Box(
            modifier =
                Modifier
                    .background(Color(0xFF1A1B1F))
                    .padding(Spacing.lg),
        ) {
            InlineConfirmStrip(
                body =
                    "Mark all 12 issues in this series as unread? " +
                        "Your reading progress will be reset.",
                cancelLabel = "Cancel",
                confirmLabel = "Mark unread",
                onCancel = {},
                onConfirm = {},
            )
        }
    }
}
