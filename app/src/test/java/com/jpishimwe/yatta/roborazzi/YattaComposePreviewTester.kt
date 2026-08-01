package com.jpishimwe.yatta.roborazzi

import androidx.compose.runtime.CompositionLocalProvider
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

/**
 * A flat, obviously-synthetic brand-orange fill standing in for every cover/thumbnail
 * `AsyncImage` during Roborazzi capture (test-layer-plan.md Task 2 / Layer 5d). Without this,
 * Coil's default preview-mode behaviour runs the real singleton [coil3.ImageLoader] — which is
 * both nondeterministic across machines (network, disk cache) and, when it inevitably fails to
 * resolve a local `content://` cover URI under Robolectric, falls back to a drawable that reads
 * as "real" rather than "synthetic". The color is the same accent orange as `YattaAccent` in
 * `ui/theme/Color.kt` (kept private there, so re-stated as a literal here) — recognizably
 * on-brand rather than an arbitrary test color.
 */
private const val YATTA_PREVIEW_COVER_COLOR = 0xFFFF6B35.toInt()

@OptIn(ExperimentalCoilApi::class)
val YattaPreviewAsyncImageHandler: AsyncImagePreviewHandler =
    AsyncImagePreviewHandler { _ -> ColorImage(color = YATTA_PREVIEW_COVER_COLOR) }

/**
 * Wires [YattaPreviewAsyncImageHandler] into every generated `@Preview` Robolectric test.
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
 * .Capturer], which wraps the previewed content in [CompositionLocalProvider] immediately before
 * capture instead of calling `parameter.preview()` directly.
 *
 * Also forces [LocalInspectionMode] to `true`. This turned out to be load-bearing, not cosmetic:
 * Coil3's `AsyncImage` only consults [LocalAsyncImagePreviewHandler] when
 * `LocalInspectionMode.current` is true (`coil3.compose.internal.previewHandler()`) — confirmed by
 * reading Coil's source, then confirmed empirically here by temporarily giving a preview fixture a
 * real `coverThumbPath` and observing the golden was byte-identical with and without the handler
 * installed until this was added. Roborazzi's own preview-scanner support deliberately leaves
 * `LocalInspectionMode` at its Compose default of `false` ("to maintain higher fidelity" per its own
 * KDoc), but Android Studio's actual `@Preview` renderer always sets it `true` — so forcing it here
 * makes captured goldens match what a developer would actually see in the preview pane, which is the
 * whole point of this test layer. Nothing else in this codebase currently branches on
 * [LocalInspectionMode], so this has no other effect.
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
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalAsyncImagePreviewHandler provides YattaPreviewAsyncImageHandler,
                    ) {
                        parameter.preview()
                    }
                }
            },
    )
