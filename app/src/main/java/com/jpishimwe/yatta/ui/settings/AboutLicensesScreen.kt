package com.jpishimwe.yatta.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Licenses screen entry point (settings-about-plan Layer 4) — a full-screen nav destination
 * (`Routes.ABOUT_LICENSES`), not a nested sheet: license text is long-form and wants scroll room,
 * the same reasoning `crash-visibility-plan` already used for its Diagnostics destination. Mirrors
 * [com.jpishimwe.yatta.ui.library.RecentlyAddedScreen]'s shape — a thin `hiltViewModel()`-backed
 * wrapper delegating all state + rendering to [AboutLicensesScreenContent].
 */
@Composable
fun AboutLicensesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AboutLicensesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AboutLicensesScreenContent(
        uiState = uiState,
        onBack = onBack,
        modifier = modifier,
    )
}
