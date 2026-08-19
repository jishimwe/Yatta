package com.jpishimwe.yatta.model

/**
 * App-wide user preferences — distinct from [com.jpishimwe.yatta.data.ComicSettings], which is
 * per-comic reading state. Persisted via `AppSettingsStore`.
 */
data class AppSettings(
    val defaultReadingDirection: ReadingDirection = ReadingDirection.Ltr,
    /** Seeds `ReaderUiState.Loaded.readingMode` when a comic has never been opened before (no saved
     * `ComicSettings` row) — the window-width Single⇄Spread auto-switch (`resolveReadingMode`) still
     * applies on top of it unless the mode is pinned, so this is only felt in practice for
     * `WebtoonVertical`/`ContinuousHorizontal`, the two modes that resolver leaves alone. */
    val defaultReadingMode: ReadingMode = ReadingMode.Single,
    /** App-level override; ORs with the system "remove animations" read — see `effectiveReducedMotion`. */
    val reduceMotion: Boolean = false,
    val titleLanguage: TitleLanguage = TitleLanguage.English,
    /** Consent gate for `MetadataWriter` (#35): true rewrites `ComicInfo.xml` into the archive on
     * every metadata edit, matching every release before this setting existed. False keeps edits in
     * Room only — see `GatingMetadataWriter`, the single choke point every write passes through. */
    val writeMetadataToFiles: Boolean = true,
)
