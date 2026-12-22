package com.jpishimwe.yatta.roborazzi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.github.takahirom.roborazzi.AndroidComposePreviewTester
import com.github.takahirom.roborazzi.ComposePreviewTester
import com.github.takahirom.roborazzi.ComposePreviewTester.TestParameter.JUnit4TestParameter.AndroidPreviewJUnit4TestParameter
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion

/**
 * A flat, obviously-synthetic brand-orange fill standing in for every cover/thumbnail
 * `AsyncImage` during Roborazzi capture (test-layer-plan.md Task 2 / Layer 5d) — the default color
 * every hand-written golden and the generated preview sweep renders against. The color is the same
 * accent orange as `YattaAccent` in `ui/theme/Color.kt` (kept private there, so re-stated as a
 * literal here) — recognizably on-brand rather than an arbitrary test color.
 *
 * `internal`, not `private`: polish-20's [CoverCardGoldenTest] and [CoverCardOverlayContrastTest]
 * both need to stand a [CoverCard] in front of a *different* fill ([YattaPreviewLightCoverColor] /
 * pure white) than this default, so the color has to be a value other test classes can name.
 */
internal val YattaPreviewCoverColor = 0xFFFF6B35.toInt()

/**
 * A near-white paper fill — what a scanned manga cover's background actually looks like, and the
 * case finding F2 (polish-20) went invisible against. The brand orange above already carries
 * enough contrast of its own to hide a scrim bug, so it can't stand in for "light artwork."
 */
internal val YattaPreviewLightCoverColor = 0xFFFAF8F5.toInt()

/**
 * Builds a Coil preview handler that resolves every `AsyncImage` to a flat [color] fill, standing
 * in for the real singleton [coil3.ImageLoader] during Roborazzi capture. Without this, Coil's
 * default preview-mode behaviour runs the real loader — which is both nondeterministic across
 * machines (network, disk cache) and, when it inevitably fails to resolve a local `content://`
 * cover URI under Robolectric, falls back to a drawable that reads as "real" rather than
 * "synthetic".
 *
 * A function rather than a fixed `val` (polish-20 Task 3) so the same mechanism can seed either the
 * default brand-orange stub ([YattaPreviewCoverColor]) or a specific artwork color a test needs to
 * stand a component in front of, e.g. [YattaPreviewLightCoverColor].
 */
@OptIn(ExperimentalCoilApi::class)
fun yattaPreviewAsyncImageHandler(color: Int): AsyncImagePreviewHandler =
    AsyncImagePreviewHandler { _ -> ColorImage(color = color) }

/**
 * The Coil-determinism piece shared by the generated preview sweep ([YattaComposePreviewTester],
 * below) and the hand-written `*GoldenTest.kt` screen goldens under `roborazzi/` (test-layer-plan.md
 * Task 1) — extracted here so the two call sites can't drift apart, per that task's explicit
 * "extract the shared piece rather than duplicating it."
 *
 * Forces [LocalInspectionMode] to `true` alongside [LocalAsyncImagePreviewHandler]. This is
 * load-bearing, not cosmetic: Coil3's `AsyncImage` only consults
 * [LocalAsyncImagePreviewHandler] when `LocalInspectionMode.current` is true
 * (`coil3.compose.internal.previewHandler()`) — confirmed by reading Coil's source, then
 * confirmed empirically by temporarily giving a preview fixture a real `coverThumbPath` and
 * observing the golden was byte-identical with and without the handler installed until this was
 * added.
 *
 * [coverColor] defaults to [YattaPreviewCoverColor] so the eight existing call sites — trailing
 * lambda, no color argument — keep compiling and rendering unchanged (polish-20 Task 3).
 */
@OptIn(ExperimentalCoilApi::class)
@Composable
fun YattaDeterministicPreviewContent(
    coverColor: Int = YattaPreviewCoverColor,
    content: @Composable () -> Unit,
) {
    // remember(coverColor), not inline in the CompositionLocalProvider call below, so the handler
    // isn't reallocated on every recomposition.
    val handler = remember(coverColor) { yattaPreviewAsyncImageHandler(coverColor) }
    // LocalReducedMotion = true freezes infinite hero drift (HeroGround) and timed hero
    // transitions (HeroCarousel, HeroFactLine) so Roborazzi captures are deterministic across runs.
    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalAsyncImagePreviewHandler provides handler,
        LocalReducedMotion provides true,
        content = content,
    )
}

/**
 * Wires [yattaPreviewAsyncImageHandler] into every generated `@Preview` Robolectric test, seeded
 * with [YattaPreviewCoverColor] — the generated sweep never asks for a different color, so none of
 * its 41 goldens move (polish-20 Task 3).
 *
 * This is Roborazzi's designed extension point for exactly this problem: a custom
 * [ComposePreviewTester], installed via `roborazzi.generateComposePreviewRobolectricTests
 * .testerQualifiedClassName` in `app/build.gradle.kts` (paired with
 * `useScanOptionParametersInTester = true`, required whenever `includePrivatePreviews` is set
 * alongside a custom tester — see Roborazzi's own validation in
 * `AndroidGeneratePreviewTestsConfigurator`). Preferred over gating a
 * `CompositionLocalProvider` inside `YattaTheme` on `LocalInspectionMode` because that would put
 * a test-only concern into production code (Task 2's explicitly second-choice fallback).
 *
 * Delegates scanning, activity lifecycle and file naming entirely to Roborazzi's own
 * [AndroidComposePreviewTester] — the only thing overridden is the [AndroidComposePreviewTester
 * .Capturer], which wraps the previewed content in [YattaDeterministicPreviewContent] immediately
 * before capture instead of calling `parameter.preview()` directly. See that function's KDoc for
 * why forcing [LocalInspectionMode] is load-bearing rather than cosmetic — Roborazzi's own
 * preview-scanner support deliberately leaves it at Compose's default of `false` ("to maintain
 * higher fidelity" per its own KDoc), but Android Studio's actual `@Preview` renderer always sets
 * it `true`, so forcing it here makes captured goldens match what a developer would actually see
 * in the preview pane — the whole point of this test layer.
 */
@OptIn(ExperimentalRoborazziApi::class, ExperimentalCoilApi::class)
class YattaComposePreviewTester :
    ComposePreviewTester<AndroidPreviewJUnit4TestParameter> by AndroidComposePreviewTester(
        capturer =
            AndroidComposePreviewTester.Capturer { parameter ->
                captureRoboImage(
                    filePath = parameter.filePath,
                    roborazziOptions = parameter.roborazziOptions,
                    roborazziComposeOptions = parameter.roborazziComposeOptions,
                ) {
                    YattaDeterministicPreviewContent {
                        parameter.preview()
                    }
                }
            },
    )
