package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.roborazzi.YattaDeviceQualifiers
import com.jpishimwe.yatta.ui.theme.YattaTheme
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression coverage grown out of investigating #58 (a reported tap-leak from `ReportProblemSheet`
 * through to the reader page beneath it). [GlassModalHost]'s own KDoc claims "touch is naturally
 * blocked by the modal's own full-size scrim sitting above it in z-order," but that claim had no
 * test — this closes that gap for [AnchoredGlassSheet] specifically (the no-scrim, invisible-tap-
 * catcher shell [GlassSheet] dispatches to for an anchored panel at non-Compact width), against a
 * background that mirrors the reader page as closely as a JVM test can: telephoto's real
 * `zoomable()` plus a `PointerEventPass.Initial` detector standing in for `PageImageSurface`'s
 * `detectCrossAxisGesture` (`ReaderPage.kt`), which explicitly pre-empts telephoto's Main-pass tap
 * detector — the one Initial-pass wrinkle in the real reader that a plain `clickable()` background
 * wouldn't exercise. On the real device (Tab S11 Ultra, ae9d807) #58 did not reproduce either; this
 * test passing is confirmation, not just a guess, that the occlusion mechanism itself is sound.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
class AnchoredGlassSheetOcclusionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tapInsideAnchoredSheet_doesNotReachZoomablePageBehindIt() {
        composeTestRule.setContent {
            YattaTheme {
                GlassModalHost {
                    var pageToggled by remember { mutableStateOf(false) }
                    val zoomableState = rememberZoomableState()
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    // Mirrors detectCrossAxisGesture's Initial-pass pre-emption.
                                    while (true) {
                                        awaitPointerEventScope {
                                            awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Initial,
                                            )
                                        }
                                    }
                                }.zoomable(
                                    state = zoomableState,
                                    onClick = { pageToggled = true },
                                ),
                    )
                    Text(if (pageToggled) "page:tapped" else "page:untapped")

                    val anchorRect = Rect(left = 50f, top = 90f, right = 92f, bottom = 130f)
                    GlassSheet(
                        onDismiss = {},
                        anchor = ModalAnchor.Fixed(anchorRect),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(200.dp)
                                    .background(Color.Red)
                                    .testTag("sheet_content"),
                        ) {
                            Text("Anchored panel content")
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sheet_content").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("page:untapped").assertIsDisplayed()
    }
}
