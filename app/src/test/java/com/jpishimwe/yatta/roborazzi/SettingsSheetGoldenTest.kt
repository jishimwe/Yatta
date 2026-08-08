package com.jpishimwe.yatta.roborazzi

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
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
 * rationale as `ComicSheetGoldenTest`: the sheet's content is intrinsically sized, so the preview
 * sweep's wrap-default golden is a reasonable proxy, but the enclosing `GlassSheet`'s
 * `MaxContentWidth` clamp still makes the real on-device width worth pinning at the primary
 * qualifier and at phone. Mirrors `SettingsSheetContentPreview`'s flat dark-background stand-in for
 * the live-glass fill and its exact fixture values.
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
                SettingsSheetContent(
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
                        ),
                    onEvent = {},
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
