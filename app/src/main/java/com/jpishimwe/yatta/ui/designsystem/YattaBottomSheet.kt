package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The bottom-sheet *container* — shape and material only.
 *
 * Pins the container to `surfaceContainer`, the design language's `#15171C` "sheets, dialogs" value
 * (§5). This is **not** `colorScheme.surface` — that is the canvas `#0B0C0F` in this theme, which
 * would lose the sheet against the background. Pinning it explicitly is also what keeps a sheet and
 * a [YattaDialog] on the same material; Material's sheet and dialog defaults resolve to *different*
 * container tokens, which is why they drifted apart.
 *
 * Use this directly only for a sheet that owns its own header and insets (the metadata editor's
 * near-full-height scrolling form). For the common icon-and-label action sheet, use
 * [YattaActionSheet], which adds the shared header and bottom insets on top of this.
 *
 * The `ExperimentalMaterial3Api` opt-in is contained here rather than leaking to every caller: no
 * experimental type appears in this signature.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YattaBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = YattaShapes.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        content = content,
    )
}

/**
 * The long-press action sheet — [YattaBottomSheet] plus the header, divider, and bottom insets that
 * `CoverActionsSheet`, `PageActionsSheet`, and `ManageLibrariesSheet` were each rebuilding by hand.
 * Callers supply only their [SheetAction] rows.
 *
 * The header answers **what this is**; [content] is **what you can do to it**. Keeping that split
 * honest is the point of [leading] and [supporting]: a sheet opened by long-pressing a cover is
 * *about* an object, and describing that object in the action list — as `CoverActionsSheet`'s Info
 * row did, an icon-and-label row with an empty `onClick` that looked tappable and wasn't — makes
 * data wear an action's clothes. Identity belongs up here, where nothing implies it responds to a
 * tap.
 *
 * [leading] is the object's art (a cover, a page thumbnail); the caller sizes it, since only the
 * caller knows whether it is a 2:3 cover or a square thumb. [supporting] stacks under [title] in
 * `ColumnScope` for the object's quiet detail (format, page count, where it lives on disk).
 *
 * Both default to null, which composes to exactly the previous title-only header.
 */
@Composable
fun YattaActionSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    YattaBottomSheet(onDismiss = onDismiss, modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
        ) {
            SheetHeader(title = title, leading = leading, supporting = supporting)
            HorizontalDivider()
            content()
        }
    }
}

/**
 * The action sheet's identity block. Split out so [YattaActionSheetPreview] can render it directly —
 * a `ModalBottomSheet` needs a real window and never composes in a `@Preview`.
 */
@Composable
private fun SheetHeader(
    title: String,
    leading: (@Composable () -> Unit)?,
    supporting: (@Composable ColumnScope.() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            supporting?.invoke(this)
        }
    }
}

@Preview
@Composable
private fun YattaActionSheetPreview() {
    // ModalBottomSheet needs a real window, so it can't render in a @Preview. This previews the
    // header + row composition a caller sees inside the sheet.
    YattaTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                // With art and detail — the cover long-press case.
                SheetHeader(
                    title = "Wind Breaker — Vol. 03",
                    leading = {
                        Box(
                            modifier =
                                Modifier
                                    .width(40.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(YattaShapes.cover)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    },
                    supporting = {
                        Text(
                            text = "CBZ · 182 pages",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Books / Wind Breaker",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                HorizontalDivider()
                SheetAction(
                    icon = YattaIcons.Share,
                    label = "Share",
                    enabled = true,
                    onClick = {},
                )
                // Title only — unchanged from before the slots existed (ManageLibrariesSheet).
                SheetHeader(title = "Manage libraries", leading = null, supporting = null)
                HorizontalDivider()
                SheetAction(
                    icon = YattaIcons.Add,
                    label = "Add folder",
                    enabled = true,
                    onClick = {},
                )
            }
        }
    }
}
