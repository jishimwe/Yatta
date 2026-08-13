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
     * The root cannot be opened. Usually the persisted URI grant is gone, and then only
     * `ACTION_OPEN_DOCUMENT_TREE` can mint a new one, so recovery is a user tap — see
     * `LibraryRepository.relinkLibrary`.
     *
     * **The name is narrower than the state.** [GrantLossCause.VolumeUnmounted] reaches this branch
     * with the grant fully intact: a removable volume can be ejected without the platform touching
     * `persistedUriPermissions`, so a grant check alone reports health the app does not have (#47).
     * Renaming was declined only because ten docs — including point-in-time audits that must not be
     * rewritten — cite `GrantMissing` by name.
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
 * Why the root is unreachable. Mostly this chooses the wording shown to the user, but
 * [VolumeUnmounted] also decides whether a Reconnect affordance is offered at all: you cannot pick a
 * folder on a volume the picker can't see.
 */
enum class GrantLossCause {
    /** The install's data arrived by restore, so the grants died with the previous install. */
    RestoredFromBackup,

    /**
     * The storage volume the root lives on is not mounted — the card is out, the drive unplugged.
     * The grant is untouched and the root heals itself the moment the volume comes back, so there is
     * nothing for the user to re-pick and no `relinkLibrary` call to make.
     */
    VolumeUnmounted,

    /** Revoked in system Settings, or the folder moved or was deleted — indistinguishable. */
    Unknown,
}
