package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One row of a long-press actions bottom sheet (reader's `PageActionsSheet`, library's
 * `CoverActionsSheet`) — an icon + label [ListItem], dimmed when [enabled] is false,
 * with an optional [supportingContent] (multi-line detail, e.g. Info rows) or
 * [trailingContent] (a short inline value).
 *
 * The container is transparent so [YattaActionSheet]'s material shows through. Material's own
 * [ListItem] default is `colorScheme.surface`, which this theme maps to the canvas `#0B0C0F` —
 * leaving it would stamp a near-black band across every row of a `#15171C` sheet.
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
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(
                label,
                color =
                    MaterialTheme.colorScheme.onSurface.copy(
                        alpha = contentAlpha,
                    ),
            )
        },
        supportingContent = supportingContent,
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
        },
        trailingContent = trailingContent,
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
    )
}
