package com.saydlawy.sahab.feature.instantwatch.data

import com.saydlawy.sahab.feature.instantwatch.local.InstantAddonCatalogDao
import com.saydlawy.sahab.feature.instantwatch.local.InstantAddonCatalogEntity
import com.saydlawy.sahab.feature.instantwatch.local.InstantAddonItemEntity
import com.saydlawy.sahab.feature.instantwatch.local.InstantAddonMetaCacheEntity
import com.saydlawy.sahab.feature.torrent.api.AddonMetaDetail
import com.saydlawy.sahab.feature.torrent.api.AddonMetaEpisode
import com.saydlawy.sahab.feature.torrent.api.TorrentFeatureBridge
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class CachedMetaEpisodeDto(
    val id: String,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
)

class AddonCacheRepository(
    private val dao: InstantAddonCatalogDao,
    private val torrentBridge: TorrentFeatureBridge,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val catalogTtlMs = 6L * 60L * 60L * 1000L // 6 hours
    private val metaTtlMs = 24L * 60L * 60L * 1000L   // 24 hours

    suspend fun loadCachedCatalogRows(): List<AddonCatalogRow> = withContext(Dispatchers.IO) {
        val enabledIds = torrentBridge.settings.value.addons
            .filter { it.enabled }
            .map { it.id }
            .toSet()
        if (enabledIds.isEmpty()) return@withContext emptyList()

        val catalogs = dao.getAllCatalogs().filter { it.addonId in enabledIds }
        catalogs.mapNotNull { cat ->
            val items = dao.getItems(cat.catalogKey, "default")
            if (items.isEmpty()) return@mapNotNull null
            AddonCatalogRow(
                id = cat.catalogKey,
                title = cat.catalogName,
                addonName = cat.addonName,
                type = cat.catalogType,
                items = items.map { it.toDomain() },
                addonId = cat.addonId,
                catalogId = cat.catalogId,
                supportsSkip = true,
            )
        }
    }

    suspend fun refreshCatalogRows(forceRefresh: Boolean = false): List<AddonCatalogRow> = withContext(Dispatchers.IO) {
        if (!torrentBridge.isEnabledAndReady()) return@withContext emptyList()
        if (!forceRefresh) {
            val cached = loadCachedCatalogRows()
            val allCats = dao.getAllCatalogs()
            val newest = allCats.maxOfOrNull { it.updatedAtMs } ?: 0L
            if (cached.isNotEmpty() && (System.currentTimeMillis() - newest) < catalogTtlMs) {
                return@withContext cached
            }
        }
        val rows = torrentBridge.fetchCatalogRows(forceRefresh = true)
        if (rows.isNotEmpty()) {
            persistRows(rows)
        }
        rows.ifEmpty { loadCachedCatalogRows() }
    }

    suspend fun loadDiscoverPage(
        addonId: String,
        catalogType: String,
        catalogId: String,
        genre: String? = null,
        skip: Int = 0,
        forceRefresh: Boolean = false,
    ): List<AddonCatalogItem> = withContext(Dispatchers.IO) {
        val catalogKey = "$addonId:$catalogType:$catalogId"
        val filterKey = buildString {
            append(genre?.trim().orEmpty().ifBlank { "default" })
            if (skip > 0) append(":skip=$skip")
        }
        if (!forceRefresh) {
            val cached = dao.getItems(catalogKey, filterKey)
            val freshest = cached.maxOfOrNull { it.updatedAtMs } ?: 0L
            if (cached.isNotEmpty() && (System.currentTimeMillis() - freshest) < catalogTtlMs) {
                return@withContext cached.map { it.toDomain() }
            }
        }
        val remote = torrentBridge.fetchCatalogPage(addonId, catalogType, catalogId, genre, skip)
        if (remote.isNotEmpty()) {
            val now = System.currentTimeMillis()
            dao.clearItems(catalogKey, filterKey)
            dao.upsertItems(
                remote.mapIndexed { idx, item ->
                    InstantAddonItemEntity(
                        itemKey = "$catalogKey:$filterKey:${item.id}:$idx",
                        catalogKey = catalogKey,
                        filterKey = filterKey,
                        addonId = item.addonId.ifBlank { addonId },
                        addonName = item.addonName,
                        itemId = item.id,
                        mediaType = item.type,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        releaseYear = item.releaseYear,
                        rating = item.rating,
                        sortOrder = idx,
                        updatedAtMs = now,
                    )
                },
            )
            return@withContext remote
        }
        dao.getItems(catalogKey, filterKey).map { it.toDomain() }
    }

    suspend fun searchLocalCache(query: String, limit: Int = 40): List<AddonCatalogItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        dao.searchItems(q, limit).map { it.toDomain() }.distinctBy { "${it.addonId}:${it.id}" }
    }

    suspend fun getAddonMetaCached(
        addonId: String,
        type: String,
        itemId: String,
        forceRefresh: Boolean = false,
    ): AddonMetaDetail? = withContext(Dispatchers.IO) {
        val metaKey = "$addonId:$type:$itemId"
        val cached = if (!forceRefresh) dao.getMeta(metaKey) else null
        if (cached != null && (System.currentTimeMillis() - cached.updatedAtMs) < metaTtlMs) {
            val eps = runCatching {
                json.decodeFromString<List<CachedMetaEpisodeDto>>(cached.episodesJson)
            }.getOrDefault(emptyList()).map {
                AddonMetaEpisode(id = it.id, title = it.title, season = it.season, episode = it.episode)
            }
            return@withContext AddonMetaDetail(
                id = cached.itemId,
                type = cached.mediaType,
                name = cached.name,
                imdbId = cached.imdbId,
                posterUrl = cached.posterUrl,
                description = cached.description,
                releaseYear = cached.releaseYear,
                episodes = eps,
            )
        }
        val remote = torrentBridge.fetchAddonMeta(addonId, type, itemId) ?: return@withContext null
        val epsJson = runCatching {
            json.encodeToString(
                remote.episodes.map {
                    CachedMetaEpisodeDto(id = it.id, title = it.title, season = it.season, episode = it.episode)
                },
            )
        }.getOrDefault("[]")
        dao.upsertMeta(
            InstantAddonMetaCacheEntity(
                metaKey = metaKey,
                addonId = addonId,
                itemId = remote.id,
                mediaType = remote.type,
                name = remote.name,
                imdbId = remote.imdbId,
                posterUrl = remote.posterUrl,
                description = remote.description,
                releaseYear = remote.releaseYear,
                episodesJson = epsJson,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
        remote
    }

    suspend fun getCachedItemCount(addonId: String): Int = withContext(Dispatchers.IO) {
        dao.countItemsForAddon(addonId)
    }

    suspend fun clearAddonCache(addonId: String) = withContext(Dispatchers.IO) {
        dao.deleteItemsForAddon(addonId)
        dao.deleteCatalogsForAddon(addonId)
        dao.deleteMetaForAddon(addonId)
    }

    suspend fun clearAllAddonCache() = withContext(Dispatchers.IO) {
        dao.clearAllItems()
        dao.clearCatalogs()
    }

    private suspend fun persistRows(rows: List<AddonCatalogRow>) {
        val now = System.currentTimeMillis()
        val addonsById = torrentBridge.settings.value.addons.associateBy { it.id }
        val catalogEntities = mutableListOf<InstantAddonCatalogEntity>()
        for (row in rows) {
            val addonId = row.items.firstOrNull()?.addonId.orEmpty()
            val addonCfg = addonsById[addonId]
            catalogEntities.add(
                InstantAddonCatalogEntity(
                    catalogKey = row.id,
                    addonId = addonId,
                    addonName = row.addonName,
                    addonBaseUrl = addonCfg?.baseUrl.orEmpty(),
                    addonLogoUrl = addonCfg?.logo?.takeIf { it.isNotBlank() },
                    catalogId = row.id.substringAfterLast(":"),
                    catalogType = row.type,
                    catalogName = row.title,
                    updatedAtMs = now,
                ),
            )
            dao.clearItems(row.id, "default")
            dao.upsertItems(
                row.items.mapIndexed { idx, item ->
                    InstantAddonItemEntity(
                        itemKey = "${row.id}:default:${item.id}:$idx",
                        catalogKey = row.id,
                        filterKey = "default",
                        addonId = item.addonId.ifBlank { addonId },
                        addonName = item.addonName.ifBlank { row.addonName },
                        itemId = item.id,
                        mediaType = item.type,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        releaseYear = item.releaseYear,
                        rating = item.rating,
                        sortOrder = idx,
                        updatedAtMs = now,
                    )
                },
            )
        }
        if (catalogEntities.isNotEmpty()) {
            dao.upsertCatalogs(catalogEntities)
        }
    }

    private fun InstantAddonItemEntity.toDomain() = AddonCatalogItem(
        id = itemId,
        type = mediaType,
        title = title,
        posterUrl = posterUrl,
        releaseYear = releaseYear,
        rating = rating,
        addonName = addonName,
        addonId = addonId,
    )
}
