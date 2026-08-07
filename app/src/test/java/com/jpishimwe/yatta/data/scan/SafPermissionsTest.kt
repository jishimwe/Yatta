package com.jpishimwe.yatta.data.scan

import android.content.ContentResolver
import android.content.UriPermission
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SafPermissionsTest {
    private val root = mockk<Uri>()
    private val other = mockk<Uri>()

    private fun resolver(vararg grants: UriPermission) =
        mockk<ContentResolver> {
            every { persistedUriPermissions } returns grants.toList()
        }

    private fun grant(
        uri: Uri,
        read: Boolean,
        write: Boolean,
    ) = mockk<UriPermission> {
        every { this@mockk.uri } returns uri
        every { isReadPermission } returns read
        every { isWritePermission } returns write
    }

    @Test
    fun `read grant present`() {
        val resolver = resolver(grant(root, read = true, write = true))

        assertTrue(SafPermissions.hasReadGrant(resolver, root))
    }

    @Test
    fun `no grants at all is the post-uninstall state`() {
        // Exactly what a restored install sees: Room rows intact, grant table empty.
        assertFalse(SafPermissions.hasReadGrant(resolver(), root))
    }

    @Test
    fun `a grant for a different root does not count`() {
        val resolver = resolver(grant(other, read = true, write = true))

        assertFalse(SafPermissions.hasReadGrant(resolver, root))
    }

    @Test
    fun `write-only grant is not a read grant`() {
        val resolver = resolver(grant(root, read = false, write = true))

        assertFalse(SafPermissions.hasReadGrant(resolver, root))
        assertTrue(SafPermissions.hasWritePermission(resolver, root))
    }

    @Test
    fun `read-only grant is not a write grant`() {
        val resolver = resolver(grant(root, read = true, write = false))

        assertTrue(SafPermissions.hasReadGrant(resolver, root))
        assertFalse(SafPermissions.hasWritePermission(resolver, root))
    }
}
