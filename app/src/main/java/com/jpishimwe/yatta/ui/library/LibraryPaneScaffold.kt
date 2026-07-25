package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import kotlinx.coroutines.launch

/**
 * Window-adaptivity Pillar B: hosts [LibraryScreen] (list pane) and [SeriesDetailScreen] (detail
 * pane) in a [NavigableListDetailPaneScaffold] so an expanded window shows the library grid and the
 * selected series side by side. In `MEDIUM`/`COMPACT` windows the scaffold collapses to a single
 * pane and [navigator]'s back navigation returns detail → list, matching the old push/pop feel.
 *
 * The detail pane's content key is the tapped series' id; it starts `null` (nothing selected),
 * which in an `EXPANDED` window — where both panes are visible from first open — shows an
 * [EmptyState] placeholder rather than an empty series screen.
 *
 * The reader stays the `activeReaderInput` `AnimatedContent` overlay above the whole scaffold, not
 * a pane (D5): [onComicTap] is threaded straight through to both panes unchanged. [onSeeAllRecentlyAdded]
 * and [onFindMetadata] are also threaded straight through — the caller keeps navigating the
 * standalone `RECENTLY_ADDED` and `SERIES(openMatch=true)` `NavHost` routes for those, not this
 * scaffold's own navigator (D6 / Open question 1).
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun LibraryPaneScaffold(
    onComicTap: (ComicWithProgress) -> Unit,
    onComicGridTap: (ComicWithProgress) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    onFindMetadata: (seriesId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<Long>()
    val coroutineScope = rememberCoroutineScope()

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        modifier = modifier,
        listPane = {
            AnimatedPane {
                CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                    LibraryScreen(
                        onSeriesTap = { seriesId ->
                            coroutineScope.launch {
                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, seriesId)
                            }
                        },
                        onComicTap = onComicTap,
                        onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
                        onFindMetadata = onFindMetadata,
                    )
                }
            }
        },
        detailPane = {
            AnimatedPane {
                CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                    val seriesId = navigator.currentDestination?.contentKey
                    if (seriesId != null) {
                        SeriesDetailScreen(
                            seriesId = seriesId,
                            onComicTap = onComicTap,
                            onComicGridTap = onComicGridTap,
                            onBack = { coroutineScope.launch { navigator.navigateBack() } },
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyState(
                                icon = YattaIcons.Book,
                                title = stringResource(R.string.library_detail_pane_empty_title),
                                subtitle =
                                    stringResource(
                                        R.string.library_detail_pane_empty_subtitle,
                                    ),
                            )
                        }
                    }
                }
            }
        },
    )
}
