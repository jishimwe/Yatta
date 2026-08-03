package com.jpishimwe.yatta.roborazzi

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The composition root shared by every hand-written screen golden (test-layer-plan.md Task 1,
 * the `*GoldenTest.kt` files under `roborazzi/`) — mirrors the app's real root
 * (`YattaApp`/`YattaNavHost`):
 * [YattaTheme] then [GlassModalHost]. Several `*Content` composables call
 * `requireGlassModalController()` (`ui/designsystem/GlassModalController.kt:136-139`) and throw
 * without the host, so this isn't optional scaffolding — it's what makes those screens renderable
 * at all under Robolectric.
 *
 * Also threads through [YattaDeterministicPreviewContent] — the same Coil-determinism piece the
 * generated preview sweep uses ([YattaComposePreviewTester]) — so cover/thumbnail `AsyncImage`
 * calls resolve to a synthetic fill in hand-written goldens as they do in preview-sweep goldens,
 * instead of hitting the real [coil3.ImageLoader]. [coverColor] defaults to
 * [YattaPreviewCoverColor]'s brand orange but a caller can pass [YattaPreviewLightCoverColor] (or
 * any other fill) to stand a component in front of different artwork — polish-20's
 * [CoverCardGoldenTest] and [CoverCardOverlayContrastTest] both do.
 */
fun ComposeContentTestRule.setYattaGoldenContent(
    coverColor: Int = YattaPreviewCoverColor,
    content: @Composable () -> Unit,
) {
    setContent {
        YattaDeterministicPreviewContent(coverColor = coverColor) {
            YattaTheme {
                GlassModalHost {
                    content()
                }
            }
        }
    }
}
