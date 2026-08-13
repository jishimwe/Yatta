package com.jpishimwe.yatta.roborazzi

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.ui.designsystem.AnchoredSheetMaxWidth
import com.jpishimwe.yatta.ui.settings.SettingsSheetContent
import com.jpishimwe.yatta.ui.settings.SettingsUiState
import com.jpishimwe.yatta.ui.settings.StorageState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written screen golden for `SettingsSheetContent` (test-layer-plan.md Task 1) — same
 * rationale as `ComicSheetGoldenTest`, and it exists to pin the surface at the **width it actually
 * has**, which is why the content is measured against [AnchoredSheetMaxWidth] rather than the raw
 * window.
 *
 * That clamp is load-bearing, not decorative. Settings opens as an `AnchoredGlassSheet` on every
 * tablet and every phone in landscape (`GlassSheet` dispatches on `anchor != null && !COMPACT`), so
 * its content is never wider than 620 dp. Left against the bare window, the tablet capture rendered
 * at 1280 dp and stretched every control across an expanse of empty glass the real sheet has no
 * room for — a golden pinning a layout that does not ship. It mattered little while each control
 * sat under a stacked caption; it matters completely now that each control shares a row with its
 * own label, where width is the layout.
 *
 * (This KDoc previously credited the clamp to `GlassSheet`'s `MaxContentWidth`. No such clamp was
 * applied here, and `MaxContentWidth` is the library hero's 1800 dp cap — an unrelated constant.)
 *
 * Mirrors `SettingsSheetContentPreview`'s flat dark-background stand-in for the live-glass fill and
 * its exact fixture values; the sheet's own chrome (header, glass, insets) is deliberately still out
 * of frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingsSheetGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun tabletLandscape() = capture()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun phone() = capture()

    private fun capture() {
        composeTestRule.setYattaGoldenContent {
            Surface(color = Color(0xFF1A1B1F), modifier = Modifier.fillMaxSize()) {
                // This Box is load-bearing, not a wrapper. Material3's `Surface` lays its content
                // out in a `Box(propagateMinConstraints = true)`, so a full-size Surface hands the
                // content a **tight** width — and `widthIn(max = …)` coerces its ceiling into
                // `[minWidth, maxWidth]`, i.e. into `[2560, 2560]`, and silently does nothing. The
                // first attempt at this clamp was applied straight to the content and the recorded
                // tablet golden came back byte-identical in width. A plain `Box` restores the
                // default `propagateMinConstraints = false`, so the minimum is 0 again and the
                // ceiling applies.
                //
                // `requiredWidthIn` would also defeat the tight minimum, but it ignores the
                // *maximum* too — on the phone qualifier it would lay 620 dp of content out inside
                // a 411 dp window. The clamp has to stay a ceiling, not a fixed width.
                Box {
                    SettingsSheetContent(
                        modifier = Modifier.widthIn(max = AnchoredSheetMaxWidth),
                        uiState =
                            SettingsUiState(
                                defaultReadingDirection = ReadingDirection.Ltr,
                                reduceMotion = true,
                                titleLanguage = TitleLanguage.English,
                                pageCacheState = StorageState.Ready(155_190_723L),
                                coverThumbnailState = StorageState.Ready(64_190_723L),
                                // A4: pin the settled state, not the cold-start synthetic default —
                                // key() is the only consumer, so this has no visual effect here.
                                settingsLoaded = true,
                                // Golden-stability discipline (settings-about-plan Approach): this
                                // is a hand-written golden, not a @Preview, so it's easy to miss —
                                // explicit literals here, never the live BuildConfig defaults,
                                // stop this golden from re-rendering (and churning) the real git
                                // SHA on every commit.
                                versionName = "1.0.6",
                                versionCode = 142,
                                buildType = "release",
                                gitSha = "a1b2c3d4",
                            ),
                        onEvent = {},
                    )
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
