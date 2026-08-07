package com.jpishimwe.yatta.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The sentinel decision only — the filesystem and DAO halves are trivial wrappers, and the thing
 * worth locking is that a fresh install is never mistaken for a restored one. That mistake would
 * tell a first-time user their backup lost their folder permissions, which never happened.
 */
class RestoreDetectorTest {
    @Test
    fun `marker present is a normal launch regardless of content`() {
        assertEquals(
            InstallState.Established,
            classifyInstall(markerExists = true, hasLibraries = true),
        )
        assertEquals(
            InstallState.Established,
            classifyInstall(markerExists = true, hasLibraries = false),
        )
    }

    @Test
    fun `rows without a marker can only have arrived by restore`() {
        // The marker lives in noBackupFilesDir, which the platform excludes from backup by
        // definition — so it is the one thing that cannot ride along with restored rows.
        assertEquals(
            InstallState.Restored,
            classifyInstall(markerExists = false, hasLibraries = true),
        )
    }

    @Test
    fun `no marker and no rows is a fresh install`() {
        assertEquals(
            InstallState.Fresh,
            classifyInstall(markerExists = false, hasLibraries = false),
        )
    }
}
