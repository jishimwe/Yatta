package com.jpishimwe.yatta.ui.navigation

import android.net.Uri
import androidx.compose.runtime.saveable.Saver
import com.jpishimwe.yatta.reader.ComicInput

internal object Routes {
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

internal data class ActiveReaderInput(
    val input: ComicInput,
    val coverPath: String?,
    val comicHash: String?,
    val startPage: Int? = null,
)

internal val ActiveReaderInputSaver =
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
