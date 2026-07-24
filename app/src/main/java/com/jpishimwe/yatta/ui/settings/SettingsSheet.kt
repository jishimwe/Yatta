package com.jpishimwe.yatta.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet

/**
 * The app's settings surface (polish-19) — a glass sheet (Variation A of the design study), not a
 * nav destination: the three groups here are far short of what would justify a full editorial
 * `SettingsScreen`. One instance's [SettingsViewModel] is shared with whatever else in the Activity
 * resolves the same [hiltViewModel] scope, so closing and reopening the sheet doesn't lose the
 * in-flight cache-size read.
 */
@Composable
fun SettingsSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    YattaActionSheet(
        title = stringResource(R.string.settings_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        SettingsSheetContent(uiState = uiState, onEvent = viewModel::onEvent)
    }
}
