package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MetadataMatchScreen(
    seriesId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel =
        hiltViewModel<MetadataMatchViewModel, MetadataMatchViewModel.Factory>(
            creationCallback = { factory -> factory.create(seriesId) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Write-back runs in the background (MetadataWriteWorker); pop back to SeriesDetail so its
    // progress banner (reusing the scan-progress pattern) is what the user sees next.
    LaunchedEffect(viewModel.matchCommitted) {
        viewModel.matchCommitted.collect { onBack() }
    }

    MetadataMatchScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        modifier = modifier,
    )
}
