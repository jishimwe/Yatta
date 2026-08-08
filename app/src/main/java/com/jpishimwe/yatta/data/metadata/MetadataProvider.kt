package com.jpishimwe.yatta.data.metadata

import com.jpishimwe.yatta.model.SeriesAggregate
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage

/**
 * A remote source of series metadata. [com.jpishimwe.yatta.data.metadata.remote.MangaDexProvider] is
 * the only production implementation today; Comic Vine (Western comics) is designed for behind this
 * same interface but not built in this pass. The UI and [com.jpishimwe.yatta.data.metadata.match.VolumeMatcher]
 * never know which provider answered.
 */
interface MetadataProvider {
    /**
     * Free-text title search, ranked by the provider's own relevance. [titleLanguage] decides which
     * localized title lands on [SeriesMetadata.title] — the caller's job (typically the user's
     * `AppSettingsStore` preference), never this interface's or its implementation's, so the
     * provider stays stateless and testable.
     */
    suspend fun search(
        query: String,
        titleLanguage: TitleLanguage = TitleLanguage.English,
    ): Result<List<SeriesMetadata>>

    /** The volume/chapter structure for a series id previously returned by [search]. */
    suspend fun aggregate(seriesId: String): Result<SeriesAggregate>
}
