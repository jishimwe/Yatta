package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * A group label inside a task panel's body — `titleMedium` in [GlassContentColor], the same recipe
 * `SettingsSheetContent` used to keep as a private `SettingsSectionHeader`. Extracted (reader-
 * display-panel plan task 2) so the reader's display panel doesn't grow a third, drifting copy of
 * the same six lines — which is how the app ended up with two disagreeing sheet headers before
 * modal-grammar.
 */
@Composable
fun SheetGroupLabel(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = GlassContentColor,
        modifier = modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    )
}

@Preview
@Composable
private fun SheetGroupLabelPreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF1A1B1F))) {
            SheetGroupLabel(title = "Storage")
        }
    }
}
