package com.jpishimwe.yatta.ui.designsystem

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import kotlin.coroutines.cancellation.CancellationException

private val DialogScrimColor = Color.Black.copy(alpha = 0.5f)

/**
 * The short floating plinth — [YattaDialog]'s replacement for `AlertDialog`'s separate platform
 * window (D1/§4a, D8). Centered, glass material, inset from the screen edge on every side (unlike
 * [GlassSheet], which is anchored to the bottom). No drag gesture — a dialog is confirmed or
 * dismissed by its own buttons or the scrim/predictive-back, never dragged.
 *
 * Same `hazeState` default/escape-hatch as [GlassSheet] — see that doc. Same [isTopmost] stack fix
 * too (anchored-modals plan, Stage 1): a dialog is usually the topmost entry by construction (it's
 * opened *from* a sheet), but the parameter exists for symmetry and for the rare case of a dialog
 * opened over another dialog.
 */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = requireGlassModalController().hazeState,
    isTopmost: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (isTopmost) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(DialogScrimColor) }
                        .pointerInput(onDismiss) {
                            detectTapGestures { onDismiss() }
                        },
            )
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(Spacing.xl)
                    .widthIn(max = 400.dp)
                    .floatingGlassSurface(hazeState, YattaShapes.dialog)
                    .padding(Spacing.lg),
        ) {
            // Same LocalContentColor fix as GlassSheet — see that file's comment.
            CompositionLocalProvider(LocalContentColor provides GlassContentColor) {
                content()
            }
        }
    }

    PredictiveBackHandler(enabled = isTopmost) { progressFlow ->
        try {
            progressFlow.collect { }
            onDismiss()
        } catch (_: CancellationException) {
            // Gesture cancelled — the plinth never moved, nothing to spring back.
        }
    }
}

/**
 * Same escape hatch as [GlassSheet]: [hazeState] is a plain parameter here, so passing `null`
 * skips [requireGlassModalController] and renders the flat-fill fallback with no installed
 * [GlassModalHost].
 */
@Preview
@Composable
private fun GlassDialogPreview() {
    YattaTheme {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF202225))) {
            GlassDialog(onDismiss = {}, hazeState = null) {
                Text(
                    text = "Remove library?",
                    style = MaterialTheme.typography.titleMedium,
                    color = GlassContentColor,
                )
            }
        }
    }
}
