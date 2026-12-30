package com.jpishimwe.yatta.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet

/**
 * The app's settings surface (polish-19) — a glass sheet (Variation A of the design study), not a
 * nav destination: the three groups here are far short of what would justify a full editorial
 * `SettingsScreen`. One instance's [SettingsViewModel] is shared with whatever else in the Activity
 * resolves the same [hiltViewModel] scope — but its two storage sizes are read from cold flows
 * (settings-truth-plan D5), not cached in `init`, so closing and reopening the sheet re-runs the disk
 * walk rather than showing a stale number from the first open.
 */
@Composable
fun SettingsSheet(
    onDismiss: () -> Unit,
    /** A real nav destination (settings-about-plan), reached via the About group's Licenses row.
     * This composable intercepts [SettingsEvent.OpenLicenses] rather than forwarding it to
     * [SettingsViewModel] — dismissing the sheet before navigating away is this sheet's own
     * concern, not something the caller (`LibraryScreenContent`) should need to know implies
     * dismissal of a modal underneath. */
    onOpenLicenses: () -> Unit,
    /** A real nav destination (crash-visibility-plan) — intercepted here the same way as
     * [onOpenLicenses]: dismissing this sheet before navigating away is this composable's own
     * concern, not something the caller (`LibraryScreenContent`) should need to know implies
     * dismissal of a modal underneath. */
    onOpenCrashLogs: () -> Unit,
    /** Library state/actions (Pass 3, #34) stay owned by `LibraryViewModel` — threaded through the
     * same way [onOpenLicenses]/[onOpenCrashLogs] are: real callbacks intercepted here, before
     * reaching [SettingsViewModel]. Mirrors what the standalone `ManageLibrariesSheet` it replaces
     * required vs. defaulted. */
    libraries: List<Library>,
    libraryStats: Map<Long, LibraryStats>,
    onRescanLibrary: (Library) -> Unit,
    onRescanAllLibraries: () -> Unit,
    onRemoveLibrary: (Long) -> Unit,
    onAddLibraryRoot: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
    libraryHealth: Map<Long, LibraryHealth> = emptyMap(),
    onRelinkLibrary: (Library) -> Unit = {},
    relinkError: String? = null,
    onDebugDropGrant: ((Library) -> Unit)? = null,
) {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    YattaActionSheet(
        title = stringResource(R.string.settings_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        // weight(1f, fill = false) (D1/D7): the content column scrolls inside this rather than
        // stretching to AnchoredGlassSheet's 70% cap or being silently clipped past it.
        SettingsSheetContent(
            uiState = uiState,
            onEvent = { event ->
                when (event) {
                    is SettingsEvent.OpenLicenses -> {
                        onDismiss()
                        onOpenLicenses()
                    }
                    is SettingsEvent.OpenCrashLogs -> {
                        onDismiss()
                        onOpenCrashLogs()
                    }
                    is SettingsEvent.RescanLibrary -> onRescanLibrary(event.library)
                    SettingsEvent.RescanAllLibraries -> onRescanAllLibraries()
                    is SettingsEvent.RelinkLibrary -> onRelinkLibrary(event.library)
                    is SettingsEvent.RemoveLibrary -> onRemoveLibrary(event.libraryId)
                    SettingsEvent.AddLibraryRoot -> {
                        onDismiss()
                        onAddLibraryRoot()
                    }
                    else -> viewModel.onEvent(event)
                }
            },
            libraries = libraries,
            libraryStats = libraryStats,
            libraryHealth = libraryHealth,
            relinkError = relinkError,
            onDebugDropGrant = onDebugDropGrant,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
