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

data class TorrentStreamCandidate(
    val id: String,
    val addonName: String,
    val rawTitle: String,
    val directUrl: String? = null,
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
) {
    val isDirectHttp: Boolean
        get() = !directUrl.isNullOrBlank() && directUrl.startsWith("http")
}

sealed class TorrentResolutionResult {
    data class Ready(
        val streamUrl: String,
        val headers: Map<String, String> = emptyMap(),
        val torrServerHashToCleanup: String? = null,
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
)
