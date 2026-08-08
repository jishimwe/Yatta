package com.jpishimwe.yatta.ui.settings

/**
 * The disk-usage read behind each of the settings sheet's two storage rows
 * (settings-truth-plan D6). A bare `Long?` collapses "still scanning" and "the walk threw" onto the
 * same `null`, and leaves nothing to say once a clear itself fails — so this is a small sealed type
 * instead of a nullable byte count.
 */
sealed interface StorageState {
    /** The initial disk walk (or a re-walk after a clear) hasn't returned yet. */
    data object Calculating : StorageState

    /** [bytes] is the store's current, successfully measured size. */
    data class Ready(
        val bytes: Long,
    ) : StorageState

    /** The read (or the clear that triggered a re-read) threw. Distinct from [Calculating] so a
     * failure doesn't render as a control stuck forever "Calculating…". */
    data object Failed : StorageState
}
