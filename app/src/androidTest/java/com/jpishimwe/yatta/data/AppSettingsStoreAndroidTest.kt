package com.jpishimwe.yatta.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [AppSettingsStore] over the real Hilt-provided `app_settings` Preferences DataStore file —
 * `AppSettingsModule` provides a genuine on-disk [DataStore], not a fake, specifically so tests can
 * exercise it (see that module's own KDoc). Orchestrator's `clearPackageData` is what makes
 * [defaultsOnFirstRead] trustworthy: each test method starts from a package with no
 * `app_settings.preferences_pb` file at all, not merely an empty one left by a previous test.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class AppSettingsStoreAndroidTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @javax.inject.Inject
    lateinit var appSettingsStore: AppSettingsStore

    private lateinit var context: Context

    @Before
    fun setUp() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun defaultsOnFirstRead() =
        runTest {
            val settings = appSettingsStore.settings.first()
            assertEquals(ReadingDirection.Ltr, settings.defaultReadingDirection)
            assertFalse(settings.reduceMotion)
            assertEquals(TitleLanguage.English, settings.titleLanguage)
            assertFalse(appSettingsStore.isSeriesRenormalized())
        }

    @Test
    fun writeThenReadBack_allSettings() =
        runTest {
            appSettingsStore.setDefaultReadingDirection(ReadingDirection.Rtl)
            appSettingsStore.setReduceMotion(true)
            appSettingsStore.setTitleLanguage(TitleLanguage.Romaji)
            appSettingsStore.setSeriesRenormalized(true)

            val settings = appSettingsStore.settings.first()
            assertEquals(ReadingDirection.Rtl, settings.defaultReadingDirection)
            assertEquals(true, settings.reduceMotion)
            assertEquals(TitleLanguage.Romaji, settings.titleLanguage)
            // Not a field on AppSettings (D5) — read back through its own accessor.
            assertEquals(true, appSettingsStore.isSeriesRenormalized())
        }

    /**
     * Proves the setting is backed by a real *file*, not merely by the one [DataStore] object the
     * Hilt singleton happens to hold in memory: a second, completely independent [DataStore]
     * pointed at the same underlying `app_settings.preferences_pb` path observes what the first one
     * wrote.
     *
     * DataStore enforces at most one *active* connection per file (`FileStorage.createConnection`
     * throws `"There are multiple DataStores active for the same file"` otherwise), so the two
     * instances here are used strictly one at a time: the independent instance writes and then has
     * its owning [CoroutineScope] cancelled-and-joined (so its connection is released — the
     * `onClose` callback that frees the file lock runs as part of that scope tearing down) *before*
     * the Hilt-injected instance ever touches the file for the first time in this test.
     */
    @Test
    fun secondIndependentDataStoreInstanceObservesThePersistedValue() =
        runTest {
            val independentJob = SupervisorJob()
            val independentScope = CoroutineScope(independentJob + Dispatchers.IO)
            val independentDataStore: DataStore<Preferences> =
                PreferenceDataStoreFactory.create(
                    scope = independentScope,
                    produceFile = { context.preferencesDataStoreFile(APP_SETTINGS_DATASTORE_NAME) },
                )
            AppSettingsStore(independentDataStore).setDefaultReadingDirection(ReadingDirection.Rtl)
            independentJob.cancelAndJoin()

            // First-ever touch of the Hilt-owned DataStore in this test — the independent instance's
            // connection is already released, so this is safe.
            val settings = appSettingsStore.settings.first()
            assertEquals(ReadingDirection.Rtl, settings.defaultReadingDirection)
        }

    private companion object {
        // Mirrors the private constant of the same name in AppSettingsModule — there's no public
        // constant to import, and hardcoding it here is what "same file, independent instance"
        // actually requires.
        const val APP_SETTINGS_DATASTORE_NAME = "app_settings"
    }
}
