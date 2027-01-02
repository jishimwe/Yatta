package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import dev.chrisbanes.haze.HazeState

/**
 * One open modal, in registration order. [key] identifies the call site that pushed it (a
 * `remember { Any() }` token owned by [YattaBottomSheet]/[YattaDialog]) so a recomposing caller
 * updates its own entry in place instead of pushing a duplicate. [content] receives whether this
 * entry is currently the topmost one — [GlassSheet]/[GlassDialog] use it to decide whether *they*
 * draw a scrim and enable their own `PredictiveBackHandler` (anchored-modals plan, Stage 1).
 */
@Stable
class ModalStackEntry internal constructor(
    val key: Any,
    val content: @Composable (isTopmost: Boolean) -> Unit,
)

/**
 * The open-modal state behind [GlassModalHost] (D1/§4a; stack fix: anchored-modals plan Stage 1) —
 * an ordered stack rather than one slot each for a sheet and a dialog. A dialog opened from within
 * an open sheet (`SettingsLibrarySection`'s remove confirmation, formerly `ManageLibrariesSheet`'s)
 * now lands *on* the stack instead of beside it: only the topmost entry draws a scrim and enables
 * its `PredictiveBackHandler`, so two scrims never compound and Back always resolves to the entry
 * the user is actually looking at.
 *
 * [hazeState] is created once by [GlassModalHost] and shared by every [GlassSheet]/[GlassDialog] it
 * shows, so they all blur the same tagged backdrop.
 *
 * [YattaBottomSheet]/[YattaActionSheet]/[YattaDialog] are the callers that populate this — they
 * register their content via [push] instead of opening a platform window, which is what makes every
 * existing call site inherit the host without changing its own signature.
 */
@Stable
class GlassModalController internal constructor(
    val hazeState: HazeState,
) {
    private val entries = mutableStateListOf<ModalStackEntry>()
    private val anchors = mutableStateMapOf<Any, Rect>()

    val stack: List<ModalStackEntry> get() = entries

    val isModalOpen: Boolean
        get() = entries.isNotEmpty()

    /** Adds [key]'s entry, or replaces its content in place (same stack position) if already open. */
    fun push(
        key: Any,
        content: @Composable (isTopmost: Boolean) -> Unit,
    ) {
        val index = entries.indexOfFirst { it.key == key }
        val entry = ModalStackEntry(key, content)
        if (index >= 0) {
            entries[index] = entry
        } else {
            entries.add(entry)
        }
    }

    /** Removes [key]'s entry, wherever it sits in the stack. */
    fun dismiss(key: Any) {
        entries.removeAll { it.key == key }
    }

    /** Removes only the topmost entry — a no-op on an empty stack. */
    fun dismissTopmost() {
        if (entries.isNotEmpty()) entries.removeAt(entries.lastIndex)
    }

    /** Empties the whole stack. */
    fun clear() {
        entries.clear()
    }

    /**
     * Records [key]'s current window bounds — called continuously by [Modifier.modalAnchor] while
     * the anchored composable stays on screen, *not* only at press time. A caller opening a modal
     * does not read this map at all: it constructs a [ModalAnchor.Live] wrapping [key] and hands that
     * reference down, so the actual bounds are read back from here by [AnchoredGlassSheet] at
     * *placement* time — on every recomposition the panel is open for, not once at open time. That is
     * what makes a [ModalAnchor.Live] track its element through a rotation instead of describing
     * geometry that stopped existing the moment the window changed shape.
     */
    fun reportAnchor(
        key: Any,
        bounds: Rect,
    ) {
        anchors[key] = bounds
    }

    /** Forgets [key]'s bounds — called when the reporting composable leaves composition. */
    fun clearAnchor(key: Any) {
        anchors.remove(key)
    }

    /**
     * The current window bounds reported for [key], or null if nothing has reported one (yet, or
     * ever) — read imperatively by [AnchoredGlassSheet] to resolve a [ModalAnchor.Live] at placement
     * time. Not a caller-facing API: a caller opening a modal wants [ModalAnchor.Live], not this.
     */
    fun anchorFor(key: Any): Rect? = anchors[key]
}

/**
 * Reports this composable's window bounds to the installed [GlassModalController], keyed by [key]
 * so a recomposing list row updates its own entry instead of accumulating stale duplicates
 * (anchored-modals plan, Stage 2). Bounds are tracked continuously while composed; nothing here
 * decides when an anchor is "used" — that's [GlassModalController.anchorFor], read imperatively by
 * [AnchoredGlassSheet] on every recomposition it's open for, not just once when a caller opens it.
 *
 * `clipBounds = false`: a row scrolled partly off-screen should report its true (possibly
 * off-window) bounds, not ones already clamped to the visible viewport — [AnchoredPlacement.solve]
 * is what decides how to handle an off-screen anchor, not this modifier.
 */
fun Modifier.modalAnchor(key: Any): Modifier = this then ModalAnchorElement(key)

private data class ModalAnchorElement(
    val key: Any,
) : ModifierNodeElement<ModalAnchorNode>() {
    override fun create(): ModalAnchorNode = ModalAnchorNode(key)

    override fun update(node: ModalAnchorNode) {
        node.updateKey(key)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "modalAnchor"
        properties["key"] = key
    }
}

private class ModalAnchorNode(
    private var key: Any,
) : Modifier.Node(),
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    private var controller: GlassModalController? = null
    private var lastBounds: Rect? = null

    override fun onAttach() {
        controller =
            currentValueOf(LocalGlassModalController)
                ?: error(
                    "No GlassModalController in scope — GlassModalHost must wrap the app content",
                )
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val bounds = coordinates.boundsInWindow(clipBounds = false)
        lastBounds = bounds
        controller?.reportAnchor(key, bounds)
    }

    fun updateKey(newKey: Any) {
        if (key != newKey) {
            controller?.clearAnchor(key)
            key = newKey
            lastBounds?.let { controller?.reportAnchor(newKey, it) }
        }
    }

    override fun onReset() {
        controller?.clearAnchor(key)
        lastBounds = null
    }

    override fun onDetach() {
        controller?.clearAnchor(key)
        controller = null
        lastBounds = null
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
