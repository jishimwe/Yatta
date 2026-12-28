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
import androidx.compose.runtime.remember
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
import com.jpishimwe.yatta.ui.designsystem.LocalReaderOpeningKey
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.designsystem.YattaTransitions
import com.jpishimwe.yatta.ui.library.LibraryScreen
import com.jpishimwe.yatta.ui.library.RecentlyAddedScreen
import com.jpishimwe.yatta.ui.library.SeriesDetailScreen
import com.jpishimwe.yatta.ui.library.SeriesPageGridScreen
import com.jpishimwe.yatta.ui.reader.ReaderScreen
import com.jpishimwe.yatta.ui.settings.AboutLicensesScreen
import com.jpishimwe.yatta.ui.settings.CrashLogScreen

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun YattaNavHost(navController: NavHostController = rememberNavController()) {
    var activeReaderInput by rememberSaveable(stateSaver = ActiveReaderInputSaver) {
        mutableStateOf<ActiveReaderInput?>(null)
    }
    var readerOpeningKey by remember { mutableStateOf<String?>(null) }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            // Every modal opened by a descendant screen — library, series-detail, or the reader
            // overlay below — routes through this one host (D1/§4a), so it carries live glass of
            // whichever of those is on screen instead of Material's separate-window slab.
            GlassModalHost(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalReaderOpeningKey provides readerOpeningKey) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.LIBRARY,
                        // Fast, quiet fade-through (motion-grounding §0.3): the shared element is
                        // the only spatial actor in a route change, so this never scales or slides
                        // — that shrinks the old 700ms double-exposure "two holes" window to a
                        // barely-visible beat (§2).
                        enterTransition = { YattaTransitions.routeEnter },
                        exitTransition = { YattaTransitions.routeExit },
                        popEnterTransition = { YattaTransitions.routePopEnter },
                        popExitTransition = { YattaTransitions.routePopExit },
                        predictivePopEnterTransition = { YattaTransitions.routePopEnter },
                        predictivePopExitTransition = { YattaTransitions.routePopExit },
                    ) {
                        composable(Routes.LIBRARY) {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                LibraryScreen(
                                    onSeriesTap = { seriesId ->
                                        navController.navigate(Routes.series(seriesId))
                                    },
                                    onComicTap = { cwp ->
                                        val input = cwp.toComicInput()
                                        readerOpeningKey =
                                            if (cwp.comic.coverThumbPath != null) {
                                                "comic-cover-${cwp.comic.comicHash}"
                                            } else {
                                                null
                                            }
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
                                    backStackEntry.arguments?.getBoolean(Routes.ARG_OPEN_MATCH)
                                        ?: false
                                SeriesDetailScreen(
                                    seriesId = seriesId,
                                    startWithMatch = openMatch,
                                    onComicTap = { cwp ->
                                        val input = cwp.toComicInput()
                                        readerOpeningKey =
                                            if (cwp.comic.coverThumbPath != null) {
                                                "comic-cover-${cwp.comic.comicHash}"
                                            } else {
                                                null
                                            }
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
                                    // "Read again" (task 2, completed-latch fix): a completed
                                    // comic's saved page is the last page, so this must open at
                                    // page 0 rather than the plain onComicTap resume-at-saved-page
                                    // path above.
                                    onReadAgain = { cwp ->
                                        val input = cwp.toComicInput()
                                        readerOpeningKey =
                                            if (cwp.comic.coverThumbPath != null) {
                                                "comic-cover-${cwp.comic.comicHash}"
                                            } else {
                                                null
                                            }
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
                                        readerOpeningKey = null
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
                }

                AnimatedContent(
                    targetState = activeReaderInput,
                    modifier = Modifier.fillMaxSize(),
                    // The black backdrop fades in/out independently of the shared-element flight
                    // (motion-grounding §2/§3) — no scale or size transform here, which used to
                    // crop the overlay from TopStart and fight the shared element.
                    transitionSpec = {
                        YattaTransitions.overlayEnter
                            .togetherWith(YattaTransitions.overlayExit)
                            .using(null)
                    },
                    label = "ReaderOverlay",
                ) { currentActiveInput ->
                    if (currentActiveInput != null) {
                        CompositionLocalProvider(
                            LocalAnimatedVisibilityScope provides this,
                            LocalReaderOpeningKey provides null,
                        ) {
                            ReaderScreen(
                                input = currentActiveInput.input,
                                onBack = {
                                    readerOpeningKey = null
                                    activeReaderInput = null
                                },
                                coverThumbPath = currentActiveInput.coverPath,
                                comicHash = currentActiveInput.comicHash,
                                startPage = currentActiveInput.startPage,
                                onCoverOverlayFinished = { readerOpeningKey = null },
                                // Leaving the reader for a nav destination, not just dismissing
                                // the overlay — both close it first so Back afterwards lands on
                                // the library/series screen underneath, not a re-opened reader
                                // (modal-grammar plan Stage 4, task 13).
                                onOpenSeries = { seriesId ->
                                    readerOpeningKey = null
                                    activeReaderInput = null
                                    navController.navigate(Routes.series(seriesId))
                                },
                                onMatchMetadata = { seriesId ->
                                    readerOpeningKey = null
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
