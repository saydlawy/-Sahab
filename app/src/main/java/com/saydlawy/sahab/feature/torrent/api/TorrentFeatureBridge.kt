package com.saydlawy.sahab.feature.torrent.api

import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonDirectoryEntry
import com.saydlawy.sahab.feature.torrent.domain.AddonSubtitleCandidate
import com.saydlawy.sahab.feature.torrent.domain.TorrentResolutionResult
import com.saydlawy.sahab.feature.torrent.domain.TorrentSettings
import com.saydlawy.sahab.feature.torrent.domain.TorrentStreamCandidate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow


data class AddonMetaEpisode(
    val id: String,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
)

data class AddonMetaDetail(
    val id: String,
    val type: String,
    val name: String,
    val imdbId: String? = null,
    val posterUrl: String? = null,
    val description: String? = null,
    val releaseYear: String? = null,
    val episodes: List<AddonMetaEpisode> = emptyList(),
)

interface TorrentFeatureBridge {
    val isFeatureCompiled: Boolean
    val settings: StateFlow<TorrentSettings>

    fun isEnabledAndReady(): Boolean

    suspend fun fetchStreams(
        imdbId: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        tmdbId: Int? = null,
        searchTitle: String? = null,
    ): List<TorrentStreamCandidate>

    suspend fun resolveForPlayback(candidate: TorrentStreamCandidate): TorrentResolutionResult

    suspend fun onPlaybackStopped(torrServerHash: String?)

    suspend fun fetchCatalogRows(forceRefresh: Boolean = false): List<AddonCatalogRow>

    suspend fun searchAddonCatalogs(query: String): List<AddonCatalogItem>

    suspend fun fetchDirectAddonStreams(addonId: String, type: String, itemId: String): List<TorrentStreamCandidate>

    suspend fun fetchAddonMeta(addonId: String, type: String, itemId: String): AddonMetaDetail?

    suspend fun fetchSubtitles(
        imdbId: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        videoSize: Long? = null,
        filename: String? = null,
    ): List<AddonSubtitleCandidate>

    suspend fun fetchCatalogPage(
        addonId: String,
        catalogType: String,
        catalogId: String,
        genre: String? = null,
        skip: Int = 0,
    ): List<AddonCatalogItem>

    suspend fun fetchAddonCatalog(
        addonId: String,
        catalogType: String = "all",
        catalogId: String = "community",
    ): List<AddonDirectoryEntry>

    suspend fun pingAddon(manifestUrl: String): Result<Long>

    suspend fun testTorrServerConnection(): Result<String>
}

object NoOpTorrentFeatureBridge : TorrentFeatureBridge {
    override val isFeatureCompiled: Boolean = false
    override val settings: StateFlow<TorrentSettings> = MutableStateFlow(TorrentSettings())
    override fun isEnabledAndReady(): Boolean = false

    override suspend fun fetchStreams(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?,
        tmdbId: Int?,
        searchTitle: String?,
    ): List<TorrentStreamCandidate> = emptyList()

    override suspend fun resolveForPlayback(candidate: TorrentStreamCandidate): TorrentResolutionResult =
        TorrentResolutionResult.Error("ميزة مصادر 4K غير مفعّلة في هذه النسخة.")

    override suspend fun onPlaybackStopped(torrServerHash: String?) = Unit

    override suspend fun fetchCatalogRows(forceRefresh: Boolean): List<AddonCatalogRow> = emptyList()

    override suspend fun searchAddonCatalogs(query: String): List<AddonCatalogItem> = emptyList()

    override suspend fun fetchDirectAddonStreams(addonId: String, type: String, itemId: String): List<TorrentStreamCandidate> = emptyList()

    override suspend fun fetchAddonMeta(addonId: String, type: String, itemId: String): AddonMetaDetail? = null

    override suspend fun fetchSubtitles(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?,
        videoSize: Long?,
        filename: String?,
    ): List<AddonSubtitleCandidate> = emptyList()

    override suspend fun fetchCatalogPage(
        addonId: String,
        catalogType: String,
        catalogId: String,
        genre: String?,
        skip: Int,
    ): List<AddonCatalogItem> = emptyList()

    override suspend fun fetchAddonCatalog(
        addonId: String,
        catalogType: String,
        catalogId: String,
    ): List<AddonDirectoryEntry> = emptyList()

    override suspend fun pingAddon(manifestUrl: String): Result<Long> =
        Result.failure(IllegalStateException("غير متاح في هذه النسخة"))

    override suspend fun testTorrServerConnection(): Result<String> =
        Result.failure(IllegalStateException("غير متاح في هذه النسخة"))
}
