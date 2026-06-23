package com.jpishimwe.yatta.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Per-comic reading settings persisted across app launches. Keyed by [comicId] (the SHA-256 hash
 * of the comic's content URI). Migrated to the Room ReadProgress table in Phase 2.
 */
interface ComicSettingsStore {
    suspend fun load(comicId: String): ComicSettings?

    suspend fun save(
        comicId: String,
        settings: ComicSettings,
    )
}

/** The four per-comic settings persisted across restarts. */
data class ComicSettings(
    val page: Int,
    val readingMode: ReadingMode,
    val direction: ReadingDirection,
    val fitMode: FitMode,
)

private val Context.comicSettingsDataStore by preferencesDataStore(name = "comic_settings")

@Singleton
class DataStoreComicSettingsStore
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : ComicSettingsStore {
        private val ds = context.comicSettingsDataStore

        override suspend fun load(comicId: String): ComicSettings? {
            val prefs = ds.data.firstOrNull() ?: return null
            val page = prefs[intPreferencesKey("${comicId}_page")] ?: return null
            val mode =
                prefs[stringPreferencesKey("${comicId}_mode")]
                    ?.let { runCatching { ReadingMode.valueOf(it) }.getOrNull() } ?: return null
            val dir =
                prefs[stringPreferencesKey("${comicId}_dir")]
                    ?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }
                    ?: return null
            val fit =
                prefs[stringPreferencesKey("${comicId}_fit")]
                    ?.let { runCatching { FitMode.valueOf(it) }.getOrNull() } ?: return null
            return ComicSettings(page = page, readingMode = mode, direction = dir, fitMode = fit)
        }

        override suspend fun save(
            comicId: String,
            settings: ComicSettings,
        ) {
            ds.edit { prefs ->
                prefs[intPreferencesKey("${comicId}_page")] = settings.page
                prefs[stringPreferencesKey("${comicId}_mode")] = settings.readingMode.name
                prefs[stringPreferencesKey("${comicId}_dir")] = settings.direction.name
                prefs[stringPreferencesKey("${comicId}_fit")] = settings.fitMode.name
            }
        }
    }
