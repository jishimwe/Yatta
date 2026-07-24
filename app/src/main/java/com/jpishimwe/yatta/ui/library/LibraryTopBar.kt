package com.jpishimwe.yatta.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassSearchField
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController

/**
 * The library's top chrome. Two mutually-exclusive states share one [AnimatedContent] slot so they
 * cross-fade through the app's [Motion.effects] curve instead of hard-cutting:
 * - **resting** — a labelled glass search pill plus manage/rescan/settings glass circles and the
 *   accent Add FAB (the one primary action stays accent; glass is for neutral chrome);
 * - **active** — a full-width [FloatingGlassSearchField] with live match count and a clear (×).
 *
 * State (`searchActive`, the query) is owned by the caller; this stays state-light apart from the
 * [FocusRequester] and the keyboard/back plumbing that only makes sense next to the field.
 * [onManageLibraries] is null when there is no loaded library to manage. Under reduced motion the
 * cross-fade collapses to an instant swap.
 */
@Composable
fun LibraryTopBar(
    searchActive: Boolean,
    searchQuery: String,
    matchCount: Int?,
    onSearchActivate: () -> Unit,
    onSearchClose: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onRescan: () -> Unit,
    onAddLibraryRoot: () -> Unit,
    onManageLibraries: ((ModalAnchor?) -> Unit)?,
    onOpenSettings: (ModalAnchor?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val reducedMotion = LocalReducedMotion.current

    BackHandler(enabled = searchActive) { onSearchClose() }

    AnimatedContent(
        targetState = searchActive,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                fadeIn(Motion.effects) togetherWith fadeOut(Motion.effects)
            }
        },
        label = "LibrarySearchMorph",
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    ) { active ->
        if (active) {
            // The field owns its edit buffer locally so keystrokes apply synchronously; the query is
            // pushed one-way to the caller (VM) for filtering. Feeding the value back through the
            // VM's StateFlow instead corrupts fast typing — the cursor snaps to 0 and characters
            // reorder. Seeded from [searchQuery] so a resumed query survives re-composition.
            val textState = rememberTextFieldState(initialText = searchQuery)
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            LaunchedEffect(textState) {
                snapshotFlow { textState.text.toString() }.collect { onSearchQuery(it) }
            }
            FloatingGlassSearchField(
                state = textState,
                onSearch = { keyboard?.hide() },
                focusRequester = focusRequester,
                matchCount = matchCount,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            RestingCluster(
                onSearchActivate = onSearchActivate,
                onManageLibraries = onManageLibraries,
                onRescan = onRescan,
                onAddLibraryRoot = onAddLibraryRoot,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

/** The resting top cluster: search pill + manage/rescan glass circles + accent Add FAB, end-aligned. */
@Composable
private fun RestingCluster(
    onSearchActivate: () -> Unit,
    onManageLibraries: ((ModalAnchor?) -> Unit)?,
    onRescan: () -> Unit,
    onAddLibraryRoot: () -> Unit,
    onOpenSettings: (ModalAnchor?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modalController = requireGlassModalController()
    val manageLibrariesAnchorKey = "manage-libraries-button"
    val settingsAnchorKey = "settings-button"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloatingGlassPill(onClick = onSearchActivate) {
            Icon(
                imageVector = YattaIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = stringResource(R.string.library_search_icon_desc),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (onManageLibraries != null) {
            FloatingGlassCircle(
                onClick = {
                    onManageLibraries(modalController.anchorFor(manageLibrariesAnchorKey))
                },
                modifier = Modifier.modalAnchor(manageLibrariesAnchorKey),
            ) {
                Icon(
                    imageVector = YattaIcons.FolderOpen,
                    contentDescription = stringResource(R.string.manage_libraries_icon_desc),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        FloatingGlassCircle(onClick = onRescan) {
            Icon(
                imageVector = YattaIcons.Refresh,
                contentDescription = stringResource(R.string.library_rescan_desc),
                modifier = Modifier.size(20.dp),
            )
        }
        FloatingGlassCircle(
            onClick = { onOpenSettings(modalController.anchorFor(settingsAnchorKey)) },
            modifier = Modifier.modalAnchor(settingsAnchorKey),
        ) {
            Icon(
                imageVector = YattaIcons.Gear,
                contentDescription = stringResource(R.string.settings_icon_desc),
                modifier = Modifier.size(20.dp),
            )
        }
        FloatingActionButton(
            onClick = onAddLibraryRoot,
            shape = YattaShapes.fab,
            containerColor = MaterialTheme.colorScheme.primary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = YattaIcons.Add,
                contentDescription = stringResource(R.string.library_add_folder_desc),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
