package com.jpishimwe.yatta.roborazzi

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.model.GrantLossCause
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.ui.settings.SettingsLibrarySection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pins the mixed-health list: one reachable root beside one that lost its SAF grant
 * ([[saf-grant-recovery-plan]] D3/D5). The pairing is the point — multi-root means a dead root must
 * carry its own notice and recovery action without the healthy row changing at all, and a golden is
 * the cheapest way to keep the two from drifting into looking alike.
 *
 * Mirrors `SettingsSheetGoldenTest`'s flat dark stand-in for the live-glass fill. Formerly
 * `ManageLibrariesSheetGoldenTest`, before the Library group folded into the settings sheet
 * (Pass 3, #34) — this pins the relocated [SettingsLibrarySection] directly, outside its sheet
 * chrome, the same way this file's sibling goldens pin their own sections.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingsLibrarySectionGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun tabletLandscape() = capture()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun phone() = capture()

    private fun capture() {
        val healthy =
            Library(
                id = 1L,
                rootUri = "content://com.android.externalstorage.documents/tree/primary%3AComics",
                displayName = "Comics",
                addedAt = 0L,
            )
        val grantless =
            Library(
                id = 2L,
                rootUri = "content://com.android.externalstorage.documents/tree/primary%3AManga",
                displayName = "Manga",
                addedAt = 0L,
            )

        composeTestRule.setYattaGoldenContent {
            Surface(color = Color(0xFF1A1B1F), modifier = Modifier.fillMaxSize()) {
                SettingsLibrarySection(
                    libraries = listOf(healthy, grantless),
                    libraryStats =
                        mapOf(
                            1L to LibraryStats(comicCount = 128, seriesCount = 14),
                            2L to LibraryStats(comicCount = 27, seriesCount = 1),
                        ),
                    libraryHealth =
                        mapOf(
                            1L to LibraryHealth.Healthy,
                            2L to
                                LibraryHealth.GrantMissing(
                                    GrantLossCause.RestoredFromBackup,
                                ),
                        ),
                    relinkError = null,
                    onRescanLibrary = {},
                    onRescanAllLibraries = {},
                    onRelinkLibrary = {},
                    onRemoveLibrary = {},
                    onAddLibraryRoot = {},
                    scrollState = rememberScrollState(),
                    scrollContainerCoordinates = null,
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
