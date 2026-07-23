package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The bottom-sheet *container* — shape and material only. A thin wrapper over [GlassSheet]
 * (D1/§4a): registers [content] with the installed [GlassModalController] instead of opening a
 * platform `ModalBottomSheet`, so it — and everything built on it — inherits the host's live glass,
 * scrim, drag-to-dismiss, and predictive back for free. Callers don't change.
 *
 * [GlassSheet] pins the material to the same live-glass recipe as [YattaDialog], so a sheet and a
 * dialog stay on one material even though Material's own sheet/dialog defaults resolve to different
 * container tokens.
 *
 * Use this directly only for a sheet that owns its own header and insets (the metadata editor's
 * near-full-height scrolling form). For the common icon-and-label action sheet, use
 * [YattaActionSheet], which adds the shared header and divider on top of this.
 *
 * [anchor] is the anchored-modals plan's Stage 2 plumbing — a snapshot of
 * [GlassModalController.anchorFor] the caller captured at press time, threaded straight through to
 * [GlassSheet]. Defaults to null, exactly today's edge-sheet presentation, so migrating a call site
 * to report an anchor is opt-in (Stage 4).
 */
@Composable
fun YattaBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    seedColor: Color? = null,
    anchor: ModalAnchor? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val controller = requireGlassModalController()
    val key = remember { Any() }

    // Registered once, not once per recomposition. push() writes into a SnapshotStateList that
    // GlassModalHost iterates, so re-pushing on every caller frame invalidated the host's whole
    // modal subtree — and since the pushed lambda was a fresh instance each time, nothing inside
    // could skip. Callers recompose freely (the library sits under an auto-advancing HeroCarousel
    // and a Coil-loading grid), so that was a per-frame rebuild of the sheet underneath a
    // full-screen blur. Changing params reach the entry through rememberUpdatedState instead, which
    // scopes each invalidation to whatever actually reads the value.
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentModifier by rememberUpdatedState(modifier)
    val currentSeedColor by rememberUpdatedState(seedColor)
    val currentAnchor by rememberUpdatedState(anchor)
    val currentContent by rememberUpdatedState(content)

    DisposableEffect(controller, key) {
        controller.push(key) { isTopmost ->
            GlassSheet(
                // Read at invocation, not at composition, so the sheet does not recompose merely
                // because the caller handed us a new lambda instance.
                onDismiss = { currentOnDismiss() },
                modifier = currentModifier,
                seedColor = currentSeedColor,
                isTopmost = isTopmost,
                anchor = currentAnchor,
                content = { currentContent(this) },
            )
        }
        onDispose { controller.dismiss(key) }
    }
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
 * Both default to null, which composes to exactly the previous title-only header. [anchor] threads
 * straight through to [YattaBottomSheet] — see that doc.
 *
 * [maxHeightFraction] caps the whole sheet (header included) at that fraction of the available
 * height — a ceiling, not a target: content beyond it scrolls inside its own `weight(1f, fill =
 * false)` rather than pushing the sheet off-screen, the same recipe the combined comic sheet uses.
 * Defaults to null (today's unconstrained, content-sized behavior) since every other caller's list
 * is short enough to never need it; the match sheet's search results are the one that does
 * (polish-18 task 27).
 */
@Composable
fun YattaActionSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable ColumnScope.() -> Unit)? = null,
    anchor: ModalAnchor? = null,
    maxHeightFraction: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // No .navigationBarsPadding() here — GlassSheet's own container already applies it (D1/§4a
    // "what the host owns"), unlike the old ModalBottomSheet which needed each caller to opt in.
    YattaBottomSheet(onDismiss = onDismiss, modifier = modifier, anchor = anchor) {
        if (maxHeightFraction != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                YattaActionSheetBody(
                    title = title,
                    leading = leading,
                    supporting = supporting,
                    heightModifier = Modifier.heightIn(max = maxHeight * maxHeightFraction),
                    onDismiss = onDismiss,
                    content = content,
                )
            }
        } else {
            YattaActionSheetBody(
                title = title,
                leading = leading,
                supporting = supporting,
                heightModifier = Modifier,
                onDismiss = onDismiss,
                content = content,
            )
        }
    }
}

@Composable
private fun YattaActionSheetBody(
    title: String,
    leading: (@Composable () -> Unit)?,
    supporting: (@Composable ColumnScope.() -> Unit)?,
    heightModifier: Modifier,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(heightModifier)
                .padding(bottom = 16.dp),
    ) {
        SheetHeader(
            title = title,
            leading = leading,
            supporting = supporting,
            onDismiss = onDismiss,
        )
        HorizontalDivider(color = GlassBorderColor)
        content()
    }
}

/**
 * The action sheet's identity block. Split out so [YattaActionSheetPreview] can render it directly —
 * a `ModalBottomSheet` needs a real window and never composes in a `@Preview`.
 *
 * [onDismiss] backs a trailing close (✕) — modal-grammar plan Stage 1: a phone's drag handle stands
 * in for a close affordance, but [AnchoredGlassSheet] deliberately draws neither handle nor scrim, so
 * on the tablet this app is built for a sheet built on [YattaActionSheet] had no visible way to
 * close at all. Routed through [modalDismiss] rather than calling [onDismiss] directly so the row
 * plays the sheet's exit animation instead of cutting straight to removal — see that function's doc.
 */
@Composable
private fun SheetHeader(
    title: String,
    leading: (@Composable () -> Unit)?,
    supporting: (@Composable ColumnScope.() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val dismiss = modalDismiss(onDismiss)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = GlassContentColor,
            )
            supporting?.invoke(this)
        }
        SheetIconButton(
            icon = YattaIcons.Close,
            contentDescription = stringResource(R.string.metadata_edit_close_desc),
            onClick = dismiss,
        )
    }
}

@Preview
@Composable
private fun YattaActionSheetPreview() {
    // GlassSheet needs a real GlassModalController/host, so it can't render in a @Preview. This
    // previews the header + row composition a caller sees inside the sheet, over a dark backdrop
    // standing in for the live-glass fill.
    YattaTheme {
        Surface(color = Color(0xFF1A1B1F)) {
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
                            color = GlassMutedColor,
                        )
                        Text(
                            text = "Books / Wind Breaker",
                            style = MaterialTheme.typography.bodySmall,
                            color = GlassMutedColor,
                        )
                    },
                    onDismiss = {},
                )
                HorizontalDivider(color = GlassBorderColor)
                SheetAction(
                    icon = YattaIcons.Share,
                    label = "Share",
                    enabled = true,
                    onClick = {},
                )
                // Title only — unchanged from before the slots existed (ManageLibrariesSheet).
                SheetHeader(
                    title = "Manage libraries",
                    leading = null,
                    supporting = null,
                    onDismiss = {},
                )
                HorizontalDivider(color = GlassBorderColor)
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
