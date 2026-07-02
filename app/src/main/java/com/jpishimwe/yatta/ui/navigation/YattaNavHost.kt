package com.jpishimwe.yatta.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.library.LibraryScreen
import com.jpishimwe.yatta.ui.library.RecentlyAddedScreen
import com.jpishimwe.yatta.ui.library.SeriesDetailScreen
import com.jpishimwe.yatta.ui.library.SeriesPageGridScreen
import com.jpishimwe.yatta.ui.library.toComicInput
import com.jpishimwe.yatta.ui.metadata.MetadataEditScreen
import com.jpishimwe.yatta.ui.metadata.MetadataMatchScreen
import com.jpishimwe.yatta.ui.reader.ReaderScreen

private object Routes {
    const val LIBRARY = "library"
    const val SERIES = "library/series/{seriesId}"
    const val ARG_SERIES_ID = "seriesId"
    const val PAGES = "library/series/{seriesId}/pages/{comicId}"
    const val ARG_COMIC_ID = "comicId"
    const val RECENTLY_ADDED = "library/recently-added"
    const val METADATA_MATCH = "library/series/{seriesId}/match"
    const val METADATA_EDIT = "metadata/edit/{comicId}"

    fun series(seriesId: Long) = "library/series/$seriesId"

    fun pages(
        seriesId: Long,
        comicId: Long,
    ) = "library/series/$seriesId/pages/$comicId"

    fun metadataMatch(seriesId: Long) = "library/series/$seriesId/match"

    fun metadataEdit(comicId: Long) = "metadata/edit/$comicId"
}

private data class ActiveReaderInput(
    val input: ComicInput,
    val coverPath: String?,
    val comicHash: String?,
    val startPage: Int? = null,
)

private val ActiveReaderInputSaver =
    Saver<ActiveReaderInput?, Any>(
        save = { activeInput ->
            if (activeInput != null) {
                val isFolder = activeInput.input is ComicInput.Folder
                listOf(
                    activeInput.input.uri.toString(),
                    isFolder,
                    activeInput.coverPath ?: "",
                    activeInput.comicHash ?: "",
                    activeInput.startPage ?: -1,
                )
            } else {
                emptyList<Any>()
            }
        },
        restore = { saved ->
            val list = saved as? List<*>
            if (list != null && list.isNotEmpty()) {
                val uriString = list[0] as String
                val isFolder = list[1] as Boolean
                val coverPath = (list[2] as String).takeIf { it.isNotEmpty() }
                val comicHash = (list[3] as String).takeIf { it.isNotEmpty() }
                val startPage = (list.getOrNull(4) as? Int)?.takeIf { it != -1 }
                val input =
                    if (isFolder) {
                        ComicInput.Folder(Uri.parse(uriString))
                    } else {
                        ComicInput.Archive(Uri.parse(uriString))
                    }
                ActiveReaderInput(input, coverPath, comicHash, startPage)
            } else {
                null
            }
        },
    )

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun YattaNavHost(navController: NavHostController = rememberNavController()) {
    var activeReaderInput by rememberSaveable(stateSaver = ActiveReaderInputSaver) {
        mutableStateOf<ActiveReaderInput?>(null)
    }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(navController = navController, startDestination = Routes.LIBRARY) {
                    composable(Routes.LIBRARY) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            LibraryScreen(
                                onSeriesTap = { seriesId ->
                                    navController.navigate(Routes.series(seriesId))
                                },
                                onComicTap = { cwp ->
                                    val input = cwp.toComicInput()
                                    activeReaderInput =
                                        ActiveReaderInput(
                                            input = input,
                                            coverPath = cwp.comic.coverThumbPath,
                                            comicHash = cwp.comic.comicHash,
                                        )
                                },
                                onSeeAllRecentlyAdded = {
                                    navController.navigate(Routes.RECENTLY_ADDED)
                                },
                            )
                        }
                    }

                    composable(Routes.RECENTLY_ADDED) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            RecentlyAddedScreen(
                                onBack = { navController.popBackStack() },
                                onSeriesTap = { seriesId ->
                                    navController.navigate(Routes.series(seriesId))
                                },
                            )
                        }
                    }

                    composable(
                        route = Routes.SERIES,
                        arguments =
                            listOf(
                                navArgument(Routes.ARG_SERIES_ID) { type = NavType.LongType },
                            ),
                    ) { backStackEntry ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            val seriesId =
                                backStackEntry.arguments?.getLong(Routes.ARG_SERIES_ID) ?: -1L
                            SeriesDetailScreen(
                                onComicTap = { cwp ->
                                    val input = cwp.toComicInput()
                                    activeReaderInput =
                                        ActiveReaderInput(
                                            input = input,
                                            coverPath = cwp.comic.coverThumbPath,
                                            comicHash = cwp.comic.comicHash,
                                        )
                                },
                                onComicGridTap = { cwp ->
                                    navController.navigate(
                                        Routes.pages(cwp.comic.seriesId, cwp.comic.id),
                                    )
                                },
                                onBack = { navController.popBackStack() },
                                onFindMetadata = {
                                    navController.navigate(Routes.metadataMatch(seriesId))
                                },
                                onEditMetadata = { cwp ->
                                    navController.navigate(Routes.metadataEdit(cwp.comic.id))
                                },
                            )
                        }
                    }

                    composable(
                        route = Routes.METADATA_MATCH,
                        arguments =
                            listOf(
                                navArgument(Routes.ARG_SERIES_ID) { type = NavType.LongType },
                            ),
                    ) {
                        MetadataMatchScreen(onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = Routes.METADATA_EDIT,
                        arguments =
                            listOf(
                                navArgument(Routes.ARG_COMIC_ID) { type = NavType.LongType },
                            ),
                    ) {
                        MetadataEditScreen(onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = Routes.PAGES,
                        arguments =
                            listOf(
                                navArgument(Routes.ARG_SERIES_ID) { type = NavType.LongType },
                                navArgument(Routes.ARG_COMIC_ID) { type = NavType.LongType },
                            ),
                    ) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            SeriesPageGridScreen(
                                onBack = { navController.popBackStack() },
                                onNavigateToReader = { comic, page ->
                                    val uri = Uri.parse(comic.fileUri)
                                    val comicInput =
                                        if (comic.format == "FOLDER") {
                                            ComicInput.Folder(uri)
                                        } else {
                                            ComicInput.Archive(uri)
                                        }
                                    activeReaderInput =
                                        ActiveReaderInput(
                                            input = comicInput,
                                            coverPath = comic.coverThumbPath,
                                            comicHash = comic.comicHash,
                                            startPage = page,
                                        )
                                },
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeReaderInput,
                    transitionSpec = {
                        (
                            fadeIn(animationSpec = tween(300)) +
                                scaleIn(initialScale = 0.92f, animationSpec = tween(300))
                        ).togetherWith(fadeOut(animationSpec = tween(200)))
                    },
                    label = "ReaderOverlay",
                ) { currentActiveInput ->
                    if (currentActiveInput != null) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            ReaderScreen(
                                input = currentActiveInput.input,
                                onBack = { activeReaderInput = null },
                                coverThumbPath = currentActiveInput.coverPath,
                                comicHash = currentActiveInput.comicHash,
                                startPage = currentActiveInput.startPage,
                            )
                        }
                    }
                }
            }
        }
    }
}
