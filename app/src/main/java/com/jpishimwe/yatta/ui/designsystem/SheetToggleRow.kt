package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * A single settings-style toggle row (B2/C3) — the [SheetAction]/[SheetGroupLabel] family's answer
 * to "a `ListItem` with its own `clickable` wrapping a `Switch` with its own `onCheckedChange`": two
 * actionable nodes announced as a Button, its checked state living only in a line of supporting
 * prose. `Modifier.toggleable(role = Role.Switch)` on the whole row plus a display-only `Switch`
 * (`onCheckedChange = null`) merges the two into one node TalkBack announces correctly, per
 * `Switch`'s own KDoc.
 *
 * Named for the family rather than after its one caller (settings) — nothing about the row is
 * settings-specific.
 */
@Composable
fun SheetToggleRow(
    label: String,
    supporting: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
                supportingColor = GlassMutedColor,
            ),
        headlineContent = { Text(label) },
        supportingContent = { Text(supporting) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = GlassMutedColor,
                        uncheckedTrackColor = RecessFill,
                        uncheckedBorderColor = RecessBorder,
                    ),
            )
        },
        modifier =
            modifier.toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
    )
}

@Preview
@Composable
private fun SheetToggleRowPreview() {
    YattaTheme {
        Column(modifier = Modifier.background(Color(0xFF1A1B1F))) {
            SheetToggleRow(
                label = "Reduce motion",
                supporting = "Also follows the system setting",
                checked = true,
                onCheckedChange = {},
            )
        }
    }
}
