package com.saydlawy.sahab.feature.torrent.data

import android.content.Context
import com.saydlawy.sahab.feature.torrent.api.AddonMetaDetail
import com.saydlawy.sahab.feature.torrent.api.TorrentFeatureBridge
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonDirectoryEntry
import com.saydlawy.sahab.feature.torrent.domain.AddonSubtitleCandidate
import com.saydlawy.sahab.feature.torrent.domain.TorrentAddonConfig
import com.saydlawy.sahab.feature.torrent.domain.TorrentEngineMode
import com.saydlawy.sahab.feature.torrent.domain.TorrentResolutionResult
import com.saydlawy.sahab.feature.torrent.domain.TorrentSettings
import com.saydlawy.sahab.feature.torrent.domain.TorrentStreamCandidate
import com.saydlawy.sahab.feature.torrent.local.TorrentPreferences
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient

class TorrentFeatureController(
    context: Context,
    okHttpClient: OkHttpClient,
) : TorrentFeatureBridge {

    val preferences = TorrentPreferences(context)
    val addonClient = StremioAddonClient(okHttpClient)
    private val torrServerEngine = TorrServerEngine(okHttpClient)
    private val torrServerDiscovery = TorrServerDiscovery(okHttpClient)
    private val debridEngine = DebridEngine(okHttpClient)
    private val youTubeExtractor = YouTubeStreamExtractor(okHttpClient)

    @Volatile private var cachedCatalogRows: List<AddonCatalogRow> = emptyList()
    @Volatile private var cachedCatalogSignature: String = ""
    @Volatile private var cachedCatalogAtMs: Long = 0L

    override val isFeatureCompiled: Boolean = true
    override val settings: StateFlow<TorrentSettings> = preferences.settings

    override fun isEnabledAndReady(): Boolean {
        val cur = preferences.current
        return cur.enabled && cur.hasConfiguredAddons
    }

    override suspend fun searchAddonCatalogs(query: String): List<AddonCatalogItem> {
        val cur = preferences.current
        if (!cur.enabled || !cur.hasConfiguredAddons || query.isBlank()) return emptyList()
        return addonClient.searchCatalogItems(cur.addons, query)
    }

    override suspend fun fetchCatalogRows(forceRefresh: Boolean): List<AddonCatalogRow> {
        val cur = preferences.current
        if (!cur.enabled || !cur.hasConfiguredAddons) {
            cachedCatalogRows = emptyList()
            cachedCatalogSignature = ""
            return emptyList()
        }
        val sig = cur.addons.filter { it.enabled }.joinToString("|") { addon ->
            val disabledCats = addon.catalogs.filterNot { it.enabled && it.showOnHome }.joinToString(",") { it.key }
            "${addon.id}:${addon.manifestUrl}:$disabledCats"
        }
        val now = System.currentTimeMillis()
        if (!forceRefresh && sig == cachedCatalogSignature && (now - cachedCatalogAtMs) < 15 * 60_000L && cachedCatalogRows.isNotEmpty()) {
            return cachedCatalogRows
        }
        val rows = addonClient.fetchCatalogRows(cur.addons)
        cachedCatalogRows = rows
        cachedCatalogSignature = sig
        cachedCatalogAtMs = now
        return rows
    }

    override suspend fun fetchDirectAddonStreams(
        addonId: String,
        type: String,
        itemId: String,
    ): List<TorrentStreamCandidate> {
        val cur = preferences.current
        if (!cur.enabled || !cur.hasConfiguredAddons) return emptyList()
        return addonClient.fetchDirectAddonStreams(cur.addons, addonId, type, itemId)
    }

    override suspend fun fetchAddonMeta(
        addonId: String,
        type: String,
        itemId: String,
    ): AddonMetaDetail? {
        val cur = preferences.current
        if (!cur.enabled || !cur.hasConfiguredAddons) return null
        return addonClient.fetchAddonMeta(cur.addons, addonId, type, itemId)
    }

    override suspend fun fetchSubtitles(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?,
        videoSize: Long?,
        filename: String?,
    ): List<AddonSubtitleCandidate> {
        val cur = preferences.current
        if (!cur.enabled || !cur.hasConfiguredAddons) return emptyList()
        return addonClient.fetchSubtitles(
            addons = cur.addons,
            imdbId = imdbId,
            isSeries = isSeries,
            season = season,
            episode = episode,
            videoSize = videoSize,
            filename = filename,
        )
    }

    override suspend fun fetchCatalogPage(
        addonId: String,
        catalogType: String,
        catalogId: String,
        genre: String?,
        skip: Int,
    ): List<AddonCatalogItem> {
        val cur = preferences.current
        if (!cur.enabled) return emptyList()
        val addon = cur.addons.firstOrNull { it.id == addonId && it.enabled } ?: return emptyList()
        return addonClient.fetchCatalogPage(addon, catalogType, catalogId, genre, skip)
    }

    override suspend fun fetchAddonCatalog(
        addonId: String,
        catalogType: String,
        catalogId: String,
    ): List<AddonDirectoryEntry> {
        val cur = preferences.current
        val addon = cur.addons.firstOrNull { it.id == addonId } ?: return emptyList()
        return addonClient.fetchAddonCatalog(addon, catalogType, catalogId)
    }

    override suspend fun pingAddon(manifestUrl: String): Result<Long> =
        addonClient.pingAddon(manifestUrl)

    override suspend fun fetchStreams(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?,
        tmdbId: Int?,
        searchTitle: String?,
    ): List<TorrentStreamCandidate> {
        val cur = preferences.current
        if (!cur.enabled || !cur.hasConfiguredAddons) return emptyList()
        return addonClient.fetchAllStreams(
            addons = cur.addons,
            imdbId = imdbId,
            isSeries = isSeries,
            season = season,
            episode = episode,
            tmdbId = tmdbId,
            searchTitle = searchTitle,
        )
    }

    override suspend fun resolveForPlayback(candidate: TorrentStreamCandidate): TorrentResolutionResult {
        if (!candidate.isPlayableInApp) {
            return TorrentResolutionResult.Error("هذا المصدر رابط خارجي غير مدعوم للتشغيل داخل التطبيق.")
        }
        val ytCandidateUrl = listOfNotNull(candidate.directUrl, candidate.externalUrl)
            .firstOrNull { YouTubeStreamExtractor.isYouTubeUrl(it) }
        if (ytCandidateUrl != null || candidate.isYouTube) {
            val targetUrl = ytCandidateUrl ?: candidate.directUrl ?: candidate.externalUrl.orEmpty()
            val extracted = youTubeExtractor.extract(targetUrl)
            return if (extracted != null) {
                TorrentResolutionResult.Ready(
                    streamUrl = extracted.streamUrl,
                    headers = candidate.headers + extracted.headers,
                    audioUrl = extracted.audioUrl,
                )
            } else {
                TorrentResolutionResult.Error(youTubeExtractor.lastError ?: "تعذّر استخراج بث يوتيوب المباشر")
            }
        }
        if (candidate.isDirectHttp) {
            return TorrentResolutionResult.Ready(
                streamUrl = candidate.directUrl!!,
                headers = candidate.headers,
            )
        }
        val cur = preferences.current
        return when (cur.engineMode) {
            TorrentEngineMode.TORRSERVER -> torrServerEngine.resolve(candidate, ensureWorkingTorrServer(cur))
            TorrentEngineMode.REAL_DEBRID,
            TorrentEngineMode.TORBOX,
            TorrentEngineMode.DEEPBRID -> debridEngine.resolve(candidate, cur)
            TorrentEngineMode.AUTO -> {
                if (cur.debridApiKey.isNotBlank()) {
                    debridEngine.resolve(candidate, cur)
                } else {
                    torrServerEngine.resolve(candidate, ensureWorkingTorrServer(cur))
                }
            }
        }
    }

    override suspend fun onPlaybackStopped(torrServerHash: String?) {
        val hash = torrServerHash?.trim().orEmpty()
        if (hash.isNotBlank()) {
            torrServerEngine.cleanup(hash, preferences.current)
        }
    }

    suspend fun installOrRefreshAddon(
        manifestUrl: String,
        existingId: String = "",
        customName: String = "",
    ): Result<TorrentAddonConfig> {
        return addonClient.fetchManifestConfig(manifestUrl, existingId).onSuccess { parsed ->
            val finalConfig = if (customName.isNotBlank()) parsed.copy(name = customName.trim()) else parsed
            preferences.addOrUpdateAddon(finalConfig)
            cachedCatalogSignature = ""
        }
    }

    override suspend fun testTorrServerConnection(): Result<String> =
        torrServerEngine.testConnection(ensureWorkingTorrServer(preferences.current))

    private suspend fun ensureWorkingTorrServer(cur: TorrentSettings): TorrentSettings {
        val headers = if (cur.torrServerUser.isNotBlank() || cur.torrServerPass.isNotBlank()) {
            mapOf("Authorization" to okhttp3.Credentials.basic(cur.torrServerUser, cur.torrServerPass))
        } else {
            emptyMap()
        }
        val discovered = torrServerDiscovery.findWorkingServer(cur.torrServerUrl, headers) ?: return cur
        val normalizedCurrent = cur.torrServerUrl.trim().trimEnd('/')
        if (discovered != normalizedCurrent) {
            preferences.setTorrServer(discovered, cur.torrServerUser, cur.torrServerPass)
            return cur.copy(torrServerUrl = discovered)
        }
        return cur
    }
}
