package com.jpishimwe.yatta.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.library.LibraryScreen
import com.jpishimwe.yatta.ui.library.SeriesDetailScreen
import com.jpishimwe.yatta.ui.reader.ReaderScreen

private object Routes {
    const val LIBRARY = "library"
    const val SERIES = "library/series/{seriesId}"
    const val READER = "reader"
    const val ARG_SERIES_ID = "seriesId"
    const val ARG_URI = "uri"
    const val ARG_IS_FOLDER = "isFolder"
    const val READER_PATTERN = "$READER?$ARG_URI={$ARG_URI}&$ARG_IS_FOLDER={$ARG_IS_FOLDER}"

    fun series(seriesId: Long) = "library/series/$seriesId"

    fun reader(input: ComicInput): String {
        val isFolder = input is ComicInput.Folder
        return "$READER?$ARG_URI=${Uri.encode(input.uri.toString())}&$ARG_IS_FOLDER=$isFolder"
    }
}

@Composable
fun YattaNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.LIBRARY) {
        composable(Routes.LIBRARY) {
            LibraryScreen(
                onSeriesTap = { seriesId ->
                    navController.navigate(Routes.series(seriesId))
                },
            )
        }

        composable(
            route = Routes.SERIES,
            arguments =
                listOf(
                    navArgument(Routes.ARG_SERIES_ID) { type = NavType.LongType },
                ),
        ) {
            SeriesDetailScreen(
                onComicTap = { input ->
                    navController.navigate(Routes.reader(input))
                },
                onBack = { navController.popBackStack() },
            )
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
                ),
        ) { backStackEntry ->
            val uriArg = backStackEntry.arguments?.getString(Routes.ARG_URI)
            val isFolder = backStackEntry.arguments?.getBoolean(Routes.ARG_IS_FOLDER) ?: false
            if (uriArg != null) {
                val uri = Uri.parse(uriArg)
                val input = if (isFolder) ComicInput.Folder(uri) else ComicInput.Archive(uri)
                ReaderScreen(
                    input = input,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
