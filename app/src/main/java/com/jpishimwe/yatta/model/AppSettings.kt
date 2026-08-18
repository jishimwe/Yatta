package com.jpishimwe.yatta.model

/**
 * App-wide user preferences — distinct from [com.jpishimwe.yatta.data.ComicSettings], which is
 * per-comic reading state. Persisted via `AppSettingsStore`.
 */
data class AppSettings(
    val defaultReadingDirection: ReadingDirection = ReadingDirection.Ltr,
    /** App-level override; ORs with the system "remove animations" read — see `effectiveReducedMotion`. */
    val reduceMotion: Boolean = false,
    val titleLanguage: TitleLanguage = TitleLanguage.English,
    /** Consent gate for `MetadataWriter` (#35): true rewrites `ComicInfo.xml` into the archive on
     * every metadata edit, matching every release before this setting existed. False keeps edits in
     * Room only — see `GatingMetadataWriter`, the single choke point every write passes through. */
    val writeMetadataToFiles: Boolean = true,
)
