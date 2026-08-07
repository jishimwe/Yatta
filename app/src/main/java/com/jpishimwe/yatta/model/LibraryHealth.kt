package com.jpishimwe.yatta.model

/**
 * Whether a watched root is still reachable. Health is **per-root** because multi-root means one
 * dead folder must not condemn the others — the library keeps rendering everything it has, and only
 * the affected root carries the recovery affordance.
 *
 * A root with no grant still shows its covers: those are decoded JPEGs in `filesDir/thumbs2` and
 * need no SAF access at all. That asymmetry is the whole bug this models — without it the app looks
 * completely healthy until the first tap.
 */
sealed interface LibraryHealth {
    data object Healthy : LibraryHealth

    /**
     * The persisted URI grant is gone. Only `ACTION_OPEN_DOCUMENT_TREE` can mint a new one, so
     * recovery is always a user tap — see `LibraryRepository.relinkLibrary`.
     */
    data class GrantMissing(
        val cause: GrantLossCause,
    ) : LibraryHealth
}

/** Outcome of `LibraryRepository.relinkLibrary`. */
sealed interface RelinkResult {
    data object Success : RelinkResult

    /** The row is gone — removed from another surface while the picker was open. */
    data object NotFound : RelinkResult

    /** The picked folder is already another root; `libraries.root_uri` is uniquely indexed. */
    data class AlreadyLinked(
        val existingName: String,
    ) : RelinkResult
}

/**
 * Why the grant is most likely gone. This only chooses the wording shown to the user — the grant
 * check itself is the source of truth, because revocation and an unmounted volume leave no trace to
 * detect after the fact.
 */
enum class GrantLossCause {
    /** The install's data arrived by restore, so the grants died with the previous install. */
    RestoredFromBackup,

    /** Revoked in system Settings, volume unmounted, or the folder moved — indistinguishable. */
    Unknown,
}
