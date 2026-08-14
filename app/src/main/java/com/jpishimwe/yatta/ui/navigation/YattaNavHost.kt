package com.jpishimwe.yatta.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.togetherWith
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
import com.jpishimwe.yatta.reader.toComicInput
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.designsystem.YattaTransitions
import com.jpishimwe.yatta.ui.library.LibraryScreen
import com.jpishimwe.yatta.ui.library.RecentlyAddedScreen
import com.jpishimwe.yatta.ui.library.SeriesDetailScreen
import com.jpishimwe.yatta.ui.library.SeriesPageGridScreen
import com.jpishimwe.yatta.ui.reader.ReaderScreen
import com.jpishimwe.yatta.ui.settings.AboutLicensesScreen
import com.jpishimwe.yatta.ui.settings.CrashLogScreen

private object Routes {
    const val LIBRARY = "library"
    const val SERIES = "library/series/{seriesId}?openMatch={openMatch}"
    const val ARG_SERIES_ID = "seriesId"
    const val ARG_OPEN_MATCH = "openMatch"
    const val PAGES = "library/series/{seriesId}/pages/{comicId}"
    const val ARG_COMIC_ID = "comicId"
    const val RECENTLY_ADDED = "library/recently-added"

    /** Reuses the "settings/..." prefix `crash-visibility-plan` already chose for its own
     * settings-row destination (`Routes.CRASH_LOGS = "settings/crash-logs"`). */
    const val ABOUT_LICENSES = "settings/licenses"
    const val CRASH_LOGS = "settings/crash-logs"

    /** [openMatch] opens series detail already in the "Find metadata" flow — the library grid's
     * "Match metadata…" row hoists the trigger this way rather than duplicating match-mode's
     * one-ViewModel-two-surfaces setup on a screen with no series grid of its own (task 16,
     * polish-18). */
    fun series(
        seriesId: Long,
        openMatch: Boolean = false,
    ) = "library/series/$seriesId?openMatch=$openMatch"

    fun pages(
        seriesId: Long,
        comicId: Long,
    ) = "library/series/$seriesId/pages/$comicId"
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
            // Every modal opened by a descendant screen — library, series-detail, or the reader
            // overlay below — routes through this one host (D1/§4a), so it carries live glass of
            // whichever of those is on screen instead of Material's separate-window slab.
            GlassModalHost(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.LIBRARY,
                    // Fast, quiet fade-through (motion-grounding §0.3): the shared element is the
                    // only spatial actor in a route change, so this never scales or slides — that
                    // shrinks the old 700ms double-exposure "two holes" window to a barely-visible
                    // beat (§2).
                    enterTransition = { YattaTransitions.routeEnter },
                    exitTransition = { YattaTransitions.routeExit },
                    popEnterTransition = { YattaTransitions.routePopEnter },
                    popExitTransition = { YattaTransitions.routePopExit },
                ) {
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
                                onFindMetadata = { seriesId ->
                                    navController.navigate(
                                        Routes.series(seriesId, openMatch = true),
                                    )
                                },
                                onOpenLicenses = {
                                    navController.navigate(Routes.ABOUT_LICENSES)
                                },
                                onOpenCrashLogs = {
                                    navController.navigate(Routes.CRASH_LOGS)
                                },
                            )
                        }
                    }

                    composable(Routes.ABOUT_LICENSES) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            AboutLicensesScreen(onBack = { navController.popBackStack() })
                        }
                    }

                    composable(Routes.CRASH_LOGS) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            CrashLogScreen(onBack = { navController.popBackStack() })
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
                                navArgument(Routes.ARG_OPEN_MATCH) {
                                    type = NavType.BoolType
                                    defaultValue = false
                                },
                            ),
                    ) { backStackEntry ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            val seriesId =
                                backStackEntry.arguments?.getLong(Routes.ARG_SERIES_ID) ?: -1L
                            val openMatch =
                                backStackEntry.arguments?.getBoolean(Routes.ARG_OPEN_MATCH) ?: false
                            SeriesDetailScreen(
                                seriesId = seriesId,
                                startWithMatch = openMatch,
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
                                // "Read again" (task 2, completed-latch fix): a completed comic's
                                // saved page is the last page, so this must open at page 0 rather
                                // than the plain onComicTap resume-at-saved-page path above.
                                onReadAgain = { cwp ->
                                    val input = cwp.toComicInput()
                                    activeReaderInput =
                                        ActiveReaderInput(
                                            input = input,
                                            coverPath = cwp.comic.coverThumbPath,
                                            comicHash = cwp.comic.comicHash,
                                            startPage = 0,
                                        )
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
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
                    // The black backdrop fades in/out independently of the shared-element flight
                    // (motion-grounding §2/§3) — no scale here, which used to fight the shared
                    // element as a second spatial system moving the same pixels.
                    transitionSpec = {
                        YattaTransitions.overlayEnter.togetherWith(YattaTransitions.overlayExit)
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
                                // Leaving the reader for a nav destination, not just dismissing
                                // the overlay — both close it first so Back afterwards lands on
                                // the library/series screen underneath, not a re-opened reader
                                // (modal-grammar plan Stage 4, task 13).
                                onOpenSeries = { seriesId ->
                                    activeReaderInput = null
                                    navController.navigate(Routes.series(seriesId))
                                },
                                onMatchMetadata = { seriesId ->
                                    activeReaderInput = null
                                    navController.navigate(
                                        Routes.series(seriesId, openMatch = true),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
