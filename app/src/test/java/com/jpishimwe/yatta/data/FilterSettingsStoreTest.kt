package com.jpishimwe.yatta.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.jpishimwe.yatta.model.PageFilterSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

private val CUSTOM_SPEC =
    PageFilterSpec(
        grayscale = true,
        sepia = false,
        brightness = 0.25f,
        contrast = -0.5f,
        saturation = 0.1f,
        denoise = 0.4f,
        sharpen = true,
    )

class FilterSettingsStoreTest {
    @TempDir
    lateinit var dir: File

    private fun store(fileName: String = "test.preferences_pb") =
        FilterSettingsStore(
            PreferenceDataStoreFactory.create(produceFile = { File(dir, fileName) }),
        )

    // One write per test — see AppSettingsStoreTest's comment: issuing a DataStore file rename
    // twice in immediate succession against the same file is flaky on Windows.

    @Test
    fun `load returns None when nothing is saved`() =
        runTest {
            assertEquals(PageFilterSpec.None, store().load("comic-1"))
        }

    @Test
    fun `saving a per-comic spec persists and reads back`() =
        runTest {
            val store = store()
            store.save("comic-1", CUSTOM_SPEC)
            assertEquals(CUSTOM_SPEC, store.load("comic-1"))
        }

    @Test
    fun `saving the global spec persists and reads back for any comic with no override`() =
        runTest {
            val store = store()
            store.save(null, CUSTOM_SPEC)
            assertEquals(CUSTOM_SPEC, store.load("comic-without-override"))
        }

    @Test
    fun `globalDefault reflects a saved global spec`() =
        runTest {
            val store = store()
            store.save(null, CUSTOM_SPEC)
            assertEquals(CUSTOM_SPEC, store.globalDefault.first())
        }

    @Test
    fun `globalDefault is unaffected by a per-comic save`() =
        runTest {
            val store = store()
            store.save("comic-1", CUSTOM_SPEC)
            assertEquals(PageFilterSpec.None, store.globalDefault.first())
        }

    // -------------------------------------------------------------------------------------------
    // Pure precedence logic — seeded via an in-memory Preferences object, no DataStore file I/O,
    // so these can freely combine multiple scopes in one test without the Windows flakiness above.
    // -------------------------------------------------------------------------------------------

    @Test
    fun `specFor is null for a scope that was never written`() {
        val prefs = mutablePreferencesOf()
        assertNull(specFor(prefs, "comic-1"))
    }

    @Test
    fun `resolveGlobalSpec falls back to None when the global scope was never written`() {
        val prefs = mutablePreferencesOf()
        assertEquals(PageFilterSpec.None, resolveGlobalSpec(prefs))
    }

    @Test
    fun `resolveGlobalSpec returns the saved spec once the global scope is written`() {
        val globalSpec = PageFilterSpec(contrast = 0.3f)
        val prefs = mutablePreferencesOf()
        writeFilterSpec(prefs, "global", globalSpec)
        assertEquals(globalSpec, resolveGlobalSpec(prefs))
    }

    @Test
    fun `resolveFilterSpec prefers the per-comic override over the global default`() {
        val globalSpec = PageFilterSpec(brightness = -0.2f)
        val comicSpec = PageFilterSpec(sepia = true)
        val prefs = mutablePreferencesOf()
        writeFilterSpec(prefs, "global", globalSpec)
        writeFilterSpec(prefs, "comic-1", comicSpec)

        assertEquals(comicSpec, resolveFilterSpec(prefs, "comic-1"))
        // A different comic with no override still falls through to the global default.
        assertEquals(globalSpec, resolveFilterSpec(prefs, "comic-2"))
    }

    @Test
    fun `resolveFilterSpec falls back to None when neither scope is set`() {
        val prefs = mutablePreferencesOf()
        assertEquals(PageFilterSpec.None, resolveFilterSpec(prefs, "comic-1"))
    }
}
