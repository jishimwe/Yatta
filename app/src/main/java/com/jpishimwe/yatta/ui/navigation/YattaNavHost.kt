package com.jpishimwe.yatta.ui.navigation

import android.net.Uri
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.jpishimwe.yatta.ui.library.SeriesDetailScreen
import com.jpishimwe.yatta.ui.library.toComicInput
import com.jpishimwe.yatta.ui.reader.ReaderScreen

private object Routes {
    const val LIBRARY = "library"
    const val SERIES = "library/series/{seriesId}"
    const val READER = "reader"
    const val ARG_SERIES_ID = "seriesId"
    const val ARG_URI = "uri"
    const val ARG_IS_FOLDER = "isFolder"
    const val ARG_COVER_PATH = "coverPath"
    const val ARG_COMIC_HASH = "comicHash"
    const val READER_PATTERN =
        "$READER?$ARG_URI={$ARG_URI}&$ARG_IS_FOLDER={$ARG_IS_FOLDER}&$ARG_COVER_PATH={$ARG_COVER_PATH}&$ARG_COMIC_HASH={$ARG_COMIC_HASH}"

    fun series(seriesId: Long) = "library/series/$seriesId"

    fun reader(
        input: ComicInput,
        comicHash: String? = null,
        coverThumbPath: String? = null,
    ): String {
        val isFolder = input is ComicInput.Folder
        val base = "$READER?$ARG_URI=${Uri.encode(input.uri.toString())}&$ARG_IS_FOLDER=$isFolder"
        val withHash =
            if (comicHash !=
                null
            ) {
                "$base&$ARG_COVER_PATH=${Uri.encode(
                    coverThumbPath ?: "",
                )}&$ARG_COMIC_HASH=${Uri.encode(comicHash)}"
            } else {
                base
            }
        return withHash
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun YattaNavHost(navController: NavHostController = rememberNavController()) {
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(navController = navController, startDestination = Routes.LIBRARY) {
                composable(Routes.LIBRARY) {
                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                        LibraryScreen(
                            onSeriesTap = { seriesId ->
                                navController.navigate(Routes.series(seriesId))
                            },
                            onComicTap = { cwp ->
                                val input = cwp.toComicInput()
                                navController.navigate(
                                    Routes.reader(
                                        input,
                                        cwp.comic.comicHash,
                                        cwp.comic.coverThumbPath,
                                    ),
                                )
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
                ) {
                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                        SeriesDetailScreen(
                            onComicTap = { cwp ->
                                val input = cwp.toComicInput()
                                navController.navigate(
                                    Routes.reader(
                                        input,
                                        cwp.comic.comicHash,
                                        cwp.comic.coverThumbPath,
                                    ),
                                )
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.READER_PATTERN,
                    arguments =
                        listOf(
                            navArgument(Routes.ARG_URI) { type = NavType.StringType },
                            navArgument(Routes.ARG_IS_FOLDER) {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                            navArgument(Routes.ARG_COVER_PATH) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument(Routes.ARG_COMIC_HASH) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                ) { backStackEntry ->
                    val uriArg = backStackEntry.arguments?.getString(Routes.ARG_URI)
                    val isFolder =
                        backStackEntry.arguments?.getBoolean(Routes.ARG_IS_FOLDER) ?: false
                    val coverPath = backStackEntry.arguments?.getString(Routes.ARG_COVER_PATH)
                    val comicHash = backStackEntry.arguments?.getString(Routes.ARG_COMIC_HASH)

                    if (uriArg != null) {
                        val uri = Uri.parse(uriArg)
                        val input =
                            if (isFolder) {
                                ComicInput.Folder(
                                    uri,
                                )
                            } else {
                                ComicInput.Archive(uri)
                            }
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            ReaderScreen(
                                input = input,
                                onBack = { navController.popBackStack() },
                                coverThumbPath = coverPath?.takeIf { it.isNotBlank() },
                                comicHash = comicHash?.takeIf { it.isNotBlank() },
                            )
                        }
                    }
                }
            }
        }
    }
}
