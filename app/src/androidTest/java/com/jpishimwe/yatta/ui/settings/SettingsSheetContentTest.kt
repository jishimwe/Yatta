package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.GrantLossCause
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Settings is the app's only surface where a control's whole purpose is to emit an event — a toggle
 * that renders correctly but reports nothing is indistinguishable from a working one by eye, which
 * is exactly what this suite exists to catch.
 */
@RunWith(AndroidJUnit4::class)
class SettingsSheetContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<SettingsEvent>()

    private fun setContent(uiState: SettingsUiState = SettingsUiState(settingsLoaded = true)) {
        compose.setYattaContent {
            SettingsSheetContent(uiState = uiState, onEvent = { events += it })
        }
    }

    @Test
    fun showsAllSixSectionGroups() {
        setContent()

        // #76: the sheet's viewport fits about four of these at once, so each label must be
        // scrolled to in turn — asserting them all simultaneously tests the viewport, not the
        // content.
        compose
            .onNodeWithText(string(R.string.settings_section_library))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_section_storage))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_section_reading))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_section_metadata))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_section_appearance))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_section_about))
            .performScrollTo()
            .assertIsDisplayed()
    }

    /** Title language used to carry a section-sized [com.jpishimwe.yatta.ui.designsystem.SheetGroupLabel]
     * of its own, then moved to a row under Reading. #35 gives it a real section again — Metadata —
     * shared with the write-consent toggle, since both describe how Yatta treats your metadata. */
    @Test
    fun titleLanguageIsARowUnderMetadataNotReading() {
        setContent()

        assertEquals(
            "the sheet should have exactly six section headings",
            6,
            compose
                .onAllNodes(
                    hasText(string(R.string.settings_section_library)) or
                        hasText(string(R.string.settings_section_storage)) or
                        hasText(string(R.string.settings_section_reading)) or
                        hasText(string(R.string.settings_section_metadata)) or
                        hasText(string(R.string.settings_section_appearance)) or
                        hasText(string(R.string.settings_section_about)),
                ).fetchSemanticsNodes()
                .size,
        )
        // The row label is present and is the visible name of the control (it reaches TalkBack too,
        // as the segmented control's groupName).
        compose.onNodeWithText(string(R.string.settings_title_language)).assertIsDisplayed()
    }

    /** #34: the Library group folded in from the standalone `ManageLibrariesSheet` — these tests
     * cover only its own wiring into this screen's events; row rendering/health formatting is
     * exercised more deeply where the section lived before. */
    @Test
    fun tappingAddAnotherFolderEmitsAddLibraryRoot() {
        compose.setYattaContent {
            SettingsSheetContent(
                uiState = SettingsUiState(settingsLoaded = true),
                onEvent = { events += it },
                libraries = listOf(fakeLibrary(id = 1L)),
            )
        }

        compose.onNodeWithText(string(R.string.manage_libraries_add)).performClick()
        compose.waitForIdle()

        assertTrue(
            "tapping Add another folder should emit AddLibraryRoot, got $events",
            events.contains(SettingsEvent.AddLibraryRoot),
        )
    }

    @Test
    fun tappingRescanAllEmitsRescanAllLibraries() {
        compose.setYattaContent {
            SettingsSheetContent(
                uiState = SettingsUiState(settingsLoaded = true),
                onEvent = { events += it },
                libraries = listOf(fakeLibrary(id = 1L)),
            )
        }

        compose.onNodeWithText(string(R.string.settings_library_rescan_all)).performClick()
        compose.waitForIdle()

        assertTrue(
            "tapping Rescan all should emit RescanAllLibraries, got $events",
            events.contains(SettingsEvent.RescanAllLibraries),
        )
    }

    @Test
    fun grantMissingRootShowsItsNoticeAndReconnectEmitsRelinkLibrary() {
        val grantless = fakeLibrary(id = 2L, displayName = "Manga")
        compose.setYattaContent {
            SettingsSheetContent(
                uiState = SettingsUiState(settingsLoaded = true),
                onEvent = { events += it },
                libraries = listOf(grantless),
                libraryHealth =
                    mapOf(2L to LibraryHealth.GrantMissing(GrantLossCause.RestoredFromBackup)),
            )
        }

        compose
            .onNodeWithText(string(R.string.manage_libraries_health_restored))
            .assertIsDisplayed()

        compose.onNodeWithText(string(R.string.manage_libraries_relink)).performClick()
        compose.waitForIdle()

        val relinks = events.filterIsInstance<SettingsEvent.RelinkLibrary>()
        assertEquals(
            "Reconnect should report the grant-missing library, got $events",
            grantless.id,
            relinks.lastOrNull()?.library?.id,
        )
    }

    @Test
    fun requestingRemovalShowsConfirmStripAndConfirmingEmitsRemoveLibrary() {
        val library = fakeLibrary(id = 3L, displayName = "Comics")
        compose.setYattaContent {
            SettingsSheetContent(
                uiState = SettingsUiState(settingsLoaded = true),
                onEvent = { events += it },
                libraries = listOf(library),
            )
        }

        compose
            .onNodeWithContentDescription(string(R.string.manage_libraries_remove_desc))
            .performClick()
        compose.waitForIdle()
        compose
            .onNodeWithText(string(R.string.manage_libraries_remove_confirm_action))
            .assertIsDisplayed()

        compose
            .onNodeWithText(string(R.string.manage_libraries_remove_confirm_action))
            .performClick()
        compose.waitForIdle()

        assertTrue(
            "confirming removal should emit RemoveLibrary(3), got $events",
            events.contains(SettingsEvent.RemoveLibrary(3L)),
        )
    }

    @Test
    fun clearingThePageCacheEmitsClearPageCache() {
        setContent(
            SettingsUiState(
                pageCacheState = StorageState.Ready(12L * 1024 * 1024),
                coverThumbnailState = StorageState.Ready(1L * 1024 * 1024),
            ),
        )

        compose
            .onNodeWithContentDescription(
                string(R.string.settings_storage_clear_page_cache_desc),
            ).performClick()
        compose.waitForIdle()

        assertTrue(
            "Clearing the page cache row should emit ClearPageCache, got $events",
            events.contains(SettingsEvent.ClearPageCache),
        )
    }

    /** The two Clear buttons show the same word and must not announce the same thing — a screen
     * reader hearing "Clear, button" twice cannot tell the free recovery tool from the one that
     * blanks every cover in the library. */
    @Test
    fun theTwoClearButtonsAnnounceDistinctly() {
        setContent(
            SettingsUiState(
                pageCacheState = StorageState.Ready(12L * 1024 * 1024),
                coverThumbnailState = StorageState.Ready(64L * 1024 * 1024),
            ),
        )

        compose
            .onNodeWithContentDescription(string(R.string.settings_storage_clear_page_cache_desc))
            .assertIsDisplayed()
        compose
            .onNodeWithContentDescription(
                string(R.string.settings_storage_clear_cover_thumbnails_desc),
            ).assertIsDisplayed()
    }

    @Test
    fun clearingCoverThumbnailsRequiresConfirmationThenEmitsClearCoverThumbnails() {
        setContent(
            SettingsUiState(
                pageCacheState = StorageState.Ready(12L * 1024 * 1024),
                coverThumbnailState = StorageState.Ready(64L * 1024 * 1024),
            ),
        )

        compose
            .onNodeWithContentDescription(
                string(R.string.settings_storage_clear_cover_thumbnails_desc),
            ).performClick()
        compose.waitForIdle()

        assertTrue(
            "Clear alone (before confirming) must not clear anything yet, got $events",
            events.isEmpty(),
        )

        compose
            .onNodeWithText(string(R.string.settings_storage_cover_thumbnails_confirm_action))
            .performClick()
        compose.waitForIdle()

        assertTrue(
            "Confirming should emit ClearCoverThumbnails, got $events",
            events.contains(SettingsEvent.ClearCoverThumbnails),
        )
    }

    /** #20: `settingsLoaded` flips exactly once, false→true, when the synthetic cold-start default
     * is replaced by the settled DataStore value. The sheet used to key its *entire* subtree on
     * that flip to suppress a control animation, which silently reset every child `remember` along
     * with it — including this confirm strip's own open/closed state. Regression guard: open the
     * strip, then drive the flip, and the strip must still be open on the other side of it. */
    @Test
    fun confirmStripStaysOpenAcrossTheSettingsLoadedFlip() {
        var uiState by
            mutableStateOf(
                SettingsUiState(
                    coverThumbnailState = StorageState.Ready(64L * 1024 * 1024),
                    settingsLoaded = false,
                ),
            )
        compose.setYattaContent {
            SettingsSheetContent(uiState = uiState, onEvent = { events += it })
        }

        compose
            .onNodeWithContentDescription(
                string(R.string.settings_storage_clear_cover_thumbnails_desc),
            ).performClick()
        compose.waitForIdle()
        compose
            .onNodeWithText(string(R.string.settings_storage_cover_thumbnails_confirm_action))
            .assertIsDisplayed()

        uiState = uiState.copy(settingsLoaded = true)
        compose.waitForIdle()

        compose
            .onNodeWithText(string(R.string.settings_storage_cover_thumbnails_confirm_action))
            .assertIsDisplayed()
    }

    /** Since task 2 the reading-direction pill is a `GlassSegmentedControl`: an unselected segment
     * renders no text at all, so this can no longer be found by its old short label — it announces
     * as "Reading direction, Right to left" instead (B1/C1). */
    @Test
    fun pickingRtlEmitsTheDirectionChange() {
        setContent(SettingsUiState(defaultReadingDirection = ReadingDirection.Ltr))

        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_reading_direction)}, " +
                    string(R.string.reader_direction_rtl_name),
            ).performClick()
        compose.waitForIdle()

        val directions = events.filterIsInstance<SettingsEvent.SetDefaultReadingDirection>()
        assertEquals(
            "selecting RTL should report exactly that, got $events",
            ReadingDirection.Rtl,
            directions.lastOrNull()?.direction,
        )
    }

    @Test
    fun selectedReadingDirectionSegmentReportsIsSelectedAndTheOtherDoesNot() {
        setContent(SettingsUiState(defaultReadingDirection = ReadingDirection.Ltr))

        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_reading_direction)}, " +
                    string(R.string.reader_direction_ltr_name),
            ).assertIsSelected()
        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_reading_direction)}, " +
                    string(R.string.reader_direction_rtl_name),
            ).assertIsNotSelected()
    }

    /** #36: mirrors [pickingRtlEmitsTheDirectionChange] for the new reading-mode default control. */
    @Test
    fun pickingWebtoonEmitsTheReadingModeChange() {
        setContent(SettingsUiState(defaultReadingMode = ReadingMode.Single))

        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_reading_mode)}, " +
                    string(R.string.reader_mode_webtoon),
            ).performClick()
        compose.waitForIdle()

        val modes = events.filterIsInstance<SettingsEvent.SetDefaultReadingMode>()
        assertEquals(
            "selecting Webtoon should report exactly that, got $events",
            ReadingMode.WebtoonVertical,
            modes.lastOrNull()?.mode,
        )
    }

    @Test
    fun selectedReadingModeSegmentReportsIsSelectedAndTheOthersDoNot() {
        setContent(SettingsUiState(defaultReadingMode = ReadingMode.WebtoonVertical))

        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_reading_mode)}, " +
                    string(R.string.reader_mode_webtoon),
            ).assertIsSelected()
        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_reading_mode)}, " +
                    string(R.string.reader_mode_single),
            ).assertIsNotSelected()
    }

    @Test
    fun pickingRomajiEmitsTheTitleLanguageChange() {
        setContent(SettingsUiState(titleLanguage = TitleLanguage.English))

        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_title_language)}, " +
                    string(R.string.settings_title_language_romaji),
            ).performClick()
        compose.waitForIdle()

        val languages = events.filterIsInstance<SettingsEvent.SetTitleLanguage>()
        assertEquals(
            "selecting Rōmaji should report exactly that, got $events",
            TitleLanguage.Romaji,
            languages.lastOrNull()?.language,
        )
    }

    @Test
    fun selectedTitleLanguageSegmentReportsIsSelectedAndTheOthersDoNot() {
        setContent(SettingsUiState(titleLanguage = TitleLanguage.Romaji))

        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_title_language)}, " +
                    string(R.string.settings_title_language_romaji),
            ).assertIsSelected()
        compose
            .onNodeWithContentDescription(
                "${string(R.string.settings_title_language)}, " +
                    string(R.string.settings_title_language_english),
            ).assertIsNotSelected()
    }

    /** D3/#33: read-only summary of the global page-filter default, plus a Reset button — this
     * suite only exercises the row's wiring (summary text, enabled state, Reset emits the event);
     * [pageFilterDefaultSummary]'s own field-by-field formatting is covered by its own unit tests. */
    @Test
    fun globalFilterDefaultRowShowsNoAdjustmentsWhenTheDefaultIsIdentity() {
        setContent(
            SettingsUiState(globalFilterDefault = PageFilterSpec.None, settingsLoaded = true),
        )

        compose
            .onNodeWithText(string(R.string.settings_filter_default_none))
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_filter_default_reset))
            .assertIsNotEnabled()
    }

    @Test
    fun globalFilterDefaultRowShowsTheActiveFieldsAndEnablesReset() {
        setContent(
            SettingsUiState(
                globalFilterDefault = PageFilterSpec(brightness = 0.2f, sharpen = true),
                settingsLoaded = true,
            ),
        )

        compose
            .onNodeWithText(
                "${string(R.string.filter_brightness)} +20%, ${string(R.string.filter_sharpen)}",
            ).assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_filter_default_reset))
            .assertIsEnabled()
    }

    @Test
    fun tappingResetEmitsResetGlobalFilterDefault() {
        setContent(
            SettingsUiState(
                globalFilterDefault = PageFilterSpec(sepia = true),
                settingsLoaded = true,
            ),
        )

        compose.onNodeWithText(string(R.string.settings_filter_default_reset)).performClick()
        compose.waitForIdle()

        assertTrue(
            "tapping Reset should emit ResetGlobalFilterDefault, got $events",
            events.contains(SettingsEvent.ResetGlobalFilterDefault),
        )
    }

    /** B2's regression guard: the reduce-motion row must be one node carrying `Role.Switch`'s
     * on/off state, not a Button-shaped announcement whose state lives only in supporting prose. */
    @Test
    fun reduceMotionRowIsASingleSwitchNodeReportingOn() {
        setContent(SettingsUiState(reduceMotion = true))

        compose.onNodeWithText(string(R.string.settings_reduce_motion_label)).assertIsOn()
    }

    @Test
    fun reduceMotionRowIsASingleSwitchNodeReportingOff() {
        setContent(SettingsUiState(reduceMotion = false))

        compose.onNodeWithText(string(R.string.settings_reduce_motion_label)).assertIsOff()
    }

    @Test
    fun reduceMotionRowReflectsItsCurrentState() {
        setContent(SettingsUiState(reduceMotion = true))

        compose
            .onNodeWithText(string(R.string.settings_reduce_motion_label))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_reduce_motion_on))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun togglingReduceMotionEmitsTheNewValue() {
        setContent(SettingsUiState(reduceMotion = false))

        compose
            .onNodeWithText(string(R.string.settings_reduce_motion_label))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        val toggles = events.filterIsInstance<SettingsEvent.SetReduceMotion>()
        assertTrue("toggling should emit SetReduceMotion, got $events", toggles.isNotEmpty())
    }

    /** #35's regression guard, mirroring [reduceMotionRowIsASingleSwitchNodeReportingOn]: the
     * write-consent row must be one node carrying `Role.Switch`'s on/off state. */
    @Test
    fun writeMetadataRowIsASingleSwitchNodeReportingOn() {
        setContent(SettingsUiState(writeMetadataToFiles = true))

        compose.onNodeWithText(string(R.string.settings_write_metadata_label)).assertIsOn()
    }

    @Test
    fun writeMetadataRowIsASingleSwitchNodeReportingOff() {
        setContent(SettingsUiState(writeMetadataToFiles = false))

        compose.onNodeWithText(string(R.string.settings_write_metadata_label)).assertIsOff()
    }

    @Test
    fun writeMetadataRowReflectsItsCurrentState() {
        setContent(SettingsUiState(writeMetadataToFiles = false))

        compose
            .onNodeWithText(string(R.string.settings_write_metadata_label))
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(string(R.string.settings_write_metadata_off))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun togglingWriteMetadataEmitsTheNewValue() {
        setContent(SettingsUiState(writeMetadataToFiles = true))

        compose
            .onNodeWithText(string(R.string.settings_write_metadata_label))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        val toggles = events.filterIsInstance<SettingsEvent.SetWriteMetadataToFiles>()
        assertTrue(
            "toggling should emit SetWriteMetadataToFiles, got $events",
            toggles.isNotEmpty(),
        )
    }

    /** The Licenses row is exactly the kind of control this suite exists to catch: a control that
     * renders correctly but reports nothing is indistinguishable from a working one by eye. */
    @Test
    fun tappingLicensesEmitsOpenLicenses() {
        setContent()

        compose
            .onNodeWithText(string(R.string.settings_about_licenses_label))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertTrue(
            "tapping Licenses should emit OpenLicenses, got $events",
            events.contains(SettingsEvent.OpenLicenses),
        )
    }

    /** crash-visibility-plan task 9: the Diagnostics row is a peer of Licenses under the same About
     * group — not a fifth section (see [showsAllFourSectionGroups] above, unchanged by this row). */
    @Test
    fun tappingDiagnosticsEmitsOpenCrashLogs() {
        setContent()

        compose
            .onNodeWithText(string(R.string.settings_about_diagnostics_label))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertTrue(
            "tapping Diagnostics should emit OpenCrashLogs, got $events",
            events.contains(SettingsEvent.OpenCrashLogs),
        )
    }

    @Test
    fun versionRowRendersTheComposedVersionString() {
        setContent(
            SettingsUiState(
                settingsLoaded = true,
                versionName = "1.0.6",
                versionCode = 142,
                buildType = "release",
                gitSha = "a1b2c3d4",
            ),
        )

        compose
            .onNodeWithText(
                string(R.string.settings_about_version_value, "1.0.6", 142, "release", "a1b2c3d4"),
            ).performScrollTo()
            .assertIsDisplayed()
    }

    /** finding D1/decision D7: the sheet must scroll, not clip, at large font scale. Constraining
     * the content to a short height stands in for `AnchoredGlassSheet`'s cap without needing a real
     * anchored/edge host in this test. */
    @Test
    fun lastGroupIsReachableAtLargeFontScaleEvenWhenHeightIsConstrained() {
        compose.setYattaContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                SettingsSheetContent(
                    uiState = SettingsUiState(),
                    onEvent = { events += it },
                    modifier = Modifier.height(300.dp),
                )
            }
        }

        compose
            .onNodeWithText(string(R.string.settings_about_licenses_label))
            .performScrollTo()
            .assertIsDisplayed()
    }

    /** #21: against `AnchoredGlassSheet`'s 0.7 height cap (~252 dp on a phone in landscape) the
     * confirm strip used to render entirely below the fold with nothing scrolling it into view.
     * 140 dp here — well short of that figure, not a roomy tablet window — is a deliberately
     * tighter constraint verified empirically (by reverting the fix locally) to actually clip the
     * strip on today's layout, where the two storage rows above it stay clear of that height so the
     * Clear tap itself doesn't need a scroll first: at 252 dp exactly this content already fit
     * without the fix, which would have made this test pass for the wrong reason.
     *
     * #76: #34's Library group sits above Storage in this same content now, so the Clear button
     * itself needs a [performScrollTo] to be reachable — but the confirm strip's own assertion
     * deliberately has no scrollTo of its own: that's the behaviour this test exists to prove, and
     * pre-scrolling to it would make the assertion pass for the wrong reason. */
    @Test
    fun openingTheConfirmStripScrollsItIntoViewAtAConstrainedHeight() {
        compose.setYattaContent {
            SettingsSheetContent(
                uiState =
                    SettingsUiState(
                        pageCacheState = StorageState.Ready(12L * 1024 * 1024),
                        coverThumbnailState = StorageState.Ready(64L * 1024 * 1024),
                        settingsLoaded = true,
                    ),
                onEvent = { events += it },
                modifier = Modifier.height(140.dp),
            )
        }

        compose
            .onNodeWithContentDescription(
                string(R.string.settings_storage_clear_cover_thumbnails_desc),
            ).performScrollTo()
            .performClick()
        compose.waitForIdle()

        compose
            .onNodeWithText(string(R.string.settings_storage_cover_thumbnails_confirm_action))
            .assertIsDisplayed()
    }

    private fun fakeLibrary(
        id: Long,
        displayName: String = "Comics",
    ) = Library(
        id = id,
        rootUri = "content://com.android.externalstorage.documents/tree/primary%3AComics",
        displayName = displayName,
        addedAt = 0L,
    )
}
