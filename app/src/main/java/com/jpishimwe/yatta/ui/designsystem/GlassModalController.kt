package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState

/**
 * The open-modal state behind [GlassModalHost] (D1/§4a) — one slot each for the current sheet and
 * dialog. Independent slots rather than a single stack: a sheet and a dialog can be open at once
 * (`ManageLibrariesSheet`'s remove confirmation sits *over* the still-open sheet), and nesting two
 * of the same kind is not a case this app has.
 *
 * [hazeState] is created once by [GlassModalHost] and shared by every [GlassSheet]/[GlassDialog] it
 * shows, so they all blur the same tagged backdrop.
 *
 * [YattaBottomSheet]/[YattaActionSheet]/[YattaDialog] are the callers that populate this — they
 * register their content via [showSheet]/[showDialog] instead of opening a platform window, which is
 * what makes every existing call site inherit the host without changing its own signature.
 */
@Stable
class GlassModalController internal constructor(
    val hazeState: HazeState,
) {
    var sheet by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    var dialog by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    val isModalOpen: Boolean
        get() = sheet != null || dialog != null

    fun showSheet(content: @Composable () -> Unit) {
        sheet = content
    }

    fun dismissSheet() {
        sheet = null
    }

    fun showDialog(content: @Composable () -> Unit) {
        dialog = content
    }

    fun dismissDialog() {
        dialog = null
    }
}

val LocalGlassModalController = staticCompositionLocalOf<GlassModalController?> { null }

/**
 * The installed controller. Every screen is a descendant of [GlassModalHost] (mounted once at
 * [com.jpishimwe.yatta.ui.navigation.YattaNavHost]), so this only fails for a composable rendered
 * outside that tree — e.g. a `@Preview` calling [YattaDialog]/[YattaBottomSheet] directly, which is
 * why those files preview their inner content instead (see `YattaDialogPreview`).
 */
@Composable
fun requireGlassModalController(): GlassModalController =
    LocalGlassModalController.current
        ?: error("No GlassModalController in scope — GlassModalHost must wrap the app content")
