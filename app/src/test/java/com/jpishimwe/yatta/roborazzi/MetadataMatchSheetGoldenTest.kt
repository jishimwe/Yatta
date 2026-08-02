package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.library.fakeSeries
import com.jpishimwe.yatta.ui.metadata.MetadataMatchSheetContent
import com.jpishimwe.yatta.ui.metadata.MetadataMatchUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written golden for `MetadataMatchSheetContent` — the "Find metadata" search step (task
 * 5b's "match mode" gap; the other half, match mode on the series-detail grid, is a state of
 * `SeriesDetailScreenContent` and lives in `SeriesDetailScreenGoldenTest`).
 *
 * Unlike `ComicSheetGoldenTest`/`SettingsSheetGoldenTest`, this composable is **self-registering**
 * (`YattaActionSheet` → `YattaBottomSheet` → `GlassModalController.push`) rather than a pure body
 * meant to be wrapped externally — see its own KDoc. Calling it directly under
 * [setYattaGoldenContent] therefore renders the *real* `GlassSheet` container (scrim, live-glass
 * material), not a flat-background stand-in.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MetadataMatchSheetGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun result(
        id: String,
        title: String,
        year: Int?,
    ) = SeriesMetadata(
        id = id,
        title = title,
        coverUrl = null,
        year = year,
        author = "Author Name",
        artist = "Artist Name",
        status = "Ongoing",
        demographic = "Shounen",
        summary = "A short summary of the series, long enough to wrap onto a second line.",
    )

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun results_tabletLandscape() = captureResults()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun results_phone() = captureResults()

    private fun captureResults() {
        val results =
            listOf(
                result("manga-1", "Fake Series", 2019),
                result("manga-2", "Fake Series: Deluxe Edition", 2022),
                result("manga-3", "Fake Series Zero", 2015),
            )
        composeTestRule.setYattaGoldenContent {
            MetadataMatchSheetContent(
                uiState =
                    MetadataMatchUiState.Search(
                        query = "Fake Series",
                        results = results,
                        preselectedId = "manga-1",
                    ),
                localSeries = fakeSeries(0),
                onEvent = {},
                onDismiss = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
