package com.jpishimwe.yatta.model

import kotlinx.serialization.Serializable

/**
 * One editable field of [ComicMetadata] — shared by the combined comic sheet's edit form
 * (`ui.comic`) and the auto-fetch overlay (`data.metadata.write.MetadataApplier`), which is why
 * this lives in `model/` rather than either UI package: a per-comic lock (D3) is written by the UI
 * and read by the data layer, so the enum can't belong to just one side.
 *
 * `@Serializable` so it rides inside [com.jpishimwe.yatta.data.metadata.write.MetadataWriteItem]
 * (JSON handoff to `MetadataWriteWorker`) without extra ceremony.
 */
@Serializable
enum class MetadataField {
    Title,
    Series,
    IssueNumber,
    Volume,
    Summary,
    Writer,
    Penciller,
    Genre,
    Publisher,
    Year,
}

/** Comma-joined field names — the `comics.locked_fields` column format (D3). Empty set → `""`. */
fun Set<MetadataField>.serializeLockedFields(): String = joinToString(",") { it.name }

/** The inverse of [serializeLockedFields]. Unknown/blank tokens are dropped rather than failing —
 * this is user-facing persisted state, not a wire format worth crashing over. */
fun String.toLockedFields(): Set<MetadataField> =
    split(",")
        .mapNotNull { token -> runCatching { MetadataField.valueOf(token.trim()) }.getOrNull() }
        .toSet()
