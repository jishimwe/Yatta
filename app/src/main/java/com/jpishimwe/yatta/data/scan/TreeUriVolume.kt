package com.jpishimwe.yatta.data.scan

/**
 * Reads the storage-volume token out of an `ExternalStorageProvider` tree document id.
 *
 * That provider encodes its document ids as `<volume>:<relative/path>` — `primary:Books` for
 * internal storage, `1B45-B9F0:Books` for a removable card, where the token is the volume's FAT
 * UUID. The token is what [LibraryHealthChecker] matches against the mounted volumes to notice that
 * a root's drive is gone (#47).
 *
 * Kept as pure string handling, separate from the `StorageManager` lookup, so the parsing half is
 * unit-testable without a device or Robolectric.
 */
object TreeUriVolume {
    /** The `ExternalStorageProvider` authority — the only one whose ids encode a volume. */
    const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    /** Internal storage's volume token. */
    const val PRIMARY = "primary"

    /**
     * The volume token in [treeDocumentId], or `null` when the id carries none — in which case the
     * caller must **not** conclude anything about mounting. A document id is only guaranteed to be
     * opaque to everyone but its own provider, so an unparseable one means "don't know", never
     * "unmounted".
     */
    fun volumeOf(treeDocumentId: String?): String? {
        val id = treeDocumentId ?: return null
        val separator = id.indexOf(':')
        if (separator <= 0) return null
        return id.substring(0, separator)
    }

    /** Whether [volume] is internal storage, which is mounted for as long as the app is running. */
    fun isPrimary(volume: String): Boolean = volume.equals(PRIMARY, ignoreCase = true)
}
