package com.jpishimwe.yatta.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private const val APP_SETTINGS_DATASTORE_NAME = "app_settings"

/** App-wide preferences DataStore, provided directly (not the `Context.preferencesDataStore`
 * property-delegate pattern [ReaderModule] uses for comic settings) so tests can construct their
 * own instance via [PreferenceDataStoreFactory] instead of sharing the app's process-lifetime one. */
@Module
@InstallIn(SingletonComponent::class)
object AppSettingsModule {
    @Provides
    @Singleton
    fun provideAppSettingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(APP_SETTINGS_DATASTORE_NAME) },
        )
}
