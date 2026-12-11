package com.saydlawy.sahab.feature.instantwatch.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import com.saydlawy.sahab.feature.instantwatch.local.InstantTmdbDao
import com.saydlawy.sahab.feature.instantwatch.local.InstantTmdbItemEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class InstantMediaType(val apiValue: String) {
    MOVIE("movie"),
    TV("tv"),
}

data class InstantMediaItem(
    val tmdbId: Int,
    val mediaType: InstantMediaType,
    val title: String,
    val originalTitle: String,
    val releaseYear: Int?,
    val posterUrl: String?,
    val overview: String = "",
    val imdbId: String? = null,
    val seasons: List<InstantSeasonSummary> = emptyList(),
    val rating: Double? = null,
    val genreIds: List<Int> = emptyList(),
    val backdropUrl: String? = null,
    val addonId: String? = null,
    val addonType: String? = null,
    val addonItemId: String? = null,
    val addonEpisodes: List<com.saydlawy.sahab.feature.torrent.api.AddonMetaEpisode> = emptyList(),
    val episodeSeason: Int? = null,
    val episodeNumber: Int? = null,
) {
    val isEpisodeView: Boolean get() = episodeSeason != null && episodeNumber != null
    val contentKey: String get() = if (isEpisodeView) {
        "${mediaType.apiValue}:$tmdbId:s${episodeSeason}e${episodeNumber}"
    } else {
        "${mediaType.apiValue}:$tmdbId"
    }
}

data class InstantSeasonSummary(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
)

data class InstantDiscoverFeed(
    val latestMovies: List<InstantMediaItem> = emptyList(),
    val latestTv: List<InstantMediaItem> = emptyList(),
    val trendingAll: List<InstantMediaItem> = emptyList(),
    val trendingToday: List<InstantMediaItem> = emptyList(),
    val topRatedMovies: List<InstantMediaItem> = emptyList(),
    val topRatedTv: List<InstantMediaItem> = emptyList(),
    val popularAnime: List<InstantMediaItem> = emptyList(),
    val arabicContent: List<InstantMediaItem> = emptyList(),
)

class TmdbRepository(
    private val client: OkHttpClient,
    internal val apiKey: String,
    private val tmdbDao: InstantTmdbDao? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private data class CacheEntry(
        val items: List<InstantMediaItem>,
        val savedAtMs: Long,
    )

    private val listCache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun loadDiscoverFeed(forceRefresh: Boolean = false): InstantDiscoverFeed = coroutineScope {
        if (apiKey.isBlank()) return@coroutineScope InstantDiscoverFeed()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val latestMoviesDef = async {
            fetchListCached(
                sectionKey = "latest_movies",
                endpoint = "discover/movie",
                fixedType = InstantMediaType.MOVIE,
                forceRefresh = forceRefresh,
                extraParams = mapOf(
                    "sort_by" to "primary_release_date.desc",
                    "primary_release_date.lte" to today,
                    "vote_count.gte" to "25",
                ),
            )
        }
        val latestTvDef = async {
            fetchListCached(
                sectionKey = "latest_tv",
                endpoint = "discover/tv",
                fixedType = InstantMediaType.TV,
                forceRefresh = forceRefresh,
                extraParams = mapOf(
                    "sort_by" to "first_air_date.desc",
                    "first_air_date.lte" to today,
                    "vote_count.gte" to "15",
                ),
            )
        }
        val trendingWeekDef = async {
            fetchListCached("trending_week", "trending/all/week", null, forceRefresh)
        }
        val trendingDayDef = async {
            fetchListCached("trending_day", "trending/all/day", null, forceRefresh)
        }
        val topRatedMoviesDef = async {
            fetchListCached("top_rated_movies", "movie/top_rated", InstantMediaType.MOVIE, forceRefresh)
        }
        val topRatedTvDef = async {
            fetchListCached("top_rated_tv", "tv/top_rated", InstantMediaType.TV, forceRefresh)
        }
        val animeDef = async {
            fetchListCached(
                sectionKey = "popular_anime",
                endpoint = "discover/tv",
                fixedType = InstantMediaType.TV,
                forceRefresh = forceRefresh,
                extraParams = mapOf(
                    "with_genres" to "16",
                    "with_original_language" to "ja",
                    "sort_by" to "popularity.desc",
                ),
            )
        }
        val arabicDef = async {
            fetchListCached(
                sectionKey = "arabic_movies",
                endpoint = "discover/movie",
                fixedType = InstantMediaType.MOVIE,
                forceRefresh = forceRefresh,
                extraParams = mapOf(
                    "with_original_language" to "ar",
                    "sort_by" to "primary_release_date.desc",
                    "primary_release_date.lte" to today,
                ),
            )
        }
        InstantDiscoverFeed(
            latestMovies = latestMoviesDef.await(),
            latestTv = latestTvDef.await(),
            trendingAll = trendingWeekDef.await(),
            trendingToday = trendingDayDef.await(),
            topRatedMovies = topRatedMoviesDef.await(),
            topRatedTv = topRatedTvDef.await(),
            popularAnime = animeDef.await(),
            arabicContent = arabicDef.await(),
        )
    }

    suspend fun discoverByGenre(
        genreId: Int,
        type: InstantMediaType,
        forceRefresh: Boolean = false,
    ): List<InstantMediaItem> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext emptyList()
        val cacheKey = "discover:${type.apiValue}:$genreId"
        if (!forceRefresh) {
            listCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.savedAtMs < CACHE_TTL_MS }
                ?.let { return@withContext it.items }
        }
        val items = fetchMultiplePages(
            path = "discover/${type.apiValue}",
            fixedType = type,
            maxPages = 3,
            extraParams = mapOf(
                "sort_by" to "popularity.desc",
                "with_genres" to genreId.toString(),
            ),
        )
        if (items.isNotEmpty()) {
            listCache[cacheKey] = CacheEntry(items, System.currentTimeMillis())
        }
        items
    }

    private suspend fun fetchListCached(
        sectionKey: String,
        endpoint: String,
        fixedType: InstantMediaType?,
        forceRefresh: Boolean,
        extraParams: Map<String, String> = emptyMap(),
    ): List<InstantMediaItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            listCache[sectionKey]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS }
                ?.let { return@withContext it.items }
            val dbRows = runCatching { tmdbDao?.getBySection(sectionKey).orEmpty() }.getOrDefault(emptyList())
            if (dbRows.isNotEmpty() && now - dbRows.first().updatedAtMs < CACHE_TTL_MS) {
                val restored = dbRows.map { it.toDomain() }
                listCache[sectionKey] = CacheEntry(restored, dbRows.first().updatedAtMs)
                return@withContext restored
            }
        }
        val items = fetchMultiplePages(
            path = endpoint,
            fixedType = fixedType,
            maxPages = 3,
            extraParams = extraParams,
        )
        if (items.isNotEmpty()) {
            listCache[sectionKey] = CacheEntry(items, now)
            runCatching {
                tmdbDao?.clearSection(sectionKey)
                tmdbDao?.upsertAll(
                    items.mapIndexed { idx, item ->
                        InstantTmdbItemEntity(
                            entryKey = "${sectionKey}_${item.contentKey}",
                            sectionKey = sectionKey,
                            tmdbId = item.tmdbId,
                            mediaType = item.mediaType.apiValue,
                            title = item.title,
                            originalTitle = item.originalTitle,
                            overview = item.overview,
                            releaseYear = item.releaseYear,
                            posterUrl = item.posterUrl,
                            backdropUrl = item.backdropUrl,
                            rating = item.rating,
                            genreIdsCsv = item.genreIds.joinToString(","),
                            sortOrder = idx,
                            updatedAtMs = now,
                        )
                    }
                )
            }
        }
        items
    }

    private fun InstantTmdbItemEntity.toDomain(): InstantMediaItem = InstantMediaItem(
        tmdbId = tmdbId,
        mediaType = if (mediaType == InstantMediaType.TV.apiValue) InstantMediaType.TV else InstantMediaType.MOVIE,
        title = title,
        originalTitle = originalTitle,
        releaseYear = releaseYear,
        posterUrl = posterUrl,
        overview = overview,
        rating = rating,
        genreIds = genreIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() },
        backdropUrl = backdropUrl,
    )

    private suspend fun fetchPagesRaw(
        path: String,
        fixedType: InstantMediaType?,
        maxPages: Int,
        extraParams: Map<String, String>,
        language: String,
    ): List<InstantMediaItem> = coroutineScope {
        if (apiKey.isBlank() || maxPages <= 0) return@coroutineScope emptyList()
        fun buildUrl(page: Int): String {
            val b = "https://api.themoviedb.org/3/$path".toHttpUrl().newBuilder()
                .addQueryParameter("api_key", apiKey)
                .addQueryParameter("language", language)
                .addQueryParameter("include_adult", "false")
                .addQueryParameter("page", page.toString())
            extraParams.forEach { (k, v) -> b.addQueryParameter(k, v) }
            return b.build().toString()
        }

        val firstBody = executeGet(buildUrl(1)) ?: return@coroutineScope emptyList()
        val firstParsed = runCatching { json.decodeFromString<MultiSearchResponse>(firstBody) }.getOrNull()
            ?: return@coroutineScope emptyList()

        val targetPages = minOf(firstParsed.totalPages.coerceAtLeast(1), maxPages)
        val allDtos = ArrayList<SearchItemDto>(targetPages * 20)
        allDtos.addAll(firstParsed.results)

        if (targetPages > 1) {
            val restPages = (2..targetPages).map { page ->
                async(Dispatchers.IO) {
                    val body = executeGet(buildUrl(page)) ?: return@async emptyList()
                    runCatching { json.decodeFromString<MultiSearchResponse>(body) }.getOrNull()?.results.orEmpty()
                }
            }.awaitAll()
            restPages.forEach { allDtos.addAll(it) }
        }

        mapDtosToItems(allDtos, fixedType).distinctBy { it.contentKey }
    }

    internal suspend fun fetchMultiplePages(
        path: String,
        fixedType: InstantMediaType?,
        maxPages: Int,
        extraParams: Map<String, String> = emptyMap(),
        language: String = "ar-SA",
        fallbackToEnglishTitles: Boolean = true,
    ): List<InstantMediaItem> = coroutineScope {
        if (!fallbackToEnglishTitles || language != "ar-SA") {
            return@coroutineScope fetchPagesRaw(path, fixedType, maxPages, extraParams, language)
        }
        val arDef = async(Dispatchers.IO) { fetchPagesRaw(path, fixedType, maxPages, extraParams, "ar-SA") }
        val enDef = async(Dispatchers.IO) { fetchPagesRaw(path, fixedType, maxPages, extraParams, "en-US") }
        val arItems = arDef.await()
        val enByKey = enDef.await().associateBy { it.contentKey }
        arItems.map { item ->
            val enItem = enByKey[item.contentKey]
            val bestTitle = preferArabicOrEnglish(item.title, enItem?.title)
            val bestOrig = enItem?.title?.takeIf { it.isNotBlank() } ?: item.originalTitle
            if (bestTitle != item.title || bestOrig != item.originalTitle) {
                item.copy(title = bestTitle, originalTitle = bestOrig)
            } else {
                item
            }
        }
    }

    private fun mapDtosToItems(
        dtos: List<SearchItemDto>,
        fixedType: InstantMediaType?,
    ): List<InstantMediaItem> {
        return dtos.mapNotNull { dto ->
            val type = fixedType ?: when (dto.mediaType) {
                "movie" -> InstantMediaType.MOVIE
                "tv" -> InstantMediaType.TV
                else -> return@mapNotNull null
            }
            val displayTitle = (dto.title ?: dto.name).orEmpty().ifBlank { return@mapNotNull null }
            val origTitle = (dto.originalTitle ?: dto.originalName).orEmpty().ifBlank { displayTitle }
            val year = (dto.releaseDate ?: dto.firstAirDate)?.take(4)?.toIntOrNull()
            val cleanRating = dto.voteAverage?.takeIf { it > 0.0 && it < 9.95 }
            InstantMediaItem(
                tmdbId = dto.id,
                mediaType = type,
                title = displayTitle,
                originalTitle = origTitle,
                releaseYear = year,
                posterUrl = dto.posterPath?.let { "$POSTER_BASE$it" },
                backdropUrl = dto.backdropPath?.let { "$BACKDROP_BASE$it" },
                overview = dto.overview.orEmpty(),
                rating = cleanRating,
                genreIds = dto.genreIds.orEmpty(),
            )
        }
    }

    suspend fun searchMulti(query: String): List<InstantMediaItem> = coroutineScope {
        val cleanQuery = query.trim()
        if (apiKey.isBlank() || cleanQuery.isBlank()) return@coroutineScope emptyList()

        val arMultiDef = async(Dispatchers.IO) {
            fetchMultiplePages(
                path = "search/multi",
                fixedType = null,
                maxPages = 12,
                extraParams = mapOf("query" to cleanQuery),
                language = "ar-SA",
                fallbackToEnglishTitles = false,
            )
        }
        val enMoviesDef = async(Dispatchers.IO) {
            fetchMultiplePages(
                path = "search/movie",
                fixedType = InstantMediaType.MOVIE,
                maxPages = 6,
                extraParams = mapOf("query" to cleanQuery),
                language = "en-US",
                fallbackToEnglishTitles = false,
            )
        }
        val enTvDef = async(Dispatchers.IO) {
            fetchMultiplePages(
                path = "search/tv",
                fixedType = InstantMediaType.TV,
                maxPages = 6,
                extraParams = mapOf("query" to cleanQuery),
                language = "en-US",
                fallbackToEnglishTitles = false,
            )
        }

        val arList = arMultiDef.await()
        val enList = enMoviesDef.await() + enTvDef.await()
        val enByKey = enList.associateBy { it.contentKey }

        val combined = linkedMapOf<String, InstantMediaItem>()
        for (item in arList) {
            val enItem = enByKey[item.contentKey]
            val bestTitle = preferArabicOrEnglish(item.title, enItem?.title)
            val bestOrig = enItem?.title?.takeIf { it.isNotBlank() } ?: item.originalTitle
            combined[item.contentKey] = if (bestTitle != item.title || bestOrig != item.originalTitle) {
                item.copy(title = bestTitle, originalTitle = bestOrig)
            } else {
                item
            }
        }
        for (item in enList) {
            combined.putIfAbsent(item.contentKey, item)
        }
        combined.values.toList()
    }

    suspend fun searchPeople(query: String): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (apiKey.isBlank() || cleanQuery.isBlank()) return@withContext emptyList()
        val url = "https://api.themoviedb.org/3/search/person".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("query", cleanQuery)
            .addQueryParameter("include_adult", "false")
            .addQueryParameter("language", "ar-SA")
            .build()
        val body = executeGet(url.toString()) ?: return@withContext emptyList()
        val parsed = runCatching { json.decodeFromString<MultiSearchResponse>(body) }.getOrNull()
            ?: return@withContext emptyList()
        parsed.results.mapNotNull { dto ->
            val personName = (dto.name ?: dto.title).orEmpty().trim()
            if (dto.id > 0 && personName.isNotBlank()) dto.id to personName else null
        }.distinctBy { it.first }
    }

    suspend fun resolveAddonItemToTmdb(
        rawId: String,
        rawType: String,
        title: String,
        releaseYear: String? = null,
    ): InstantMediaItem? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        val cleanId = rawId.trim()
        val isSeriesLike = rawType.equals("series", ignoreCase = true) ||
            rawType.equals("tv", ignoreCase = true) ||
            rawType.equals("anime", ignoreCase = true)
        val preferredType = if (isSeriesLike) InstantMediaType.TV else InstantMediaType.MOVIE
        val altType = if (preferredType == InstantMediaType.MOVIE) InstantMediaType.TV else InstantMediaType.MOVIE

        // Step 1: tmdb:12345
        if (cleanId.startsWith("tmdb:", ignoreCase = true)) {
            val tmdbNum = cleanId.substringAfter(":").substringBefore(":").toIntOrNull()
            if (tmdbNum != null && tmdbNum > 0) {
                return@withContext getDetails(tmdbNum, preferredType) ?: getDetails(tmdbNum, altType)
            }
        }

        // Step 2: IMDb ID tt1234567 -> TMDB /find/
        if (cleanId.startsWith("tt", ignoreCase = true)) {
            val imdbId = cleanId.substringBefore(":")
            val findUrl = "https://api.themoviedb.org/3/find/$imdbId".toHttpUrl().newBuilder()
                .addQueryParameter("api_key", apiKey)
                .addQueryParameter("external_source", "imdb_id")
                .addQueryParameter("language", "ar")
                .build()
            val req = Request.Builder().url(findUrl).get().build()
            val foundPair = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val dto = json.decodeFromString<FindResponseDto>(body)
                    val firstMovie = dto.movieResults.firstOrNull()?.id
                    val firstTv = dto.tvResults.firstOrNull()?.id
                    if (preferredType == InstantMediaType.TV) {
                        firstTv?.let { it to InstantMediaType.TV }
                            ?: firstMovie?.let { it to InstantMediaType.MOVIE }
                    } else {
                        firstMovie?.let { it to InstantMediaType.MOVIE }
                            ?: firstTv?.let { it to InstantMediaType.TV }
                    }
                }
            }.getOrNull()

            if (foundPair != null) {
                return@withContext getDetails(foundPair.first, foundPair.second)
            }
        }

        // Step 3: Fallback search by cleaned title + year
        val extractedYear = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val rawClean = title.trim()
            .replace(Regex("^(?:مشاهدة\\s+وتحميل|تحميل\\s+ومشاهدة|مشاهدة|تحميل)\\s+"), "")
            .replace(Regex("^(?:مسلسل|فيلم|فلم|أنمي|انمي|برنامج|مسرحية|كارتون|كرتون)\\s+"), "")
            .replace(Regex("\\s*[-–|:]?\\s*(?:الحلقة|حلقة|الموسم|موسم|الجزء|جزء)\\s+.*$"), "")
            .replace(Regex("\\s*[\\(\\[]\\s*(?:\\d{3,4}p|4k|uhd|hd|fhd|sd|cam|web[- ]?dl|bluray|\\d{4})\\s*[\\)\\]]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:مترجم|مدبلج|اون\\s*لاين|أون\\s*لاين|كامل|كاملة|مجان[اً]?|بجودة|عالية|HD|FHD|4K|UHD|WEB[- ]?DL|BluRay|1080p|720p).*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:19\\d{2}|20\\d{2})\\b.*$"), "")
            .replace(Regex("\\s+[-–|:]\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val cleanTitle = rawClean.ifBlank { title.trim() }
        if (cleanTitle.isBlank()) return@withContext null
        val targetYear = releaseYear?.trim()?.take(4)?.toIntOrNull() ?: extractedYear
        val noTrailingNum = cleanTitle.replace(Regex("\\s+\\d{1,2}$"), "").trim()
        val candidates = searchMulti(cleanTitle)
            .ifEmpty { if (noTrailingNum.isNotBlank() && noTrailingNum != cleanTitle) searchMulti(noTrailingNum) else emptyList() }
            .ifEmpty { if (cleanTitle != title.trim()) searchMulti(title.trim()) else emptyList() }
        if (candidates.isEmpty()) return@withContext null

        val best = candidates.firstOrNull { it.mediaType == preferredType && (targetYear == null || it.releaseYear == targetYear) }
            ?: candidates.firstOrNull { it.mediaType == preferredType }
            ?: candidates.firstOrNull { targetYear != null && it.releaseYear == targetYear }
            ?: candidates.first()

        getDetails(best.tmdbId, best.mediaType) ?: best
    }

    suspend fun getDetails(tmdbId: Int, type: InstantMediaType): InstantMediaItem? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || tmdbId <= 0) return@withContext null
        val url = "https://api.themoviedb.org/3/${type.apiValue}/$tmdbId".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("language", "ar-SA")
            .addQueryParameter("append_to_response", "external_ids")
            .build()

        val body = executeGet(url.toString()) ?: return@withContext null
        val dto = runCatching { json.decodeFromString<DetailDto>(body) }.getOrNull()
            ?: return@withContext null

        val displayTitle = (dto.title ?: dto.name).orEmpty().ifBlank { return@withContext null }
        val origTitle = (dto.originalTitle ?: dto.originalName).orEmpty().ifBlank { displayTitle }
        val year = (dto.releaseDate ?: dto.firstAirDate)?.take(4)?.toIntOrNull()
        val seasons = dto.seasons.orEmpty()
            .filter { it.seasonNumber > 0 && it.episodeCount > 0 }
            .map { InstantSeasonSummary(it.seasonNumber, it.name.orEmpty().ifBlank { "الموسم ${it.seasonNumber}" }, it.episodeCount) }
        val cleanRating = dto.voteAverage?.takeIf { it > 0.0 && it < 9.95 }

        InstantMediaItem(
            tmdbId = dto.id,
            mediaType = type,
            title = displayTitle,
            originalTitle = origTitle,
            releaseYear = year,
            posterUrl = dto.posterPath?.let { "$POSTER_BASE$it" },
                backdropUrl = dto.backdropPath?.let { "$BACKDROP_BASE$it" },
            overview = dto.overview.orEmpty(),
            imdbId = dto.imdbId ?: dto.externalIds?.imdbId,
            seasons = seasons,
            rating = cleanRating,
            genreIds = dto.genres.orEmpty().map { it.id },
        )
    }

    suspend fun getEnglishTitle(tmdbId: Int, type: InstantMediaType): String? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || tmdbId <= 0) return@withContext null
        val url = "https://api.themoviedb.org/3/${type.apiValue}/$tmdbId".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("language", "en-US")
            .build()
        val body = executeGet(url.toString()) ?: return@withContext null
        val dto = runCatching { json.decodeFromString<DetailDto>(body) }.getOrNull() ?: return@withContext null
        (dto.title ?: dto.name)?.trim()?.takeIf { it.isNotBlank() }
    }

    suspend fun resolveByNumericId(tmdbId: Int): List<InstantMediaItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<InstantMediaItem>()
        getDetails(tmdbId, InstantMediaType.MOVIE)?.let { results.add(it) }
        getDetails(tmdbId, InstantMediaType.TV)?.let { results.add(it) }
        results
    }

    internal fun executeGet(url: String): String? {
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    @Serializable
    private data class MultiSearchResponse(
        val page: Int = 1,
        @SerialName("total_pages") val totalPages: Int = 1,
        @SerialName("total_results") val totalResults: Int = 0,
        val results: List<SearchItemDto> = emptyList(),
    )

    @Serializable
    private data class SearchItemDto(
        val id: Int,
        @SerialName("media_type") val mediaType: String? = null,
        val title: String? = null,
        val name: String? = null,
        @SerialName("original_title") val originalTitle: String? = null,
        @SerialName("original_name") val originalName: String? = null,
        @SerialName("release_date") val releaseDate: String? = null,
        @SerialName("first_air_date") val firstAirDate: String? = null,
        @SerialName("poster_path") val posterPath: String? = null,
        @SerialName("backdrop_path") val backdropPath: String? = null,
        val overview: String? = null,
        @SerialName("vote_average") val voteAverage: Double? = null,
        @SerialName("genre_ids") val genreIds: List<Int>? = null,
    )

    @Serializable
    private data class DetailDto(
        val id: Int,
        val title: String? = null,
        val name: String? = null,
        @SerialName("original_title") val originalTitle: String? = null,
        @SerialName("original_name") val originalName: String? = null,
        @SerialName("release_date") val releaseDate: String? = null,
        @SerialName("first_air_date") val firstAirDate: String? = null,
        @SerialName("poster_path") val posterPath: String? = null,
        @SerialName("backdrop_path") val backdropPath: String? = null,
        val overview: String? = null,
        @SerialName("imdb_id") val imdbId: String? = null,
        @SerialName("external_ids") val externalIds: ExternalIdsDto? = null,
        val seasons: List<SeasonDto>? = null,
        @SerialName("vote_average") val voteAverage: Double? = null,
        val genres: List<GenreDto>? = null,
    )

    @Serializable
    private data class FindResponseDto(
        @SerialName("movie_results") val movieResults: List<FindItemDto> = emptyList(),
        @SerialName("tv_results") val tvResults: List<FindItemDto> = emptyList(),
    )

    @Serializable
    private data class FindItemDto(val id: Int)

    @Serializable
    private data class GenreDto(val id: Int, val name: String? = null)

    @Serializable
    private data class ExternalIdsDto(@SerialName("imdb_id") val imdbId: String? = null)

    @Serializable
    private data class SeasonDto(
        @SerialName("season_number") val seasonNumber: Int = 0,
        val name: String? = null,
        @SerialName("episode_count") val episodeCount: Int = 0,
    )

    companion object {
        internal fun hasArabicLetters(text: String): Boolean =
            text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' }

        internal fun preferArabicOrEnglish(arTitle: String?, enTitle: String?): String {
            val ar = arTitle?.trim().orEmpty()
            val en = enTitle?.trim().orEmpty()
            if (ar.isNotBlank() && hasArabicLetters(ar)) return ar
            if (en.isNotBlank()) return en
            return ar
        }

        const val POSTER_BASE = "https://image.tmdb.org/t/p/w500"
        internal const val BACKDROP_BASE = "https://image.tmdb.org/t/p/w780"
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
