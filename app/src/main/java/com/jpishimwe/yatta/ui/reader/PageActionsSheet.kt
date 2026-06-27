package com.jpishimwe.yatta.ui.reader

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.jpishimwe.yatta.R
import kotlinx.coroutines.launch
import java.io.File

/**
 * Page-actions bottom sheet opened by long-pressing a page or the chrome overflow menu.
 * Actions: Share (full-res via FileProvider), Page info, Set as cover (dispatched via [onEvent]),
 * and Bookmark (always stubbed — forward seam for Phase 4 metadata).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageActionsSheet(
    pageIndex: Int,
    pageCount: Int,
    onDismiss: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    getPageFile: suspend (Int) -> File?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val actions = pageActions(pageIndex)

    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_page_actions_title, pageIndex + 1),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            HorizontalDivider()

            actions.forEach { item ->
                when (item.action) {
                    is PageAction.Share ->
                        SheetAction(
                            icon = Icons.Filled.Share,
                            label = stringResource(R.string.reader_page_actions_share),
                            enabled = item.enabled,
                            onClick = {
                                scope.launch {
                                    val file = getPageFile(pageIndex)
                                    if (file != null) {
                                        val uri =
                                            FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file,
                                            )
                                        val intent =
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "image/*"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                        context.startActivity(
                                            Intent.createChooser(intent, null),
                                        )
                                    }
                                }
                                onDismiss()
                            },
                        )
                    is PageAction.Info ->
                        SheetAction(
                            icon = Icons.Filled.Info,
                            label = stringResource(R.string.reader_page_actions_info),
                            enabled = item.enabled,
                            onClick = {},
                            trailingContent = {
                                Text(
                                    text =
                                        stringResource(
                                            R.string.reader_page_actions_info_detail,
                                            pageIndex + 1,
                                            pageCount,
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    is PageAction.SetAsCover ->
                        SheetAction(
                            icon = Icons.Filled.Image,
                            label = stringResource(R.string.reader_page_actions_set_cover),
                            enabled = item.enabled,
                            onClick = {
                                onEvent(ReaderEvent.SetCoverFromPage(pageIndex))
                                onDismiss()
                            },
                        )
                    is PageAction.Bookmark ->
                        SheetAction(
                            icon = Icons.Filled.Bookmark,
                            label = stringResource(R.string.reader_page_actions_bookmark),
                            enabled = item.enabled,
                            onClick = {},
                        )
                }
            }
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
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
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
        },
        trailingContent = trailingContent,
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    )
}
