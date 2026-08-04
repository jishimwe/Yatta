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
import javax.inject.Qualifier
import javax.inject.Singleton

private const val FILTER_SETTINGS_DATASTORE_NAME = "filter_settings"

/** Marks the `DataStore<Preferences>` behind `FilterSettingsStore` — [AppSettingsModule] already
 * provides an unqualified `DataStore<Preferences>`, so a second unqualified binding would be a
 * duplicate-binding compile error. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FilterSettings

/** `FilterSettingsStore`'s DataStore, provided directly (the [AppSettingsModule] idiom — see its
 * own KDoc) so tests can construct their own instance instead of sharing the app's process-lifetime
 * one. */
@Module
@InstallIn(SingletonComponent::class)
object FilterSettingsModule {
    @Provides
    @Singleton
    @FilterSettings
    fun provideFilterSettingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(FILTER_SETTINGS_DATASTORE_NAME) },
        )
}
