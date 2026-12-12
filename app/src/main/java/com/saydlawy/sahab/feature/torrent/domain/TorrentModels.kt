package com.saydlawy.sahab.feature.torrent.domain

import kotlinx.serialization.Serializable

@Serializable
enum class TorrentEngineMode(val labelAr: String) {
    AUTO("تلقائي (رابط مباشر أو TorrServer / Debrid)"),
    TORRSERVER("TorrServer (مجاني - محلي أو شبكة)"),
    REAL_DEBRID("Real-Debrid (سحابي فوري)"),
    TORBOX("TorBox (سحابي فوري)"),
    DEEPBRID("Deepbrid (سحابي فوري)"),
}

@Serializable
data class AddonCatalogConfig(
    val id: String,
    val type: String,
    val name: String = "",
    val enabled: Boolean = true,
    val showOnHome: Boolean = true,
    val genres: List<String> = emptyList(),
    val supportsSkip: Boolean = false,
    val supportsSearch: Boolean = false,
) {
    val key: String get() = "$type:$id"
}

@Serializable
data class TorrentAddonConfig(
    val id: String,
    val name: String,
    val manifestUrl: String,
    val enabled: Boolean = true,
    val manifestId: String = "",
    val version: String = "",
    val description: String = "",
    val logo: String = "",
    val configurable: Boolean = false,
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val catalogs: List<AddonCatalogConfig> = emptyList(),
) {
    val baseUrl: String
        get() = normalizeManifestUrl(manifestUrl).removeSuffix("/manifest.json").trimEnd('/')

    val configureUrl: String
        get() = "$baseUrl/configure"

    val hasCatalogs: Boolean
        get() = catalogs.isNotEmpty() || resources.any { it.equals("catalog", ignoreCase = true) }

    val hasStreams: Boolean
        get() = resources.isEmpty() || resources.any { it.equals("stream", ignoreCase = true) }

    val hasSubtitles: Boolean
        get() = resources.any { it.equals("subtitles", ignoreCase = true) }

    val hasMeta: Boolean
        get() = resources.any { it.equals("meta", ignoreCase = true) }

    val hasAddonCatalog: Boolean
        get() = resources.any { it.equals("addon_catalog", ignoreCase = true) }

    fun supportsId(id: String): Boolean {
        if (idPrefixes.isEmpty()) return true
        return idPrefixes.any { prefix -> id.startsWith(prefix, ignoreCase = true) }
    }

    fun isCatalogEnabled(type: String, catalogId: String): Boolean {
        val found = catalogs.firstOrNull {
            it.type.equals(type, ignoreCase = true) && it.id == catalogId
        }
        return found?.enabled ?: true
    }

    companion object {
        fun normalizeManifestUrl(raw: String): String {
            var u = raw.trim()
            if (u.startsWith("stremio://", ignoreCase = true)) {
                u = "https://" + u.substring("stremio://".length)
            }
            if (u.isNotBlank() && !u.endsWith("/manifest.json", ignoreCase = true)) {
                u = u.trimEnd('/') + "/manifest.json"
            }
            return u
        }
    }
}

@Serializable
data class TorrentSettings(
    val enabled: Boolean = false,
    val engineMode: TorrentEngineMode = TorrentEngineMode.AUTO,
    val torrServerUrl: String = "http://127.0.0.1:8090",
    val torrServerUser: String = "",
    val torrServerPass: String = "",
    val debridApiKey: String = "",
    val addons: List<TorrentAddonConfig> = emptyList(),
    val preferArabicSubtitle: Boolean = true,
) {
    val hasConfiguredAddons: Boolean
        get() = addons.any { it.enabled && it.baseUrl.startsWith("http") }
}

data class AddonSubtitleCandidate(
    val id: String,
    val url: String,
    val lang: String,
    val addonName: String = "",
)

data class AddonDirectoryEntry(
    val manifestUrl: String,
    val name: String,
    val description: String = "",
    val logo: String = "",
    val version: String = "",
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
)

data class TorrentStreamCandidate(
    val id: String,
    val addonName: String,
    val rawTitle: String,
    val addonId: String = "",
    val directUrl: String? = null,
    val externalUrl: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val trackers: List<String> = emptyList(),
    val resolution: String = "",
    val resolutionRank: Int = 0,
    val sourceTag: String = "",
    val hdrTag: String = "",
    val audioTag: String = "",
    val sizeGb: Double? = null,
    val seeders: Int? = null,
    val isInstantCached: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val bingeGroup: String? = null,
    val filename: String? = null,
    val videoSize: Long? = null,
    val embeddedSubtitles: List<AddonSubtitleCandidate> = emptyList(),
) {
    val isDirectHttp: Boolean
        get() = !directUrl.isNullOrBlank() &&
            (directUrl.startsWith("http://", ignoreCase = true) || directUrl.startsWith("https://", ignoreCase = true))

    val isYouTube: Boolean
        get() = listOfNotNull(directUrl, externalUrl).any { url ->
            val u = url.lowercase()
            "youtube.com/" in u || "youtu.be/" in u || "m.youtube.com/" in u
        }

    val streamKind: StreamKind
        get() = when {
            isYouTube -> StreamKind.YOUTUBE
            isDirectHttp -> {
                val u = directUrl.orEmpty().lowercase()
                when {
                    ".m3u8" in u || "format=m3u8" in u || "/hls/" in u -> StreamKind.DIRECT_HLS
                    ".mpd" in u || "/dash/" in u -> StreamKind.DIRECT_DASH
                    else -> StreamKind.DIRECT_HTTP
                }
            }
            !infoHash.isNullOrBlank() && isInstantCached -> StreamKind.DEBRID_CACHED
            !infoHash.isNullOrBlank() -> StreamKind.TORRENT_P2P
            else -> StreamKind.EXTERNAL
        }

    val isPlayableInApp: Boolean
        get() = streamKind != StreamKind.EXTERNAL

    val isExternalOnly: Boolean
        get() = streamKind == StreamKind.EXTERNAL
}

enum class StreamKind(val priority: Int, val labelAr: String) {
    DIRECT_HLS(6, "بث HLS"),
    DIRECT_DASH(5, "بث DASH"),
    DIRECT_HTTP(5, "مباشر"),
    DEBRID_CACHED(4, "فوري ⚡"),
    YOUTUBE(3, "يوتيوب"),
    TORRENT_P2P(2, "تورنت"),
    EXTERNAL(0, "خارجي"),
}

sealed class TorrentResolutionResult {
    data class Ready(
        val streamUrl: String,
        val headers: Map<String, String> = emptyMap(),
        val torrServerHashToCleanup: String? = null,
        val audioUrl: String? = null,
    ) : TorrentResolutionResult()

    data class Error(val message: String) : TorrentResolutionResult()
}

data class AddonCatalogItem(
    val id: String,
    val type: String,
    val title: String,
    val posterUrl: String? = null,
    val releaseYear: String? = null,
    val rating: Double? = null,
    val addonName: String = "",
    val addonId: String = "",
)

data class AddonCatalogRow(
    val id: String,
    val title: String,
    val addonName: String,
    val type: String,
    val items: List<AddonCatalogItem>,
    val addonId: String = "",
    val catalogId: String = "",
    val genres: List<String> = emptyList(),
    val supportsSkip: Boolean = false,
)
