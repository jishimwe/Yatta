package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The app's one confirmation popup shape. A thin wrapper over [GlassDialog] (D1/§4a): registers its
 * body with the installed [GlassModalController] instead of opening a platform `AlertDialog`, so it
 * carries live glass and shares a material with [YattaBottomSheet] — Material's own sheet/dialog
 * defaults resolve to different container tokens, which is why they used to drift apart.
 *
 * Actions are [YattaTextButton]s. Set [destructive] for a confirm that deletes something — it tints
 * the confirm label with `error` rather than the accent.
 */
@Composable
fun YattaDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    onCancel: (() -> Unit)? = null,
) {
    val controller = requireGlassModalController()
    val key = remember { Any() }

    // Push-once, same reasoning as YattaBottomSheet — see that file's comment.
    val currentTitle by rememberUpdatedState(title)
    val currentBody by rememberUpdatedState(body)
    val currentConfirmLabel by rememberUpdatedState(confirmLabel)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentDismissLabel by rememberUpdatedState(dismissLabel)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentModifier by rememberUpdatedState(modifier)
    val currentDestructive by rememberUpdatedState(destructive)
    val currentOnCancel by rememberUpdatedState(onCancel)

    DisposableEffect(controller, key) {
        controller.push(key) { isTopmost ->
            GlassDialog(
                onDismiss = { (currentOnCancel ?: currentOnDismiss)() },
                modifier = currentModifier,
                isTopmost = isTopmost,
            ) {
                DialogBody(
                    title = currentTitle,
                    body = currentBody,
                    confirmLabel = currentConfirmLabel,
                    onConfirm = { currentOnConfirm() },
                    dismissLabel = currentDismissLabel,
                    onDismiss = { currentOnDismiss() },
                    destructive = currentDestructive,
                )
            }
        }
        onDispose { controller.dismiss(key) }
    }
}

/**
 * The dialog's title/body/actions, split out so [YattaDialogPreview] can render it directly — like
 * [YattaBottomSheet]'s `TaskPanelHeader`, a dialog registered through [GlassModalController] needs a
 * real [GlassModalHost] and can't compose in a `@Preview`.
 */
@Composable
private fun DialogBody(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    destructive: Boolean,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = GlassContentColor,
        )
        Column(modifier = Modifier.padding(vertical = Spacing.md)) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = GlassMutedColor,
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            YattaTextButton(
                text = dismissLabel,
                onClick = onDismiss,
                contentColor = GlassContentColor,
            )
            YattaTextButton(
                text = confirmLabel,
                onClick = onConfirm,
                contentColor =
                    if (destructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
            )
        }
    }
}

@Preview
@Composable
private fun YattaDialogPreview() {
    YattaTheme {
        Column(modifier = Modifier.background(Color.Black).padding(Spacing.xl).width(320.dp)) {
            DialogBody(
                title = "Remove library?",
                body = "Manga will be removed from Yatta. Your files on disk are never touched.",
                confirmLabel = "Remove",
                onConfirm = {},
                dismissLabel = "Cancel",
                onDismiss = {},
                destructive = true,
            )
        }
    }
}
