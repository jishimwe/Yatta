package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One row of a long-press actions bottom sheet (reader's `PageActionsSheet`, library's
 * `CoverActionsSheet`) — an icon + label [ListItem], dimmed when [enabled] is false,
 * with an optional [supportingContent] (multi-line detail, e.g. Info rows) or
 * [trailingContent] (a short inline value).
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
