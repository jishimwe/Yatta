package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MetadataEditScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MetadataEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState is MetadataEditUiState.Loaded &&
            (uiState as MetadataEditUiState.Loaded).saved
        ) {
            onBack()
        }
    }

    MetadataEditScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        modifier = modifier,
    )
}
