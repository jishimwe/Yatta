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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.jpishimwe.yatta.ui.designsystem.Sizing
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor

/**
 * The library's top chrome. Two mutually-exclusive states share one [AnimatedContent] slot so they
 * cross-fade through the app's [Motion.effects] curve instead of hard-cutting:
 * - **resting** — a labelled glass search pill, a settings glass circle, and the accent Add FAB
 *   (the one primary action stays accent; glass is for neutral chrome);
 * - **active** — a full-width [FloatingGlassSearchField] with live match count and a clear (×).
 *
 * State (`searchActive`, the query) is owned by the caller; this stays state-light apart from the
 * [FocusRequester] and the keyboard/back plumbing that only makes sense next to the field. Under
 * reduced motion the cross-fade collapses to an instant swap.
 */
@Composable
fun LibraryTopBar(
    searchActive: Boolean,
    searchQuery: String,
    matchCount: Int?,
    onSearchActivate: () -> Unit,
    onSearchClose: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onOpenSettings: (ModalAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
) {
    val currentOnSearchQuery by rememberUpdatedState(onSearchQuery)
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
                snapshotFlow { textState.text.toString() }.collect { currentOnSearchQuery(it) }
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
                onAddLibraryRoot = onAddLibraryRoot,
                onOpenSettings = onOpenSettings,
                showSearch = showSearch,
            )
        }
    }
}

/** The resting top cluster: search pill + settings glass circle + accent Add FAB, end-aligned. */
@Composable
private fun RestingCluster(
    onSearchActivate: () -> Unit,
    onAddLibraryRoot: () -> Unit,
    onOpenSettings: (ModalAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
) {
    val settingsAnchorKey = "settings-button"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // An empty library has nothing to search — the pill would be a dead control.
        if (showSearch) {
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
        }
        FloatingGlassCircle(
            onClick = { onOpenSettings(ModalAnchor.Live(settingsAnchorKey)) },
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
            // 44dp visual, 48dp touch target (#107) — matches FloatingGlassCircle beside it.
            modifier = Modifier.minimumInteractiveComponentSize().size(Sizing.chrome),
        ) {
            Icon(
                imageVector = YattaIcons.Add,
                contentDescription = stringResource(R.string.library_add_folder_desc),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
