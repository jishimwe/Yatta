package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.ui.reader.PageThumbnailGrid
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import java.io.File

@Composable
fun SeriesPageGridScreen(
    onBack: () -> Unit,
    onNavigateToReader: (Comic, Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesPageGridViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SeriesPageGridScreenContent(
        uiState = uiState,
        thumbnailFile = viewModel::thumbnailFile,
        onBack = onBack,
        onPageTap = onNavigateToReader,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesPageGridScreenContent(
    uiState: SeriesPageGridUiState,
    thumbnailFile: suspend (Int) -> File?,
    onBack: () -> Unit,
    onPageTap: (Comic, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            val title =
                when (uiState) {
                    is SeriesPageGridUiState.Loaded -> {
                        val comic = uiState.comic
                        if (comic.title != null) {
                            comic.title
                        } else if (comic.seriesName != null && comic.issueNumber != null) {
                            "${comic.seriesName} #${comic.issueNumber}"
                        } else {
                            stringResource(R.string.reader_page_grid_title)
                        }
                    }
                    else -> stringResource(R.string.reader_page_grid_title)
                }

            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontFamily = BricolageGrotesque,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        color = Color.White,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.reader_back),
                            tint = Color.White,
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black,
                        titleContentColor = Color.White,
                    ),
            )
        },
        containerColor = Color.Black,
        modifier = modifier,
    ) { paddingValues ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            when (uiState) {
                is SeriesPageGridUiState.Loading -> {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                is SeriesPageGridUiState.Error -> {
                    Text(
                        text = stringResource(R.string.reader_error_open_failed),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                is SeriesPageGridUiState.Loaded -> {
                    PageThumbnailGrid(
                        pageCount = uiState.comic.pageCount,
                        currentPage = uiState.currentPage,
                        thumbnailFile = thumbnailFile,
                        comicKey = uiState.comic.comicHash,
                        seedColor = uiState.seedColor,
                        onSeekTo = { page ->
                            onPageTap(uiState.comic, page)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
