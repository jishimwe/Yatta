package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.jpishimwe.yatta.roborazzi.YattaDeviceQualifiers
import com.jpishimwe.yatta.ui.theme.YattaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression test for #23: an [AnchoredGlassSheet]'s panel container must land at the same
 * absolute window position whether the composition's [LocalLayoutDirection] is LTR or RTL, because
 * [AnchoredPlacement.solve]'s result is already absolute window-space geometry (matching the
 * `boundsInWindow` anchors it's fed — see that object's KDoc). [ModalAnchor.Fixed] is used rather
 * than [Modifier.modalAnchor] so the anchor rect is a literal, direction-independent constant across
 * both directions: exactly the "already-mirrored-if-relevant" bounds a real `boundsInWindow` reading
 * would report, which is what exposes a *second*, spurious mirror if the placement code re-applies
 * one.
 *
 * Asserted via [AnchoredGlassSheetPanelTestTag] — the panel's own container — rather than a node
 * inside [content]. An early version of this test asserted on the content `Text` directly and found
 * a real (but different) direction difference: `Column`'s default `Alignment.Start` legitimately
 * flips a start-aligned child to the opposite physical edge under RTL, which is correct
 * content-internal behaviour, not the container-detachment bug #23 is about. Tagging the container
 * isolates *placement* from *content alignment*.
 *
 * One `setContent` call, not two — `ComposeContentTestRule.setContent` throws if called a second
 * time in the same test (the underlying Activity has already had content set). Instead
 * [LocalLayoutDirection] is provided from a `mutableStateOf` flipped mid-test via `runOnIdle`, so
 * the same composition (and the same [ModalAnchor.Fixed] instance) is measured once under each
 * direction.
 *
 * `qualifiers = TABLET_LANDSCAPE` puts the window at
 * [androidx.window.core.layout.WindowWidthSizeClass.EXPANDED] — [GlassSheet] only dispatches to
 * [AnchoredGlassSheet] at all above `COMPACT` width (see its KDoc); at `COMPACT` this code path
 * never runs and the bug wouldn't reproduce.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
class AnchoredGlassSheetRtlPlacementTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun panelLandsAtSameAbsolutePosition_regardlessOfLayoutDirection() {
        // A small anchor near the window's physical left edge, matching the device evidence in
        // #23 (the reader Display panel's anchor sat at x=[50,92] on an 1848px-wide window).
        val anchorRect = Rect(left = 50f, top = 90f, right = 92f, bottom = 130f)
        var direction by mutableStateOf(LayoutDirection.Ltr)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                YattaTheme {
                    GlassModalHost {
                        GlassSheet(
                            onDismiss = {},
                            anchor = ModalAnchor.Fixed(anchorRect),
                        ) {
                            Text(text = "Anchored panel content")
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val ltrPanelBounds =
            composeTestRule
                .onNodeWithTag(AnchoredGlassSheetPanelTestTag)
                .getUnclippedBoundsInRoot()

        composeTestRule.runOnIdle { direction = LayoutDirection.Rtl }
        composeTestRule.waitForIdle()

        // The same [ModalAnchor.Fixed] rect, fed to the same solver, must place the panel
        // container at the same absolute position — an RTL composition must not detach it from
        // its anchor.
        composeTestRule
            .onNodeWithTag(AnchoredGlassSheetPanelTestTag)
            .assertPositionInRootIsEqualTo(ltrPanelBounds.left, ltrPanelBounds.top)
    }
}
