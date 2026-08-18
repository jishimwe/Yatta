package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.roborazzi.YattaDeviceQualifiers
import com.jpishimwe.yatta.ui.theme.YattaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val ROW_ANCHOR_KEY = "chained-row"

/**
 * Regression coverage grown out of investigating #58, covering the one structural wrinkle
 * [AnchoredGlassSheetOcclusionTest] doesn't: PageActionsSheet-style chained anchoring, where a row
 * inside sheet A opens sheet B (anchored to that row) and dismisses A in the same click — exactly
 * `PageActionsSheet`'s "Report a problem" row. Confirms that once B is the only entry left on the
 * stack (steady state, well after A's exit animation finished, and after A's row — and the
 * [Modifier.modalAnchor] key B's anchor was resolved from — has left composition), taps inside B
 * still don't reach the "reader page" behind everything. #58 did not reproduce on the real device
 * either (Tab S11 Ultra, ae9d807); this closes off the chained-dismissal race as a cause.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
class ChainedAnchorOcclusionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tapInsideChainedSheet_doesNotReachPageBehindIt_afterFirstSheetFinishesClosing() {
        composeTestRule.setContent {
            YattaTheme {
                GlassModalHost {
                    var pageTapped by remember { mutableStateOf(false) }
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clickable { pageTapped = true },
                    )
                    Text(if (pageTapped) "page:tapped" else "page:untapped")

                    var showA by remember { mutableStateOf(true) }
                    var showB by remember { mutableStateOf(false) }

                    if (showA) {
                        GlassSheet(
                            onDismiss = { showA = false },
                            anchor = ModalAnchor.Fixed(Rect(20f, 20f, 60f, 60f)),
                        ) {
                            val dismiss = modalDismiss({ showA = false })
                            Text(
                                text = "Report a problem row",
                                modifier =
                                    Modifier
                                        .testTag("open_b_row")
                                        .modalAnchor(ROW_ANCHOR_KEY)
                                        .clickable {
                                            showB = true
                                            dismiss()
                                        },
                            )
                        }
                    }

                    if (showB) {
                        GlassSheet(
                            onDismiss = { showB = false },
                            anchor = ModalAnchor.Live(ROW_ANCHOR_KEY),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(200.dp)
                                        .background(Color.Red)
                                        .testTag("sheet_b_content"),
                            ) {
                                Text("Sheet B content")
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("open_b_row").performClick()
        // Let A's exit animation and B's entry animation fully settle (steady state).
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sheet_b_content").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("page:untapped").assertIsDisplayed()
    }
}
