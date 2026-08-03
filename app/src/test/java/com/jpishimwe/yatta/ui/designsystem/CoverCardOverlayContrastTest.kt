package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.roborazzi.setYattaGoldenContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/**
 * The proof, not the pin (finding F2 / polish-20). [CoverScrimTest] locks the two alpha tokens'
 * pure math and the goldens in `roborazzi/CoverCardGoldenTest.kt` freeze one rendering of the
 * result, but neither actually samples a composited pixel. This test does: it renders a real
 * [CoverCard] over pure-white artwork — the worst case the design review flagged, and one manga
 * covers with white gutters/backgrounds hit routinely — then asserts the WCAG contrast math
 * directly against every pixel the title could be drawn on.
 *
 * `title = ""` is deliberate: [CoverBottomStrip]'s `minLines` still reserves the title's line box
 * (one line, in overlay mode), so the scrim geometry sampled here is identical to a real
 * single-line title, but there are no white glyphs in the sample to skew it — every pixel inside
 * [CoverTitleTestTag]'s bounds is then scrim-over-white and can be asserted directly, rather than
 * averaging glyph and gap pixels together and hiding a local failure. A two-line title is sampled
 * no less strictly: the strip's gradient only deepens downward, so the first line is always its
 * lightest point.
 *
 * Captures via Roborazzi's own [captureRoboImage] rather than `androidx.compose.ui.test
 * .captureToImage()` (the plan's original recipe): the latter's `forceRedraw` waits on a
 * `ViewTreeObserver.OnDrawListener` that never fires under Robolectric here, timing out after
 * 2000 ms (`ComposeTimeoutException`) — confirmed empirically. `captureRoboImage` is the
 * AWT-canvas capture every other Roborazzi test in this suite already proves works under
 * [GraphicsMode.Mode.NATIVE]; `RoborazziTaskType.Record` forces it to actually write a bitmap
 * regardless of which Gradle task invoked `test` (plain `test` otherwise leaves it a no-op — see
 * `CoverCardGoldenTest`'s KDoc), and the temp file is a scratch artifact, never a committed golden.
 *
 * Runs in plain `./gradlew test` — unlike the Roborazzi goldens, there is no separate record/verify
 * step, so this gates every push through `ci.yml`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@OptIn(ExperimentalRoborazziApi::class)
class CoverCardOverlayContrastTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun everyPixelUnderAnOverlayTitleClearsAaOverWhiteArtwork() {
        // Pure white, not the paper-white the goldens use in roborazzi/CoverCardGoldenTest.kt — the
        // worst case, and the one the design review actually flagged.
        composeTestRule.setYattaGoldenContent(coverColor = 0xFFFFFFFF.toInt()) {
            CoverCard(
                // Must be non-null: a null coverPath makes CoverCard draw its surfaceVariant
                // placeholder instead of consulting the Coil stub, which is exactly how the
                // pre-existing CoverCardOverlayRailPreview golden missed F2 in the first place.
                coverPath = "stub",
                title = "",
                titleStyle = CoverTitleStyle.Overlay,
                modifier = Modifier.width(CoverCardMinWidth),
            )
        }

        val boundsDp =
            composeTestRule
                .onNodeWithTag(CoverTitleTestTag, useUnmergedTree = true)
                .getBoundsInRoot()

        val tempFile = File.createTempFile("cover_card_overlay_contrast", ".png")
        try {
            composeTestRule
                .onRoot()
                .captureRoboImage(
                    file = tempFile,
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )

            val image = ImageIO.read(tempFile)
            val density = composeTestRule.density

            val left = with(density) { boundsDp.left.toPx() }.roundToInt().coerceIn(0, image.width)
            val right =
                with(
                    density,
                ) { boundsDp.right.toPx() }.roundToInt().coerceIn(0, image.width)
            val top = with(density) { boundsDp.top.toPx() }.roundToInt().coerceIn(0, image.height)
            val bottom =
                with(density) { boundsDp.bottom.toPx() }.roundToInt().coerceIn(0, image.height)

            // A silently-zero-area rect would make the loop below vacuously pass.
            assertTrue(
                "title bounds must be non-empty, got x=$left..$right y=$top..$bottom",
                right > left && bottom > top,
            )

            var minRatio = Float.MAX_VALUE
            for (y in top until bottom) {
                for (x in left until right) {
                    val argb = image.getRGB(x, y)
                    val pixel =
                        Color(
                            red = ((argb shr 16) and 0xFF) / 255f,
                            green = ((argb shr 8) and 0xFF) / 255f,
                            blue = (argb and 0xFF) / 255f,
                        )
                    val ratio = contrastRatio(Color.White, pixel)
                    if (ratio < minRatio) minRatio = ratio
                }
            }

            assertTrue(
                "every overlay-title pixel must clear WCAG AA (4.5:1) for white text over pure " +
                    "white artwork; worst measured was $minRatio:1",
                minRatio >= 4.5f,
            )
        } finally {
            tempFile.delete()
        }
    }
}
