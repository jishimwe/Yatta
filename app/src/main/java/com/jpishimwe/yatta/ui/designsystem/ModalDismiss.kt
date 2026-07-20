package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The open modal's **animated** dismiss request, installed by [GlassSheet]/[AnchoredGlassSheet]
 * around their content.
 *
 * A modal's exit and its removal from composition are the same event: the caller's `onDismiss`
 * nulls the state that was emitting the sheet, so the next frame there is no sheet left to animate.
 * That means whoever triggers a dismiss has to play the exit *first* and call `onDismiss` last —
 * which the shells do for the gestures they own (scrim tap, drag, predictive back), but cannot do
 * for a row inside [content] that closes the sheet as a side effect of its action.
 *
 * Rather than have the exit run in the host after the caller is gone — the shape that would let a
 * row call `onDismiss` directly — this local hands the shell's own request *down* to the content.
 * The caller stays composed for the whole animation, which matters because a modal's content may
 * own scoped state that dies with it: [com.jpishimwe.yatta.ui.comic.ComicSheet] builds its
 * ViewModel in a [rememberScopedViewModelStoreOwner] outside its sheet, so rendering that content
 * past its caller's disposal would render it against a cleared ViewModel.
 *
 * Null outside a modal, which is what makes [modalDismiss]'s fallback meaningful — a `@Preview`
 * rendering sheet content directly still gets a working (if instant) dismiss.
 */
val LocalModalDismissRequest = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * The dismiss a row inside a modal should call: the installed [LocalModalDismissRequest] when there
 * is one, else [fallback] — the caller's raw `onDismiss`, which closes without an exit animation.
 *
 * Idempotent by contract: the shells guard re-entry, so a double tap, or a row that fires while a
 * drag-release is already settling, collapses into one exit rather than stacking two.
 */
@Composable
fun modalDismiss(fallback: () -> Unit): () -> Unit = LocalModalDismissRequest.current ?: fallback
