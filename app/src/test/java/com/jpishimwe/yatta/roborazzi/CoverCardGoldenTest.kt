package com.jpishimwe.yatta.roborazzi

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.CoverTitleStyle
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Finding F2 (polish-20)'s actual repro, pinned: an overlay title over near-white artwork
 * ([YattaPreviewLightCoverColor]) rather than the generated preview sweep's brand-orange stub.
 * [CoverCardOverlayContrastTest] is what *proves* the fix mathematically; this class shows one
 * rendering of it. The existing `CoverCardOverlayRailPreview` golden (`CoverCard.kt`) never caught
 * F2 because it passes `coverPath = null`, which renders [CoverCard]'s `surfaceVariant` placeholder
 * instead of consulting the Coil stub — it never puts the scrim over artwork at all.
 *
 * [caption_lightArtwork] is the control: same card, [CoverTitleStyle.Caption]. It can't prove
 * anything *about* this change on its own — it's a new golden, there's no prior state to diff
 * against — but it pins Caption-on-light-art so a future scrim edit can't quietly reach into the
 * branch this plan deliberately left alone. The real cross-change control is that no *existing*
 * Caption golden moves (see the plan's Verification section for the expected churn list).
 *
 * [YattaDeviceQualifiers.PHONE] only: the card is width-pinned at [CoverCardMinWidth] and doesn't
 * reflow with window size, so a second qualifier would re-pin the same layout at a different
 * density and regression-test nothing new.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CoverCardGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun overlay_lightArtwork() {
        composeTestRule.setYattaGoldenContent(coverColor = YattaPreviewLightCoverColor) {
            CoverCard(
                coverPath = "stub",
                title = "The Fullmetal Alchemist Chronicles",
                titleStyle = CoverTitleStyle.Overlay,
                badgeLabel = "Vol. 12",
                modifier = Modifier.width(CoverCardMinWidth),
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun caption_lightArtwork() {
        composeTestRule.setYattaGoldenContent(coverColor = YattaPreviewLightCoverColor) {
            CoverCard(
                coverPath = "stub",
                title = "The Fullmetal Alchemist Chronicles",
                titleStyle = CoverTitleStyle.Caption,
                badgeLabel = "Vol. 12",
                modifier = Modifier.width(CoverCardMinWidth),
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
