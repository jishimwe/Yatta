package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaDialog
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * Lists every watched root with a per-root remove (confirmed), plus an entry to add another. The
 * "Add" FAB in the top cluster still adds directly — this sheet is where a root, once added, gets
 * reviewed or removed. Removing a root only drops its Room entry (FK cascade clears its
 * series/comics/covers); the user's files on disk are never touched.
 */
@Composable
fun ManageLibrariesSheet(
    libraries: List<Library>,
    onRemove: (Long) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    var pendingRemoval by remember { mutableStateOf<Library?>(null) }

    YattaActionSheet(
        title = stringResource(R.string.manage_libraries_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        if (libraries.isEmpty()) {
            Text(
                text = stringResource(R.string.manage_libraries_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = GlassMutedColor,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        } else {
            libraries.forEach { library ->
                ListItem(
                    // Transparent + glass content colors for the same reason as SheetAction — see
                    // that file.
                    colors =
                        ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            headlineColor = GlassContentColor,
                            supportingColor = GlassMutedColor,
                            trailingIconColor = GlassContentColor,
                        ),
                    headlineContent = { Text(library.displayName) },
                    supportingContent = {
                        Text(
                            text = library.rootUri,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { pendingRemoval = library }) {
                            Icon(
                                YattaIcons.Delete,
                                contentDescription =
                                    stringResource(R.string.manage_libraries_remove_desc),
                            )
                        }
                    },
                )
            }
        }

        SheetAction(
            icon = YattaIcons.Add,
            label = stringResource(R.string.manage_libraries_add),
            enabled = true,
            onClick = {
                onAddLibraryRoot()
                onDismiss()
            },
        )
    }

    pendingRemoval?.let { library ->
        YattaDialog(
            title = stringResource(R.string.manage_libraries_remove_confirm_title),
            body =
                stringResource(
                    R.string.manage_libraries_remove_confirm_body,
                    library.displayName,
                ),
            confirmLabel = stringResource(R.string.manage_libraries_remove_confirm_action),
            onConfirm = {
                onRemove(library.id)
                pendingRemoval = null
            },
            dismissLabel = stringResource(R.string.manage_libraries_cancel),
            onDismiss = { pendingRemoval = null },
            destructive = true,
        )
    }
}
