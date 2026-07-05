package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.ui.designsystem.SheetAction

/**
 * Lists every watched root with a per-root remove (confirmed), plus an entry to add another. The
 * "Add" FAB in the top cluster still adds directly — this sheet is where a root, once added, gets
 * reviewed or removed. Removing a root only drops its Room entry (FK cascade clears its
 * series/comics/covers); the user's files on disk are never touched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageLibrariesSheet(
    libraries: List<Library>,
    onRemove: (Long) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingRemoval by remember { mutableStateOf<Library?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.manage_libraries_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            HorizontalDivider()

            if (libraries.isEmpty()) {
                Text(
                    text = stringResource(R.string.manage_libraries_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            } else {
                libraries.forEach { library ->
                    ListItem(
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
                                    Icons.Filled.Delete,
                                    contentDescription =
                                        stringResource(R.string.manage_libraries_remove_desc),
                                )
                            }
                        },
                    )
                }
            }

            SheetAction(
                icon = Icons.Filled.Add,
                label = stringResource(R.string.manage_libraries_add),
                enabled = true,
                onClick = {
                    onAddLibraryRoot()
                    onDismiss()
                },
            )
        }
    }

    pendingRemoval?.let { library ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(R.string.manage_libraries_remove_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.manage_libraries_remove_confirm_body,
                        library.displayName,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(library.id)
                    pendingRemoval = null
                }) {
                    Text(stringResource(R.string.manage_libraries_remove_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) {
                    Text(stringResource(R.string.manage_libraries_cancel))
                }
            },
        )
    }
}
