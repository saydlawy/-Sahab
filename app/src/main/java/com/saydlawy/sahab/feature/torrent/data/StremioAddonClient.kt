package com.saydlawy.sahab.feature.torrent.data

import com.saydlawy.sahab.feature.torrent.api.AddonMetaDetail
import com.saydlawy.sahab.feature.torrent.api.AddonMetaEpisode
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogConfig
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.feature.torrent.domain.AddonDirectoryEntry
import com.saydlawy.sahab.feature.torrent.domain.AddonSubtitleCandidate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import com.saydlawy.sahab.feature.torrent.domain.StreamMetadataParser
import com.saydlawy.sahab.feature.torrent.domain.TorrentAddonConfig
import com.saydlawy.sahab.feature.torrent.domain.TorrentStreamCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
private data class StremioStreamResponse(
    val streams: List<StremioStreamDto> = emptyList(),
)

@Serializable
private data class StremioProxyHeadersDto(
    val request: Map<String, String> = emptyMap(),
)

@Serializable
private data class StremioStreamSubtitleDto(
    val id: String? = null,
    val url: String? = null,
    val lang: String? = null,
)

@Serializable
private data class StremioSubtitleResponse(
    val subtitles: List<StremioStreamSubtitleDto> = emptyList(),
)

@Serializable
private data class StremioStreamBehaviorHintsDto(
    val proxyHeaders: StremioProxyHeadersDto? = null,
    val bingeGroup: String? = null,
    val filename: String? = null,
    val videoSize: Long? = null,
)

@Serializable
private data class StremioStreamDto(
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val externalUrl: String? = null,
    val ytId: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val sources: List<String> = emptyList(),
    val subtitles: List<StremioStreamSubtitleDto> = emptyList(),
    val behaviorHints: StremioStreamBehaviorHintsDto? = null,
)

@Serializable
private data class StremioCatalogDefDto(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val extra: List<StremioCatalogExtraDto> = emptyList(),
)

@Serializable
private data class StremioCatalogExtraDto(
    val name: String? = null,
    val isRequired: Boolean = false,
    val options: List<String> = emptyList(),
)

@Serializable
private data class StremioCatalogResponse(
    val metas: List<StremioMetaDto> = emptyList(),
)

@Serializable
private data class StremioMetaDto(
    val id: String? = null,
    val type: String? = null,
    val name: String? = null,
    val poster: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
)

@Serializable
private data class StremioVideoDto(
    val id: String? = null,
    val title: String? = null,
    val name: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
)

@Serializable
private data class StremioMetaDetailDto(
    val id: String? = null,
    val imdb_id: String? = null,
    val type: String? = null,
    val name: String? = null,
    val poster: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val videos: List<StremioVideoDto> = emptyList(),
)

@Serializable
private data class StremioMetaDetailResponse(
    val meta: StremioMetaDetailDto? = null,
)

@Serializable
private data class StremioManifestBehaviorHintsDto(
    val configurable: Boolean = false,
    val configurationRequired: Boolean = false,
)

@Serializable
private data class StremioManifestDto(
    val id: String? = null,
    val name: String? = null,
    val version: String? = null,
    val description: String? = null,
    val logo: String? = null,
    val resources: List<JsonElement> = emptyList(),
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val catalogs: List<StremioCatalogDefDto> = emptyList(),
    val behaviorHints: StremioManifestBehaviorHintsDto? = null,
)

@Serializable
private data class StremioAddonCatalogEntryDto(
    val transportUrl: String? = null,
    val manifest: StremioManifestDto? = null,
)

@Serializable
private data class StremioAddonCatalogResponse(
    val addons: List<StremioAddonCatalogEntryDto> = emptyList(),
)

class StremioAddonClient(
    @Suppress("UNUSED_PARAMETER")
    private val client: OkHttpClient,
) {
    private val addonHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(4500, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val manifestCache = ConcurrentHashMap<String, StremioManifestDto>()

    suspend fun fetchAllStreams(
        addons: List<TorrentAddonConfig>,
        imdbId: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        tmdbId: Int? = null,
        searchTitle: String? = null,
    ): List<TorrentStreamCandidate> = coroutineScope {
        val cleanImdb = imdbId.trim()
        val cleanTitle = searchTitle?.trim().orEmpty()
        if (cleanImdb.isBlank() && tmdbId == null && cleanTitle.isBlank()) {
            return@coroutineScope emptyList()
        }

        val activeAddons = addons.filter { it.enabled && it.hasStreams && it.baseUrl.startsWith("http") }
        if (activeAddons.isEmpty()) return@coroutineScope emptyList()

        val typeStr = if (isSeries) "series" else "movie"
        val epSuffix = if (isSeries && season != null && episode != null) ":$season:$episode" else ""

        val eligibleAddons = activeAddons.filter { addon ->
            val types = addon.types.ifEmpty { manifestCache[addon.baseUrl]?.types.orEmpty() }
            if (types.isEmpty()) true
            else types.any { it.equals(typeStr, ignoreCase = true) || it.equals("anime", ignoreCase = true) }
        }

        val all = eligibleAddons.map { addon ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(5_500L) {
                    val results = mutableListOf<TorrentStreamCandidate>()
                    if (cleanImdb.isNotBlank() && addon.supportsId(cleanImdb)) {
                        results.addAll(fetchFromAddon(addon, "${addon.baseUrl}/stream/$typeStr/$cleanImdb$epSuffix.json"))
                    }
                    if (results.isEmpty() && tmdbId != null && tmdbId > 0 && addon.supportsId("tmdb:$tmdbId")) {
                        results.addAll(fetchFromAddon(addon, "${addon.baseUrl}/stream/$typeStr/tmdb:$tmdbId$epSuffix.json"))
                    }
                    if (results.isEmpty() && cleanTitle.isNotBlank() && addon.hasCatalogs) {
                        results.addAll(fetchViaCatalogSearch(addon, cleanTitle, typeStr, epSuffix))
                    }
                    results
                }.orEmpty()
            }
        }.awaitAll().flatten()

        val deduped = linkedMapOf<String, TorrentStreamCandidate>()
        for (item in all) {
            val key = item.directUrl?.lowercase()
                ?: item.infoHash?.let { "$it:${item.fileIdx ?: -1}" }
                ?: item.externalUrl?.lowercase()
                ?: item.id
            val existing = deduped[key]
            if (existing == null || (!existing.isInstantCached && item.isInstantCached)) {
                deduped[key] = item
            }
        }
        StreamMetadataParser.sortCandidates(deduped.values.toList())
    }

    private fun fetchFromAddon(addon: TorrentAddonConfig, url: String): List<TorrentStreamCandidate> {
        val body = executeGet(url) ?: return emptyList()
        val parsed = runCatching { json.decodeFromString<StremioStreamResponse>(body) }.getOrNull()
            ?: return emptyList()

        return parsed.streams.mapIndexedNotNull { idx, dto ->
            val rawUrl = dto.url?.trim().orEmpty().let { u ->
                if (u.startsWith("//")) "https:$u" else u
            }
            val isMagnetUrl = rawUrl.startsWith("magnet:", ignoreCase = true)
            val magnetHash = if (isMagnetUrl) {
                Regex("(?i)xt=urn:btih:([a-zA-Z0-9]{32,40})").find(rawUrl)?.groupValues?.getOrNull(1)
            } else null
            val magnetTrackers = if (isMagnetUrl) {
                Regex("""(?i)(?:\?|&)tr=([^&]+)""").findAll(rawUrl)
                    .mapNotNull { m -> runCatching { java.net.URLDecoder.decode(m.groupValues[1], "UTF-8") }.getOrNull() }
                    .filter { it.isNotBlank() }
                    .toList()
            } else emptyList()

            val effectiveDirectUrl = rawUrl.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }
            val effectiveInfoHash = dto.infoHash?.trim()?.takeIf { it.isNotBlank() } ?: magnetHash
            val effectiveExternalUrl = dto.externalUrl?.trim()
                ?.let { u -> if (u.startsWith("//")) "https:$u" else u }
                ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                ?: dto.ytId?.trim()?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }

            val hasSource = effectiveDirectUrl != null || !effectiveInfoHash.isNullOrBlank() || effectiveExternalUrl != null
            if (!hasSource) return@mapIndexedNotNull null

            val trackers = (dto.sources
                .filter { it.startsWith("tracker:", ignoreCase = true) }
                .map { it.substringAfter(":").trim() }
                .filter { it.isNotBlank() } + magnetTrackers).distinct()

            val hints = dto.behaviorHints
            val proxyHeaders = hints?.proxyHeaders?.request.orEmpty()
            val embeddedSubs = dto.subtitles.mapIndexedNotNull { sIdx, sub ->
                val subUrl = sub.url?.trim().orEmpty().let { u -> if (u.startsWith("//")) "https:$u" else u }
                if (!subUrl.startsWith("http://", ignoreCase = true) && !subUrl.startsWith("https://", ignoreCase = true)) {
                    return@mapIndexedNotNull null
                }
                AddonSubtitleCandidate(
                    id = sub.id?.takeIf { it.isNotBlank() } ?: "${addon.id}:sub:$idx:$sIdx",
                    url = subUrl,
                    lang = sub.lang?.trim().orEmpty().ifBlank { "und" },
                    addonName = addon.name,
                )
            }
            val candidate = StreamMetadataParser.parse(
                id = "${addon.id}:$idx",
                addonName = addon.name,
                nameField = dto.name,
                titleField = dto.title ?: dto.description,
                directUrl = effectiveDirectUrl,
                infoHash = effectiveInfoHash,
                fileIdx = dto.fileIdx,
                trackers = trackers,
            ).copy(
                addonId = addon.id,
                externalUrl = effectiveExternalUrl,
                headers = proxyHeaders,
                bingeGroup = hints?.bingeGroup?.trim()?.takeIf { it.isNotBlank() },
                filename = hints?.filename?.trim()?.takeIf { it.isNotBlank() },
                videoSize = hints?.videoSize,
                embeddedSubtitles = embeddedSubs,
            )
            if (!candidate.isPlayableInApp) return@mapIndexedNotNull null
            candidate
        }
    }

    private fun fetchViaCatalogSearch(
        addon: TorrentAddonConfig,
        query: String,
        typeStr: String,
        epSuffix: String,
    ): List<TorrentStreamCandidate> {
        val manifest = manifestCache[addon.baseUrl] ?: run {
            val body = executeGet("${addon.baseUrl}/manifest.json") ?: return emptyList()
            runCatching { json.decodeFromString<StremioManifestDto>(body) }.getOrNull()?.also {
                manifestCache[addon.baseUrl] = it
            } ?: return emptyList()
        }

        val searchableCatalogs = manifest.catalogs.filter { cat ->
            val catId = cat.id.orEmpty()
            val catType = cat.type.orEmpty()
            val supportsSearch = cat.extra.any { it.name.equals("search", ignoreCase = true) }
            val typeMatches = catType.equals(typeStr, ignoreCase = true) || catType.equals("other", ignoreCase = true)
            catId.isNotBlank() && supportsSearch && typeMatches
        }.take(2)

        if (searchableCatalogs.isEmpty()) return emptyList()
        val encodedQuery = runCatching { URLEncoder.encode(query, "UTF-8").replace("+", "%20") }
            .getOrDefault(query)

        val out = mutableListOf<TorrentStreamCandidate>()
        for (cat in searchableCatalogs) {
            val catType = cat.type.orEmpty().ifBlank { typeStr }
            val catId = cat.id.orEmpty()
            val catUrl = "${addon.baseUrl}/catalog/$catType/$catId/search=$encodedQuery.json"
            val body = executeGet(catUrl) ?: continue
            val catalogResp = runCatching { json.decodeFromString<StremioCatalogResponse>(body) }.getOrNull()
                ?: continue
            for (meta in catalogResp.metas.take(3)) {
                val metaId = meta.id?.trim().orEmpty()
                if (metaId.isBlank()) continue
                val metaType = meta.type?.trim().orEmpty().ifBlank { catType }
                val encodedId = runCatching { URLEncoder.encode(metaId, "UTF-8").replace("+", "%20") }
                    .getOrDefault(metaId)
                val suffix = if (metaType.equals("series", ignoreCase = true)) epSuffix else ""
                out.addAll(fetchFromAddon(addon, "${addon.baseUrl}/stream/$metaType/$encodedId$suffix.json"))
            }
        }
        return out
    }

    suspend fun fetchDirectAddonStreams(
        addons: List<TorrentAddonConfig>,
        addonId: String,
        type: String,
        itemId: String,
    ): List<TorrentStreamCandidate> = withContext(Dispatchers.IO) {
        val target = addons.firstOrNull { it.enabled && it.id == addonId && it.baseUrl.startsWith("http") }
            ?: return@withContext emptyList()
        val encodedId = runCatching { URLEncoder.encode(itemId, "UTF-8").replace("+", "%20") }.getOrDefault(itemId)
        val url = "${target.baseUrl}/stream/${type.lowercase()}/$encodedId.json"
        val raw = withTimeoutOrNull(5_500L) { fetchFromAddon(target, url) }.orEmpty()
        StreamMetadataParser.sortCandidates(raw)
    }

    suspend fun fetchAddonMeta(
        addons: List<TorrentAddonConfig>,
        addonId: String,
        type: String,
        itemId: String,
    ): AddonMetaDetail? = withContext(Dispatchers.IO) {
        val target = addons.firstOrNull { it.enabled && it.id == addonId && it.baseUrl.startsWith("http") }
            ?: return@withContext null
        val encodedId = runCatching { URLEncoder.encode(itemId, "UTF-8").replace("+", "%20") }.getOrDefault(itemId)
        val url = "${target.baseUrl}/meta/${type.lowercase()}/$encodedId.json"
        withTimeoutOrNull(5_500L) {
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) Sahab/1.0")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                addonHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    val meta = json.decodeFromString<StremioMetaDetailResponse>(body).meta ?: return@use null
                    val resolvedId = meta.id?.trim().orEmpty().ifBlank { itemId }
                    val imdb = meta.imdb_id?.trim()?.takeIf { it.startsWith("tt") }
                        ?: resolvedId.takeIf { it.startsWith("tt") }
                    val episodes = meta.videos.mapNotNull { v ->
                        val vid = v.id?.trim().orEmpty()
                        if (vid.isBlank()) return@mapNotNull null
                        AddonMetaEpisode(
                            id = vid,
                            title = v.title?.trim().orEmpty().ifBlank { v.name?.trim().orEmpty().ifBlank { "حلقة ${v.episode ?: 1}" } },
                            season = v.season ?: 1,
                            episode = v.episode ?: 1,
                        )
                    }
                    AddonMetaDetail(
                        id = resolvedId,
                        type = meta.type?.trim().orEmpty().ifBlank { type },
                        name = meta.name?.trim().orEmpty(),
                        imdbId = imdb,
                        posterUrl = meta.poster?.trim()?.takeIf { it.startsWith("http") },
                        description = meta.description?.trim()?.takeIf { it.isNotBlank() },
                        releaseYear = meta.releaseInfo?.trim()?.take(4),
                        episodes = episodes,
                    )
                }
            }.getOrNull()
        }
    }

    suspend fun searchCatalogItems(
        addons: List<TorrentAddonConfig>,
        query: String,
    ): List<AddonCatalogItem> = coroutineScope {
        val cleanQuery = query.trim()
        val enabled = addons.filter { it.enabled && it.baseUrl.isNotBlank() }
        if (cleanQuery.isBlank() || enabled.isEmpty()) return@coroutineScope emptyList()
        val encodedQuery = runCatching { URLEncoder.encode(cleanQuery, "UTF-8").replace("+", "%20") }
            .getOrDefault(cleanQuery)

        enabled.map { addon ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(6_000L) {
                    val manifest = manifestCache[addon.baseUrl] ?: run {
                        val body = executeGet("${addon.baseUrl}/manifest.json") ?: return@withTimeoutOrNull emptyList()
                        runCatching { json.decodeFromString<StremioManifestDto>(body) }.getOrNull()?.also {
                            manifestCache[addon.baseUrl] = it
                        } ?: return@withTimeoutOrNull emptyList()
                    }
                    val addonLabel = addon.name.ifBlank { manifest.name.orEmpty().ifBlank { "إضافة" } }
                    val searchable = manifest.catalogs.filter { cat ->
                        !cat.id.isNullOrBlank() && cat.extra.any { it.name.equals("search", ignoreCase = true) }
                    }.take(3)

                    val found = mutableListOf<AddonCatalogItem>()
                    for (cat in searchable) {
                        val catType = cat.type?.trim()?.lowercase().orEmpty().ifBlank { "movie" }
                        val catId = cat.id.orEmpty().trim()
                        val encId = runCatching { URLEncoder.encode(catId, "UTF-8").replace("+", "%20") }.getOrDefault(catId)
                        val body = executeGet("${addon.baseUrl}/catalog/$catType/$encId/search=$encodedQuery.json") ?: continue
                        val resp = runCatching { json.decodeFromString<StremioCatalogResponse>(body) }.getOrNull() ?: continue
                        resp.metas.take(15).forEach { meta ->
                            val metaId = meta.id?.trim().orEmpty()
                            val title = meta.name?.trim().orEmpty()
                            val poster = meta.poster?.trim()?.takeIf { it.startsWith("http") } ?: return@forEach
                            if (metaId.isBlank() || title.isBlank()) return@forEach
                            val year = meta.releaseInfo?.trim()?.take(4)?.takeIf { it.all(Char::isDigit) }
                            found.add(
                                AddonCatalogItem(
                                    id = metaId,
                                    type = meta.type?.trim()?.lowercase().orEmpty().ifBlank { catType },
                                    title = title,
                                    posterUrl = poster,
                                    releaseYear = year,
                                    rating = meta.imdbRating?.toDoubleOrNull(),
                                    addonName = addonLabel,
                                    addonId = addon.id,
                                ),
                            )
                        }
                    }
                    found
                }.orEmpty()
            }
        }.awaitAll().flatten().distinctBy { "${it.addonId}:${it.type}:${it.id}" }
    }

    suspend fun fetchCatalogRows(
        addons: List<TorrentAddonConfig>,
        maxRowsPerAddon: Int = 80,
        maxItemsPerRow: Int = 40,
    ): List<AddonCatalogRow> = withContext(Dispatchers.IO) {
        val enabled = addons.filter { it.enabled && it.baseUrl.startsWith("http") }
        if (enabled.isEmpty()) return@withContext emptyList()

        coroutineScope {
            enabled.map { addon ->
                async {
                    runCatching {
                        fetchAddonCatalogRows(addon, maxRowsPerAddon, maxItemsPerRow)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
    }

    private suspend fun fetchAddonCatalogRows(
        addon: TorrentAddonConfig,
        maxRowsPerAddon: Int,
        maxItemsPerRow: Int,
    ): List<AddonCatalogRow> = coroutineScope {
        val manifest = manifestCache[addon.baseUrl] ?: run {
            val body = executeGet("${addon.baseUrl}/manifest.json") ?: return@coroutineScope emptyList()
            runCatching { json.decodeFromString<StremioManifestDto>(body) }.getOrNull()?.also {
                manifestCache[addon.baseUrl] = it
            } ?: return@coroutineScope emptyList()
        }

        val candidates = manifest.catalogs.filter { cat ->
            val catId = cat.id.orEmpty()
            val catType = cat.type.orEmpty().lowercase()
            if (catId.isBlank() || catType.isBlank()) return@filter false
            if (!addon.isCatalogEnabled(catType, catId)) return@filter false
            val requiredExtras = cat.extra.filter { it.isRequired }
            if (requiredExtras.isEmpty()) true
            else requiredExtras.size == 1 &&
                !requiredExtras[0].name.equals("search", ignoreCase = true) &&
                requiredExtras[0].options.isNotEmpty()
        }

        if (candidates.isEmpty()) return@coroutineScope emptyList()

        val addonLabel = addon.name.ifBlank { manifest.name.orEmpty().ifBlank { "إضافة" } }

        data class CatalogReq(
            val reqUrl: String,
            val rowId: String,
            val catType: String,
            val catTitle: String,
            val catalogId: String,
            val genres: List<String>,
            val supportsSkip: Boolean,
        )

        val allRequests = mutableListOf<CatalogReq>()
        for (cat in candidates) {
            if (allRequests.size >= maxRowsPerAddon) break
            val catType = cat.type.orEmpty().lowercase()
            val catId = cat.id.orEmpty()
            val encodedId = runCatching { URLEncoder.encode(catId, "UTF-8").replace("+", "%20") }
                .getOrDefault(catId)
            val baseCatTitle = cat.name?.trim().orEmpty().ifBlank {
                when (catType) {
                    "series" -> "مسلسلات"
                    "movie" -> "أفلام"
                    "anime" -> "أنمي"
                    else -> catId
                }
            }
            val reqExtra = cat.extra.firstOrNull { it.isRequired }
            if (reqExtra != null && !reqExtra.name.isNullOrBlank()) {
                val extraName = reqExtra.name.trim()
                for (opt in reqExtra.options.take(6)) {
                    if (allRequests.size >= maxRowsPerAddon) break
                    val encOpt = runCatching { URLEncoder.encode(opt, "UTF-8").replace("+", "%20") }.getOrDefault(opt)
                    allRequests.add(
                        CatalogReq(
                            reqUrl = "${addon.baseUrl}/catalog/$catType/$encodedId/$extraName=$encOpt.json",
                            rowId = "${addon.id}_${catType}_${catId}_$opt",
                            catType = catType,
                            catTitle = "$baseCatTitle • $opt",
                            catalogId = catId,
                            genres = cat.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }?.options.orEmpty(),
                            supportsSkip = cat.extra.any { it.name.equals("skip", ignoreCase = true) },
                        )
                    )
                }
            } else {
                allRequests.add(
                    CatalogReq(
                        reqUrl = "${addon.baseUrl}/catalog/$catType/$encodedId.json",
                        rowId = "${addon.id}_${catType}_$catId",
                        catType = catType,
                        catTitle = baseCatTitle,
                        catalogId = catId,
                        genres = cat.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }?.options.orEmpty(),
                        supportsSkip = cat.extra.any { it.name.equals("skip", ignoreCase = true) },
                    )
                )
            }
        }

        val rows = mutableListOf<AddonCatalogRow>()
        for (batch in allRequests.chunked(8)) {
            val batchRows = batch.map { req ->
                async(Dispatchers.IO) {
                    withTimeoutOrNull(5_000L) {
                        val body = executeGet(req.reqUrl) ?: return@withTimeoutOrNull null
                        val resp = runCatching { json.decodeFromString<StremioCatalogResponse>(body) }.getOrNull()
                            ?: return@withTimeoutOrNull null
                        val items = resp.metas.mapNotNull { meta ->
                            val metaId = meta.id?.trim().orEmpty()
                            val title = meta.name?.trim().orEmpty()
                            val poster = meta.poster?.trim()?.takeIf { it.startsWith("http") }
                            if (metaId.isBlank() || title.isBlank() || poster == null) return@mapNotNull null
                            val year = meta.releaseInfo?.trim()?.take(4)?.takeIf { it.all(Char::isDigit) }
                            AddonCatalogItem(
                                id = metaId,
                                type = meta.type?.trim()?.lowercase().orEmpty().ifBlank { req.catType },
                                title = title,
                                posterUrl = poster,
                                releaseYear = year,
                                rating = meta.imdbRating?.toDoubleOrNull(),
                                addonName = addonLabel,
                                addonId = addon.id,
                            )
                        }.take(maxItemsPerRow)
                        if (items.isEmpty()) null
                        else AddonCatalogRow(
                            id = req.rowId,
                            title = req.catTitle,
                            addonName = addonLabel,
                            type = req.catType,
                            items = items,
                            addonId = addon.id,
                            catalogId = req.catalogId,
                            genres = req.genres,
                            supportsSkip = req.supportsSkip,
                        )
                    }
                }
            }.awaitAll().filterNotNull()
            rows.addAll(batchRows)
        }
        rows
    }

    suspend fun fetchSubtitles(
        addons: List<TorrentAddonConfig>,
        imdbId: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        videoSize: Long? = null,
        filename: String? = null,
    ): List<AddonSubtitleCandidate> = coroutineScope {
        val cleanImdb = imdbId.trim()
        if (cleanImdb.isBlank()) return@coroutineScope emptyList()
        val activeSubAddons = addons.filter { it.enabled && it.hasSubtitles && it.baseUrl.startsWith("http") }
        if (activeSubAddons.isEmpty()) return@coroutineScope emptyList()

        val typeStr = if (isSeries) "series" else "movie"
        val epSuffix = if (isSeries && season != null && episode != null) ":$season:$episode" else ""
        val extraParts = buildList {
            if (videoSize != null && videoSize > 0L) add("videoSize=$videoSize")
            if (!filename.isNullOrBlank()) {
                val enc = runCatching { URLEncoder.encode(filename, "UTF-8").replace("+", "%20") }.getOrDefault(filename)
                add("filename=$enc")
            }
        }
        val extraSegment = if (extraParts.isNotEmpty()) "/${extraParts.joinToString("&")}" else ""

        activeSubAddons.map { addon ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(4_500L) {
                    val url = "${addon.baseUrl}/subtitles/$typeStr/$cleanImdb$epSuffix$extraSegment.json"
                    val body = executeGet(url) ?: return@withTimeoutOrNull emptyList()
                    val parsed = runCatching { json.decodeFromString<StremioSubtitleResponse>(body) }.getOrNull()
                        ?: return@withTimeoutOrNull emptyList()
                    parsed.subtitles.mapIndexedNotNull { idx, sub ->
                        val subUrl = sub.url?.trim().orEmpty()
                        if (!subUrl.startsWith("http")) return@mapIndexedNotNull null
                        AddonSubtitleCandidate(
                            id = sub.id?.takeIf { it.isNotBlank() } ?: "${addon.id}:sub:$idx",
                            url = subUrl,
                            lang = sub.lang?.trim().orEmpty().ifBlank { "und" },
                            addonName = addon.name,
                        )
                    }
                }.orEmpty()
            }
        }.awaitAll().flatten().distinctBy { it.url }
    }

    suspend fun fetchCatalogPage(
        addon: TorrentAddonConfig,
        catalogType: String,
        catalogId: String,
        genre: String? = null,
        skip: Int = 0,
    ): List<AddonCatalogItem> = withContext(Dispatchers.IO) {
        val extras = buildList {
            if (!genre.isNullOrBlank()) {
                val enc = runCatching { URLEncoder.encode(genre, "UTF-8").replace("+", "%20") }.getOrDefault(genre)
                add("genre=$enc")
            }
            if (skip > 0) add("skip=$skip")
        }
        val extraPath = if (extras.isNotEmpty()) "/${extras.joinToString("&")}" else ""
        val url = "${addon.baseUrl}/catalog/$catalogType/$catalogId$extraPath.json"
        val body = executeGet(url) ?: return@withContext emptyList()
        val parsed = runCatching { json.decodeFromString<StremioCatalogResponse>(body) }.getOrNull()
            ?: return@withContext emptyList()
        parsed.metas.mapNotNull { m ->
            val mid = m.id?.trim().orEmpty()
            val mname = m.name?.trim().orEmpty()
            if (mid.isBlank() || mname.isBlank()) return@mapNotNull null
            AddonCatalogItem(
                id = mid,
                type = m.type?.trim()?.lowercase().orEmpty().ifBlank { catalogType },
                title = mname,
                posterUrl = m.poster?.trim()?.takeIf { it.startsWith("http") },
                releaseYear = m.releaseInfo?.trim()?.take(4)?.takeIf { it.all(Char::isDigit) },
                rating = m.imdbRating?.toDoubleOrNull(),
                addonName = addon.name,
                addonId = addon.id,
            )
        }
    }

    suspend fun fetchAddonCatalog(
        addon: TorrentAddonConfig,
        catalogType: String = "all",
        catalogId: String = "community",
    ): List<AddonDirectoryEntry> = withContext(Dispatchers.IO) {
        val url = "${addon.baseUrl}/addon_catalog/$catalogType/$catalogId.json"
        val body = executeGet(url) ?: return@withContext emptyList()
        val parsed = runCatching { json.decodeFromString<StremioAddonCatalogResponse>(body) }.getOrNull()
            ?: return@withContext emptyList()
        parsed.addons.mapNotNull { entry ->
            val transport = entry.transportUrl?.trim().orEmpty()
            val m = entry.manifest ?: return@mapNotNull null
            if (!transport.startsWith("http")) return@mapNotNull null
            val res = m.resources.mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.trim()
                    is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    else -> null
                }
            }.filter { it.isNotBlank() }.distinct()
            AddonDirectoryEntry(
                manifestUrl = TorrentAddonConfig.normalizeManifestUrl(transport),
                name = m.name?.trim().orEmpty().ifBlank { transport },
                description = m.description?.trim().orEmpty(),
                logo = m.logo?.trim().orEmpty(),
                version = m.version?.trim().orEmpty(),
                resources = res,
                types = m.types.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct(),
            )
        }
    }

    suspend fun pingAddon(manifestUrl: String): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = TorrentAddonConfig.normalizeManifestUrl(manifestUrl)
            require(normalizedUrl.startsWith("http")) { "رابط غير صالح" }
            val start = System.currentTimeMillis()
            val body = executeGet(normalizedUrl) ?: error("لا يوجد استجابة")
            json.decodeFromString<StremioManifestDto>(body)
            System.currentTimeMillis() - start
        }
    }

    suspend fun fetchManifestConfig(
        manifestUrl: String,
        existingId: String = "",
    ): Result<TorrentAddonConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = TorrentAddonConfig.normalizeManifestUrl(manifestUrl)
            require(normalizedUrl.startsWith("http")) { "رابط الإضافة غير صالح" }
            val body = executeGet(normalizedUrl)
                ?: error("تعذّر الاتصال برابط الإضافة")
            val manifest = json.decodeFromString<StremioManifestDto>(body)
            val baseUrl = normalizedUrl.removeSuffix("/manifest.json").trimEnd('/')
            manifestCache[baseUrl] = manifest

            val resourcePrefixes = mutableListOf<String>()
            val parsedResources = manifest.resources.mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.trim()
                    is JsonObject -> {
                        (el["idPrefixes"] as? JsonArray)?.forEach { pEl ->
                            pEl.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let(resourcePrefixes::add)
                        }
                        el["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    }
                    else -> null
                }
            }.filter { it.isNotBlank() }.distinct()

            val allPrefixes = (manifest.idPrefixes + resourcePrefixes)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            val parsedCatalogs = manifest.catalogs.mapNotNull { cat ->
                val cid = cat.id?.trim().orEmpty()
                val ctype = cat.type?.trim()?.lowercase().orEmpty()
                if (cid.isBlank() || ctype.isBlank()) return@mapNotNull null
                val requiredExtras = cat.extra.filter { it.isRequired }
                val searchOnly = requiredExtras.isNotEmpty() &&
                    requiredExtras.all { it.name.equals("search", ignoreCase = true) }
                if (searchOnly) return@mapNotNull null
                val genreExtra = cat.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }
                val supportsSkip = cat.extra.any { it.name.equals("skip", ignoreCase = true) }
                val supportsSearch = cat.extra.any { it.name.equals("search", ignoreCase = true) }
                AddonCatalogConfig(
                    id = cid,
                    type = ctype,
                    name = cat.name?.trim().orEmpty().ifBlank { cid },
                    enabled = true,
                    showOnHome = true,
                    genres = genreExtra?.options?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty(),
                    supportsSkip = supportsSkip,
                    supportsSearch = supportsSearch,
                )
            }

            val displayName = manifest.name?.trim().orEmpty().ifBlank {
                baseUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            }

            TorrentAddonConfig(
                id = existingId,
                name = displayName,
                manifestUrl = normalizedUrl,
                enabled = true,
                manifestId = manifest.id?.trim().orEmpty(),
                version = manifest.version?.trim().orEmpty(),
                description = manifest.description?.trim().orEmpty(),
                logo = manifest.logo?.trim().orEmpty(),
                configurable = manifest.behaviorHints?.configurable == true ||
                    manifest.behaviorHints?.configurationRequired == true,
                resources = parsedResources,
                types = manifest.types.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct(),
                idPrefixes = allPrefixes,
                catalogs = parsedCatalogs,
            )
        }
    }

    suspend fun fetchManifestName(manifestUrl: String): Result<String> =
        fetchManifestConfig(manifestUrl).map { it.name }

    private fun executeGet(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "SahabPlayer/1.0")
            .build()
        addonHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}
