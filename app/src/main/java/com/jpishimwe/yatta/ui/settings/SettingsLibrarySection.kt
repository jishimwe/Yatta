package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton

/**
 * The settings sheet's library group (Pass 3, #34) — every watched root with its facts, a
 * human-readable path, and a per-root rescan/relink/remove, plus a rescan-all and an "Add another
 * folder" entry. Moved here unchanged from the standalone `ManageLibrariesSheet` it replaces: this
 * is a relocation, not a rebuild — `LibraryHealthChecker`, `RestoreDetector`, the re-link action and
 * per-root stats already existed and were already wired in.
 *
 * Removing a root only drops its Room entry (FK cascade clears its series/comics/covers); the
 * user's files on disk are never touched — the one thing the old confirm dialog said that this
 * section's [libraryStats] now lets the inline confirm say with actual numbers (task 20/23,
 * polish-18). Confirming is an inline strip under the row rather than a second `YattaDialog`.
 *
 * [scrollState] and [scrollContainerCoordinates] are [SettingsSheetContent]'s own scrolling
 * `Column` — its `ScrollState` and its laid-out coordinates — threaded down the same way
 * [SettingsStorageSection] receives them, so the *remove*-confirmation strip below can scroll
 * itself into view the moment it opens (#21): it is the strip most likely to render off past the
 * fold, since it can open on any row in an arbitrarily long library list.
 */
@Composable
fun SettingsLibrarySection(
    libraries: List<Library>,
    libraryStats: Map<Long, LibraryStats>,
    libraryHealth: Map<Long, LibraryHealth>,
    relinkError: String?,
    onRescanLibrary: (Library) -> Unit,
    onRescanAllLibraries: () -> Unit,
    onRelinkLibrary: (Library) -> Unit,
    onRemoveLibrary: (Long) -> Unit,
    onAddLibraryRoot: () -> Unit,
    scrollState: ScrollState,
    scrollContainerCoordinates: LayoutCoordinates?,
    modifier: Modifier = Modifier,
    onDebugDropGrant: ((Library) -> Unit)? = null,
) {
    var pendingRemovalId by remember { mutableStateOf<Long?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (libraries.isEmpty()) {
            EmptyState(
                icon = YattaIcons.Book,
                title = stringResource(R.string.manage_libraries_empty),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            // Computed once for the whole list, not per row: disambiguation is a property of the
            // set (issue #19) — a single root's URI can't know it collides with another root's.
            val rootLabels =
                remember(libraries) { ComicFilePath.rootLabels(libraries.map { it.rootUri }) }

            libraries.zip(rootLabels).forEach { (library, rootLabel) ->
                LibraryRow(
                    library = library,
                    rootLabel = rootLabel,
                    stats = libraryStats[library.id],
                    health = libraryHealth[library.id],
                    isPendingRemoval = pendingRemovalId == library.id,
                    onRescan = { onRescanLibrary(library) },
                    onRelink = { onRelinkLibrary(library) },
                    onRequestRemove = { pendingRemovalId = library.id },
                    onCancelRemove = { pendingRemovalId = null },
                    onConfirmRemove = {
                        onRemoveLibrary(library.id)
                        pendingRemovalId = null
                    },
                    scrollState = scrollState,
                    scrollContainerCoordinates = scrollContainerCoordinates,
                    onDebugDropGrant = onDebugDropGrant?.let { callback -> { callback(library) } },
                )
            }
        }

        // Section-scoped rather than per-row: the clash names the *other* root, so it is a
        // statement about the list, not about the row whose button was pressed.
        if (relinkError != null) {
            Text(
                text = stringResource(R.string.manage_libraries_relink_clash, relinkError),
                style = MaterialTheme.typography.bodySmall,
                color = GlassErrorColor,
                modifier =
                    Modifier.fillMaxWidth().padding(
                        horizontal = Spacing.lg,
                        vertical = Spacing.sm,
                    ),
            )
        }

        Row(
            modifier =
                Modifier.fillMaxWidth().padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.sm,
                ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        ) {
            if (libraries.isNotEmpty()) {
                YattaTextButton(
                    text = stringResource(R.string.settings_library_rescan_all),
                    onClick = onRescanAllLibraries,
                )
            }
            YattaTonalButton(
                text = stringResource(R.string.manage_libraries_add),
                onClick = onAddLibraryRoot,
            )
        }
    }
}
