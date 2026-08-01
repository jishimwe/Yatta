package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Layer 0b proof-of-life for the Robolectric/Roborazzi wiring — and the answer to the plan's
 * unknown #1 (test-layer-plan.md, Layer 0 "Haze under Robolectric"): does [floatingGlassSurface]'s
 * `RenderEffect`-based blur ([FloatingGlassPanel] over a colourful backdrop tagged with
 * [dev.chrisbanes.haze.hazeSource]) actually render under Robolectric Native Graphics, or does it
 * silently fall back to an unblurred fill? Answered by eye, on the recorded PNG, not inferred from
 * the absence of an exception — Robolectric can render a `RenderEffect` call without throwing while
 * still not compositing the blur.
 *
 * [GraphicsMode.Mode.NATIVE] is required for Roborazzi's screenshots to be meaningful — the default
 * legacy shadow graphics mode does not produce real pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassSurfaceSmokeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun glassPanelOverColorfulBackdrop() {
        composeTestRule.setContent {
            YattaTheme {
                val hazeState = rememberHazeState()
                Box(
                    modifier =
                        Modifier
                            .size(width = 360.dp, height = 240.dp)
                            .testTag("glass_smoke_root"),
                ) {
                    // A high-contrast striped backdrop so blur (or its absence) is unambiguous by
                    // eye — a flat backdrop can't distinguish "blurred" from "not blurred".
                    Column(modifier = Modifier.fillMaxSize().hazeSource(state = hazeState)) {
                        repeat(6) { index ->
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .background(
                                            if (index % 2 ==
                                                0
                                            ) {
                                                Color(0xFFE53935)
                                            } else {
                                                Color(0xFFFDD835)
                                            },
                                        ),
                            )
                        }
                    }

                    FloatingGlassPanel(
                        hazeState = hazeState,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    ) {
                        Text(
                            text = "Glass smoke test",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("glass_smoke_root").captureRoboImage()
    }
}
