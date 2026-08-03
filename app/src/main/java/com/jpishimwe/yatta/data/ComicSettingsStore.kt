package com.jpishimwe.yatta.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.ReadProgressEntity
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Per-comic reading settings persisted across app launches. Keyed by [comicId] (the SHA-256 hash
 * prefix of the comic's content URI). Phase 2 implementation: [RoomComicSettingsStore] backed by
 * Room with lazy fall-through to [DataStoreComicSettingsStore] for migration.
 */
interface ComicSettingsStore {
    suspend fun load(comicId: String): ComicSettings?

    suspend fun save(
        comicId: String,
        settings: ComicSettings,
    )
}

/** Per-comic settings persisted across restarts. [completed] is authoritative (set by the reader). */
data class ComicSettings(
    val page: Int,
    val readingMode: ReadingMode,
    val direction: ReadingDirection,
    val fitMode: FitMode,
    val completed: Boolean = false,
    /**
     * True only when [readingMode] was an explicit user pick (reader mode picker). A mode that was
     * merely saved alongside page progress leaves this false, so the window-width spread⇄single
     * default (Pillar A / `resolveReadingMode`) can still apply on the next open.
     */
    val readingModePinned: Boolean = false,
    /**
     * True only when [direction] was an explicit user pick (reader chrome's direction toggle). A
     * direction that was merely saved alongside page progress leaves this false, so the series /
     * `ComicInfo.xml` chain (`resolveReadingDirection`) can still apply on the next open.
     */
    val directionPinned: Boolean = false,
)

private val Context.comicSettingsDataStore by preferencesDataStore(name = "comic_settings")

/** Phase-1 DataStore implementation; kept as the lazy-migration fallback for [RoomComicSettingsStore]. */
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
            return ComicSettings(
                page = page,
                readingMode = mode,
                direction = dir,
                fitMode = fit,
                completed = false,
                readingModePinned = prefs[booleanPreferencesKey("${comicId}_mode_pinned")] ?: false,
                // Still live as the lazy-migration fallback; a legacy row loads as unpinned, which
                // is the correct default (see ComicSettings.directionPinned's KDoc).
                directionPinned = prefs[booleanPreferencesKey("${comicId}_dir_pinned")] ?: false,
            )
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
                prefs[booleanPreferencesKey("${comicId}_mode_pinned")] = settings.readingModePinned
                prefs[booleanPreferencesKey("${comicId}_dir_pinned")] = settings.directionPinned
            }
        }
    }

/**
 * Room-backed [ComicSettingsStore]. On first load after upgrade, falls through to
 * [DataStoreComicSettingsStore] and migrates the result into Room — nothing is lost.
 */
@Singleton
class RoomComicSettingsStore
    @Inject
    constructor(
        private val readProgressDao: ReadProgressDao,
        private val fallback: DataStoreComicSettingsStore,
    ) : ComicSettingsStore {
        override suspend fun load(comicId: String): ComicSettings? {
            val row = readProgressDao.getByHash(comicId)
            if (row != null) {
                return ComicSettings(
                    page = row.page,
                    readingMode =
                        runCatching {
                            ReadingMode.valueOf(
                                row.readingMode,
                            )
                        }.getOrDefault(ReadingMode.Single),
                    direction =
                        runCatching {
                            ReadingDirection.valueOf(row.direction)
                        }.getOrDefault(ReadingDirection.Ltr),
                    fitMode =
                        runCatching {
                            FitMode.valueOf(
                                row.fitMode,
                            )
                        }.getOrDefault(FitMode.Screen),
                    completed = row.completed,
                    readingModePinned = row.readingModePinned,
                    directionPinned = row.directionPinned,
                )
            }
            val legacy = fallback.load(comicId) ?: return null
            save(comicId, legacy)
            return legacy
        }

        override suspend fun save(
            comicId: String,
            settings: ComicSettings,
        ) {
            readProgressDao.upsert(
                ReadProgressEntity(
                    comicHash = comicId,
                    page = settings.page,
                    readingMode = settings.readingMode.name,
                    direction = settings.direction.name,
                    fitMode = settings.fitMode.name,
                    completed = settings.completed,
                    lastReadAt = System.currentTimeMillis(),
                    readingModePinned = settings.readingModePinned,
                    directionPinned = settings.directionPinned,
                ),
            )
        }
    }
