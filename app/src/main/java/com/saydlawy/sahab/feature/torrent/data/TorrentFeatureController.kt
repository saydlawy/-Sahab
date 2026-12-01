package com.saydlawy.sahab.feature.torrent.data

import android.content.Context
import com.saydlawy.sahab.feature.torrent.api.AddonMetaDetail
import com.saydlawy.sahab.feature.torrent.api.TorrentFeatureBridge
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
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
            val disabledCats = addon.catalogs.filterNot { it.enabled }.joinToString(",") { it.key }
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
