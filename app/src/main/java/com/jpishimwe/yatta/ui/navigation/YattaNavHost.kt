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
import com.jpishimwe.yatta.ui.home.HomeScreen
import com.jpishimwe.yatta.ui.reader.ReaderScreen

/** Route names + argument keys for the Phase-1 nav graph (home → reader). */
private object Routes {
    const val HOME = "home"
    const val READER = "reader"
    const val ARG_URI = "uri"
    const val ARG_IS_FOLDER = "isFolder"
    const val READER_PATTERN = "$READER?$ARG_URI={$ARG_URI}&$ARG_IS_FOLDER={$ARG_IS_FOLDER}"

    fun reader(input: ComicInput): String {
        val isFolder = input is ComicInput.Folder
        return "$READER?$ARG_URI=${Uri.encode(input.uri.toString())}&$ARG_IS_FOLDER=$isFolder"
    }
}

/**
 * The Phase-1 navigation graph: the temporary picker [HomeScreen] hands a [ComicInput] up, we route
 * it into [ReaderScreen] by serialising the persisted URI + a folder flag into the reader route.
 */
@Composable
fun YattaNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onComicPicked = { input ->
                    navController.navigate(Routes.reader(input))
                },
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
