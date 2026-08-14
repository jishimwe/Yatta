package com.jpishimwe.yatta.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import com.jpishimwe.yatta.di.FilterSettings
import com.jpishimwe.yatta.model.PageFilterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The scope key [PageFilterSpec] falls back to when no per-comic override is saved. */
private const val GLOBAL_SCOPE = "global"

/**
 * Per-comic and global [PageFilterSpec] persistence (Preferences DataStore, `filter_settings`) —
 * mirrors [AppSettingsStore]'s constructor-injected idiom, not [ComicSettingsStore]'s
 * `Context.preferencesDataStore` delegate (D8, phase5-remainder-plan §4.1).
 *
 * [load] falls through per-comic → global → [PageFilterSpec.None]. A `null` [save] scope writes the
 * global default; every other value writes that comic's override.
 */
@Singleton
class FilterSettingsStore
    @Inject
    constructor(
        @param:FilterSettings private val dataStore: DataStore<Preferences>,
    ) {
        /** The global scope alone, never resolved through a per-comic override — [load] can't be
         * used for this since it always resolves *through* the per-comic scope first (D3, #33). */
        val globalDefault: Flow<PageFilterSpec> =
            dataStore.data
                .catch { error ->
                    if (error is IOException) emit(emptyPreferences()) else throw error
                }.map(::resolveGlobalSpec)

        suspend fun load(comicId: String): PageFilterSpec {
            val prefs =
                dataStore.data
                    .catch { error ->
                        if (error is IOException) emit(emptyPreferences()) else throw error
                    }.first()
            return resolveFilterSpec(prefs, comicId)
        }

        suspend fun save(
            comicId: String?,
            spec: PageFilterSpec,
        ) {
            val scope = comicId ?: GLOBAL_SCOPE
            dataStore.edit { prefs -> writeFilterSpec(prefs, scope, spec) }
        }
    }

/** Per-comic-over-global fall-through, factored out of [FilterSettingsStore.load] so it's testable
 * against a plain in-memory [Preferences] instance — no DataStore file I/O required. */
internal fun resolveFilterSpec(
    prefs: Preferences,
    comicId: String,
): PageFilterSpec = specFor(prefs, comicId) ?: specFor(prefs, GLOBAL_SCOPE) ?: PageFilterSpec.None

/** The global scope alone, with no per-comic fall-through — factored out the same way as
 * [resolveFilterSpec] so it's testable against a plain in-memory [Preferences] instance. */
internal fun resolveGlobalSpec(prefs: Preferences): PageFilterSpec =
    specFor(prefs, GLOBAL_SCOPE) ?: PageFilterSpec.None

/** Null when [scope] was never [writeFilterSpec]-written — the "set" sentinel distinguishes "never
 * saved" from "saved as all-default", which would otherwise both read back as every key missing. */
internal fun specFor(
    prefs: Preferences,
    scope: String,
): PageFilterSpec? {
    if (prefs[booleanPreferencesKey(scopeKey(scope, "set"))] != true) return null
    return PageFilterSpec(
        grayscale = prefs[booleanPreferencesKey(scopeKey(scope, "grayscale"))] ?: false,
        sepia = prefs[booleanPreferencesKey(scopeKey(scope, "sepia"))] ?: false,
        brightness = prefs[floatPreferencesKey(scopeKey(scope, "brightness"))] ?: 0f,
        contrast = prefs[floatPreferencesKey(scopeKey(scope, "contrast"))] ?: 0f,
        saturation = prefs[floatPreferencesKey(scopeKey(scope, "saturation"))] ?: 0f,
        denoise = prefs[floatPreferencesKey(scopeKey(scope, "denoise"))] ?: 0f,
        sharpen = prefs[booleanPreferencesKey(scopeKey(scope, "sharpen"))] ?: false,
        autoCrop = prefs[booleanPreferencesKey(scopeKey(scope, "autocrop"))] ?: false,
    )
}

internal fun writeFilterSpec(
    prefs: MutablePreferences,
    scope: String,
    spec: PageFilterSpec,
) {
    prefs[booleanPreferencesKey(scopeKey(scope, "set"))] = true
    prefs[booleanPreferencesKey(scopeKey(scope, "grayscale"))] = spec.grayscale
    prefs[booleanPreferencesKey(scopeKey(scope, "sepia"))] = spec.sepia
    prefs[floatPreferencesKey(scopeKey(scope, "brightness"))] = spec.brightness
    prefs[floatPreferencesKey(scopeKey(scope, "contrast"))] = spec.contrast
    prefs[floatPreferencesKey(scopeKey(scope, "saturation"))] = spec.saturation
    prefs[floatPreferencesKey(scopeKey(scope, "denoise"))] = spec.denoise
    prefs[booleanPreferencesKey(scopeKey(scope, "sharpen"))] = spec.sharpen
    prefs[booleanPreferencesKey(scopeKey(scope, "autocrop"))] = spec.autoCrop
}

private fun scopeKey(
    scope: String,
    field: String,
) = "${scope}_$field"
