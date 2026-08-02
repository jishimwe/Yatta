package com.jpishimwe.yatta.roborazzi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.comic.ComicSheetContent
import com.jpishimwe.yatta.ui.comic.ComicSheetMode
import com.jpishimwe.yatta.ui.comic.ComicSheetUiState
import com.jpishimwe.yatta.ui.comic.fakeLoadedState
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written screen goldens for `ComicSheetContent`'s view and edit modes (test-layer-plan.md
 * Task 1) — the generated preview sweep already records these at the 320x470 wrap default
 * (`ComicSheetContentPreviewKt.ComicSheetContentViewPreview.png` etc.), which is a reasonable
 * proxy for a bottom sheet's *content* since it's already intrinsically-sized rather than
 * `fillMaxSize`-stretched. Pinned here at tablet landscape and phone anyway because `ComicSheet`'s
 * enclosing `GlassSheet` clamps to `MaxContentWidth`, so the sheet's actual on-device width differs
 * from the wrap default in a way worth a real regression net for.
 *
 * Reuses [fakeLoadedState] from `ComicSheetContentPreview.kt` (elevated to `internal` for this)
 * rather than inventing parallel test data, and mirrors that file's flat dark-background stand-in
 * for `GlassSheet`'s live-glass fill.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ComicSheetGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun view_tabletLandscape() = capture(ComicSheetMode.View)

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun view_phone() = capture(ComicSheetMode.View)

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun edit_tabletLandscape() = capture(ComicSheetMode.Edit)

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun edit_phone() = capture(ComicSheetMode.Edit)

    /**
     * [ComicSheetUiState.Error] (task 8, polish-18) — the sheet's actionable error state
     * (`ComicSheetEvent.Retry`), one of Layer 5's named-but-unbuilt gaps
     * (test-layer-plan.md task 5b / design doc "Planned suites not yet written"). Only one size
     * class: this state is a short, centred message + button, not layout-sensitive the way the
     * grid/hero states are.
     */
    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun error_tabletLandscape() {
        composeTestRule.setYattaGoldenContent {
            ComicSheetContent(
                uiState = ComicSheetUiState.Error,
                onEvent = {},
                onDismiss = {},
                paletteCache = CoverPaletteCache(),
                modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun capture(mode: ComicSheetMode) {
        composeTestRule.setYattaGoldenContent {
            ComicSheetContent(
                uiState = fakeLoadedState(mode = mode),
                onEvent = {},
                onDismiss = {},
                paletteCache = CoverPaletteCache(),
                modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
