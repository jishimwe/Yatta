package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * A settings-style fact row: [label] on the left, [supporting] prose beneath it — the same
 * label/value recipe `SettingsStorageSection.kt`'s private `StorageRow` already uses (this is the
 * first caller outside that file, so it's promoted here rather than adding a second private
 * copy — a future pass could fold `StorageRow` onto this, out of scope for this change).
 *
 * Non-interactive by default: no `.clickable`, so a static fact (e.g. the app's version) is never
 * announced to TalkBack as a button. Passing [onClick] makes the whole row tappable for a row that
 * both states a fact *and* opens something (e.g. "Licenses"); [trailingContent] is where that row
 * hangs its disclosure chevron. Deliberately no leading-icon slot, unlike [SheetAction] — every row
 * in a group built from this component must align on the same left edge, interactive or not.
 */
@Composable
fun SheetInfoRow(
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
                supportingColor = GlassMutedColor,
            ),
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = trailingContent,
        modifier =
            if (onClick != null) {
                modifier.clickable(onClick = onClick)
            } else {
                modifier
            },
    )
}

@Preview
@Composable
private fun SheetInfoRowPreview() {
    YattaTheme {
        Column(modifier = Modifier.background(Color(0xFF1A1B1F))) {
            SheetInfoRow(label = "Version", supporting = "1.0.7")
            SheetInfoRow(label = "Licenses", onClick = {})
        }
    }
}
