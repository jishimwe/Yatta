package com.jpishimwe.yatta.ui.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric, not a plain unit test: this is what actually proves the Layer 1 `sourceSets` wiring
 * (`app/build.gradle.kts`'s `getByName("main") { assets.srcDirs(files("$rootDir/licenses")) }`)
 * works end-to-end for these specific files — it needs a real merged `Context`/`AssetManager`,
 * confirmed available under `testDebugUnitTest` via `unitTests.isIncludeAndroidResources = true`.
 * `ApplicationProvider.getApplicationContext()` needs no new test dependency: `androidx.test:core`
 * is already a transitive `compile`-scope dependency of `ui-test-junit4-android`. Plays the same
 * role for these bundled assets that `MigrationTest` already plays for the schema-export assets.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AboutLicensesViewModelTest {
    @Test
    fun uiStateReachesLoadedWithAllThreeBundledLicensesInOrder() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val viewModel = AboutLicensesViewModel(context, UnconfinedTestDispatcher(testScheduler))

            viewModel.uiState.test {
                // Loading may or may not be observed first depending on dispatcher timing under
                // UnconfinedTestDispatcher — skip straight past it if it is.
                var state = awaitItem()
                if (state is AboutLicensesUiState.Loading) {
                    state = awaitItem()
                }
                val loaded = state as AboutLicensesUiState.Loaded
                assertEquals(3, loaded.licenses.size)

                assertEquals("Bricolage Grotesque", loaded.licenses[0].title)
                assertEquals("OFL-1.1", loaded.licenses[0].spdxId)
                assertTrue(loaded.licenses[0].body.contains("SIL OPEN FONT LICENSE"))

                assertEquals("Hanken Grotesk", loaded.licenses[1].title)
                assertEquals("OFL-1.1", loaded.licenses[1].spdxId)
                assertTrue(loaded.licenses[1].body.contains("SIL OPEN FONT LICENSE"))

                assertEquals("Phosphor Icons", loaded.licenses[2].title)
                assertEquals("MIT", loaded.licenses[2].spdxId)
                assertTrue(loaded.licenses[2].body.contains("MIT License"))

                cancelAndIgnoreRemainingEvents()
            }
        }
}
