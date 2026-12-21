package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * One row of a long-press actions bottom sheet (reader's `PageActionsSheet`, library's
 * `CoverActionsSheet`) — an icon + label [ListItem], dimmed when [enabled] is false,
 * with an optional [supportingContent] (multi-line detail, e.g. Info rows) or
 * [trailingContent] (a short inline value).
 *
 * The container is transparent so [GlassSheet]'s material shows through, and content tints to
 * [GlassContentColor]/[GlassMutedColor] rather than `colorScheme.onSurface` — glass sits over live
 * app content now (D1/§4a), not the flat `#15171C` `surfaceContainer` the old tokens were tuned for.
 *
 * [dense] swaps the standard Material [ListItem] (its internal padding is generous — right for a
 * sheet that's *only* a list of actions) for a tighter hand-rolled row, used where the action list
 * sits under other content (the combined comic sheet's view mode) and doesn't need to anchor the
 * sheet's height on its own. Still meets the 44dp touch-target minimum; only the visual padding
 * shrinks. [supportingContent] isn't offered dense — no current caller needs both.
 */
@Composable
fun SheetAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    dense: Boolean = false,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    if (dense) {
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .heightIn(min = Sizing.chrome)
                    .clickable(enabled = enabled, onClick = onClick)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GlassContentColor.copy(alpha = contentAlpha),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(Spacing.md))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = GlassContentColor.copy(alpha = contentAlpha),
                modifier = Modifier.weight(1f),
            )
            trailingContent?.invoke()
        }
    } else {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    label,
                    color = GlassContentColor.copy(alpha = contentAlpha),
                )
            },
            supportingContent = supportingContent,
            leadingContent = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = GlassContentColor.copy(alpha = contentAlpha),
                )
            },
            trailingContent = trailingContent,
            modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        )
    }
}

@Preview
@Composable
private fun SheetActionPreview() {
    YattaTheme {
        Column(modifier = Modifier.background(Color(0xFF1A1B1F))) {
            SheetAction(icon = YattaIcons.Share, label = "Share", enabled = true, onClick = {})
            SheetAction(icon = YattaIcons.Delete, label = "Delete", enabled = false, onClick = {})
            SheetAction(
                icon = YattaIcons.MarkRead,
                label = "Mark read",
                enabled = true,
                onClick = {},
                dense = true,
            )
        }
    }
}
