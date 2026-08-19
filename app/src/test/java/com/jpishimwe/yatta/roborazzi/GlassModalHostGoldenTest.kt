package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A stacked modal — one of Layer 5's named-but-unbuilt gaps (test-layer-plan.md task 5b).
 * `GlassModalController` is an ordered **stack**, not one slot each for a sheet and a dialog (its
 * own KDoc), and `GlassModalHostTest.pushingAnEntryOpensItAboveTheContent` already proves the
 * push/z-order *logic* on the JVM/instrumented side — but nothing had ever captured what two
 * layers actually *look* like together: whether the buried entry stays legible/dimmed correctly
 * under the topmost one's scrim, and whether two live-glass sheets compound into something
 * visually broken.
 *
 * Built from two real `YattaActionSheet`s (the same component `CoverActionsSheet`/`PageActionsSheet`
 * /`SettingsSheet` all build on) composed simultaneously rather than one specific named production
 * flow — no two-sheets-open user journey exists in this app today (`SettingsLibrarySection`'s remove
 * confirmation — folded in from the once-separate `ManageLibrariesSheet`, Pass 3/#34 — is an inline
 * strip, not a stacked dialog, since polish-18), so this is a direct regression test of
 * `GlassModalHost`'s own general stacking contract, the mechanism every sheet in the app shares.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GlassModalHostGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun twoSheetsStacked_tabletLandscape() = captureStacked()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun twoSheetsStacked_phone() = captureStacked()

    private fun captureStacked() {
        composeTestRule.setYattaGoldenContent {
            // Bottom of the stack — composed (and thus pushed) first. Deliberately a short title
            // distinct from the topmost sheet's, and exactly one row (matching the topmost sheet's
            // own row count): both sheets are un-anchored (default edge position), so they land at
            // literally the same rect, and Haze's blur doesn't render under Robolectric (flat tint,
            // no backdrop sampling — a documented, accepted gap, see dependencies.md). A same-length
            // title or a taller bottom sheet peeking out past the shorter top one would both read as
            // rendering corruption rather than "two panels, one over the other."
            YattaActionSheet(title = "Cover actions", onDismiss = {}) {
                SheetAction(icon = YattaIcons.Share, label = "Share", enabled = true, onClick = {})
            }
            // Topmost — composed second, so it lands above the first in GlassModalHost's stack and
            // is the only one drawing a scrim/enabling PredictiveBackHandler.
            YattaActionSheet(title = "Remove library?", onDismiss = {}) {
                SheetAction(icon = YattaIcons.Close, label = "Remove", enabled = true, onClick = {})
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
