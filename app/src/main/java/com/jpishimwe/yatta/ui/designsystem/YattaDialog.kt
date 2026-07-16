package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The app's one confirmation popup shape.
 *
 * Pins the container to `surfaceContainer` — the design language's `#15171C` "sheets, dialogs"
 * value (§5). Note this is **not** `colorScheme.surface`, which this theme maps to the canvas
 * `#0B0C0F`; using it here would lose the dialog against the background. Pinning it explicitly also
 * makes the dialog match [YattaBottomSheet], which Material would otherwise give a different
 * container default.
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
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = YattaShapes.dialog,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(text = body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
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
        },
        dismissButton = { YattaTextButton(text = dismissLabel, onClick = onDismiss) },
    )
}

@Preview
@Composable
private fun YattaDialogPreview() {
    YattaTheme {
        YattaDialog(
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
