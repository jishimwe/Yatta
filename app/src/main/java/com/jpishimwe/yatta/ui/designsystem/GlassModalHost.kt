package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * The single in-window overlay every modal renders through (D1/§4a) — generalizes the reader's
 * live-glass chrome recipe (a `hazeSource`/`hazeEffect` pair in one composition) to sheets and
 * dialogs over *any* screen, so they carry real blur of the app content instead of Material's
 * `ModalBottomSheet`/`AlertDialog` slab in a separate platform window. Real blur is physically
 * impossible across windows — this is the only way to get it (§3, D1).
 *
 * Mount **once** at the nav scaffold ([com.jpishimwe.yatta.ui.navigation.YattaNavHost]), wrapping the
 * current destination. Library, series-detail, and the reader overlay are all descendants of this
 * single mount point, so every modal they open inherits the same [GlassModalController] via
 * [LocalGlassModalController] — wiring the host once reaches every screen.
 *
 * [content] is tagged as the haze source that [GlassSheet]/[GlassDialog] blur. While a modal is open,
 * [content] also gets `hideFromAccessibility` semantics so TalkBack can't wander into it — the
 * pure-Kotlin half of the inertness contract described in §4a; touch is naturally blocked by the
 * modal's own full-size scrim sitting above it in z-order. The rest (focus return, IME, predictive
 * back, rotation/resize survival) is on-device behavior — see the plan's §8 risk note.
 */
@Composable
fun GlassModalHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val hazeState = rememberHazeState()
    val controller = remember(hazeState) { GlassModalController(hazeState) }

    CompositionLocalProvider(LocalGlassModalController provides controller) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .hazeSource(state = hazeState)
                        .then(
                            if (controller.isModalOpen) {
                                Modifier.semantics { hideFromAccessibility() }
                            } else {
                                Modifier
                            },
                        ),
            ) {
                content()
            }

            val stack = controller.stack
            stack.forEachIndexed { index, entry ->
                val isTopmost = index == stack.lastIndex
                key(entry.key) {
                    // One structural slot whatever `isTopmost` says — never an if/else pair. A
                    // branch swap here would move the entry between two different slots, which
                    // disposes and re-creates its whole subtree the moment a second modal opens:
                    // the shell's rememberCoroutineScope dies with it, cancelling any exit already
                    // in flight, so a row that opens another modal and then dismisses its own sheet
                    // (`Page actions…`, `Comic info…`) would leave that sheet stranded on screen
                    // with its scroll state reset. The inertness contract below — same as
                    // content()'s above, extended to every buried layer, so a sheet under an open
                    // dialog is as unreachable to TalkBack as the screen behind the whole stack —
                    // is a modifier, which changes nothing structurally.
                    Box(
                        modifier =
                            if (isTopmost) {
                                Modifier
                            } else {
                                Modifier.semantics { hideFromAccessibility() }
                            },
                    ) {
                        entry.content(isTopmost)
                    }
                }
            }
        }
    }
}
