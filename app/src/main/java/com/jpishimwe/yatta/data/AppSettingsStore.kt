package com.jpishimwe.yatta.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jpishimwe.yatta.model.AppSettings
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.TitleLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val KEY_DEFAULT_READING_DIRECTION = stringPreferencesKey("default_reading_direction")
private val KEY_DEFAULT_READING_MODE = stringPreferencesKey("default_reading_mode")
private val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
private val KEY_TITLE_LANGUAGE = stringPreferencesKey("title_language")
private val KEY_SERIES_RENORMALIZED = booleanPreferencesKey("series_renormalized")
private val KEY_WRITE_METADATA_TO_FILES = booleanPreferencesKey("write_metadata_to_files")

/**
 * App-wide preferences (Preferences DataStore, `app_settings`) — distinct from
 * [ComicSettingsStore], which is per-comic reading state.
 */
@Singleton
class AppSettingsStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        val settings: Flow<AppSettings> =
            dataStore.data
                .catch { error ->
                    if (error is IOException) emit(emptyPreferences()) else throw error
                }.map { prefs ->
                    AppSettings(
                        defaultReadingDirection =
                            prefs[KEY_DEFAULT_READING_DIRECTION]
                                ?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }
                                ?: ReadingDirection.Ltr,
                        defaultReadingMode =
                            prefs[KEY_DEFAULT_READING_MODE]
                                ?.let { runCatching { ReadingMode.valueOf(it) }.getOrNull() }
                                ?: ReadingMode.Single,
                        reduceMotion = prefs[KEY_REDUCE_MOTION] ?: false,
                        titleLanguage =
                            prefs[KEY_TITLE_LANGUAGE]
                                ?.let { runCatching { TitleLanguage.valueOf(it) }.getOrNull() }
                                ?: TitleLanguage.English,
                        writeMetadataToFiles = prefs[KEY_WRITE_METADATA_TO_FILES] ?: true,
                    )
                }

        suspend fun setDefaultReadingDirection(direction: ReadingDirection) {
            dataStore.edit { it[KEY_DEFAULT_READING_DIRECTION] = direction.name }
        }

        suspend fun setDefaultReadingMode(mode: ReadingMode) {
            dataStore.edit { it[KEY_DEFAULT_READING_MODE] = mode.name }
        }

        suspend fun setReduceMotion(enabled: Boolean) {
            dataStore.edit { it[KEY_REDUCE_MOTION] = enabled }
        }

        suspend fun setTitleLanguage(language: TitleLanguage) {
            dataStore.edit { it[KEY_TITLE_LANGUAGE] = language.name }
        }

        suspend fun setWriteMetadataToFiles(enabled: Boolean) {
            dataStore.edit { it[KEY_WRITE_METADATA_TO_FILES] = enabled }
        }

        /** [SeriesRenormalizer]'s one-shot marker — deliberately not a field on [AppSettings]: that
         * model is user-facing preferences the settings UI binds to, and no user ever sets this. */
        suspend fun setSeriesRenormalized(renormalized: Boolean) {
            dataStore.edit { it[KEY_SERIES_RENORMALIZED] = renormalized }
        }

        suspend fun isSeriesRenormalized(): Boolean =
            dataStore.data.map { it[KEY_SERIES_RENORMALIZED] ?: false }.first()
    }
