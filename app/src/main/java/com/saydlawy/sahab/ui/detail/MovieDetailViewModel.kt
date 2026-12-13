package com.saydlawy.sahab.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saydlawy.sahab.AppContainer
import com.saydlawy.sahab.data.FavItem
import com.saydlawy.sahab.data.Kind
import com.saydlawy.sahab.data.Poster
import com.saydlawy.sahab.data.MovieDetails
import com.saydlawy.sahab.data.catalog.CatalogMovieEntity
import com.saydlawy.sahab.data.catalog.buildCatalogSearchTitle
import com.saydlawy.sahab.util.RatingSanitizer
import com.saydlawy.sahab.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DetailUiState<T>(
    val loading: Boolean = true,
    val data: T? = null,
    val error: String? = null,
)

class MovieDetailViewModel(private val container: AppContainer, private val id: String) : ViewModel() {

    private val _state = MutableStateFlow(DetailUiState<MovieDetails>())
    val state = _state.asStateFlow()
    private val _suggestedItems = MutableStateFlow<List<Poster>>(emptyList())
    val suggestedItems = _suggestedItems.asStateFlow()

    private fun loadSuggestedFromSameCategory() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val all = container.repo.movies(null)
                val current = all.firstOrNull { it.id == id } ?: return@runCatching
                val catId = current.categoryId.ifBlank { current.categoryIds.firstOrNull().orEmpty() }
                if (catId.isBlank()) return@runCatching
                val sameCat = all.filter { it.id != id && it.belongsToCategory(catId) }.take(16)
                if (sameCat.isNotEmpty()) {
                    _suggestedItems.value = sameCat
                }
            }
        }
    }


    private val _aiState = MutableStateFlow<com.saydlawy.sahab.data.ai.AiGenerationState>(com.saydlawy.sahab.data.ai.AiGenerationState.Idle)
    val aiState = _aiState.asStateFlow()

    private val _refreshingMetadata = MutableStateFlow(false)
    val refreshingMetadata = _refreshingMetadata.asStateFlow()

    private val _isAdminLocked = MutableStateFlow(false)
    val isAdminLocked = _isAdminLocked.asStateFlow()

    private val _availableGenres = MutableStateFlow<List<String>>(emptyList())
    val availableGenres = _availableGenres.asStateFlow()

    private val _adminSaveMessage = MutableStateFlow<String?>(null)
    val adminSaveMessage = _adminSaveMessage.asStateFlow()

    fun translatePlot() {
        viewModelScope.launch {
            val details = _state.value.data
            if (details == null || details.plot.isBlank()) {
                _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Error("لا توجد قصة لترجمتها")
                return@launch
            }
            _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Loading
            val entity = withContext(Dispatchers.IO) {
                runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
            }
            val result = translatePlotWithKeyRotation(
                container = container,
                title = details.name,
                plot = details.plot,
            )
            if (result == null) {
                _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.NoKey
                return@launch
            }
            when (result) {
                is com.saydlawy.sahab.data.ai.GeminiResult.Success -> {
                    val now = System.currentTimeMillis()
                    if (entity != null) {
                        withContext(Dispatchers.IO) {
                            container.catalogDb.movieDao().updateAiPlot(
                                sahabId = entity.sahabId,
                                plot = result.story,
                                source = "gemini_translate",
                                confidence = result.confidence,
                                identifiedTitle = entity.identifiedTitle.ifBlank { details.name },
                                now = now,
                                searchTitle = buildCatalogSearchTitle(
                                    entity.titleAr,
                                    entity.titleEn,
                                    entity.identifiedTitle,
                                ),
                            )
                        }
                    } else {
                        val newEntity = CatalogMovieEntity(
                            sahabId = CatalogMovieEntity.idPending(id, "movie"),
                            novaStreamId = id,
                            titleAr = details.name,
                            year = details.year,
                            plot = result.story,
                            plotSource = "gemini_translate",
                            plotConfidence = result.confidence,
                            identifiedTitle = details.name,
                            posterUrl = details.image,
                            backdropUrl = details.backdrop,
                            cast = details.cast,
                            director = details.director,
                            genre = details.genre,
                            runtime = details.duration,
                            rating = RatingSanitizer.format(details.rating),
                            containerExtension = details.ext,
                            needsEnrichment = 0,
                            lastEnriched = now,
                            lastSeen = now,
                            needsCloudPush = 1,
                            updatedAt = now,
                            searchTitle = buildCatalogSearchTitle(details.name),
                        )
                        withContext(Dispatchers.IO) {
                            runCatching { container.catalogDb.movieDao().upsert(newEntity) }
                        }
                    }
                    val updated = withContext(Dispatchers.IO) {
                        runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
                    }
                    if (updated != null) {
                        container.appScope.launch(Dispatchers.IO) {
                            container.catalogSync.maybeAutoUploadToCloud(updated)
                        }
                        _state.update { DetailUiState(loading = false, data = updated.toMovieDetails()) }
                    } else {
                        _state.update { st ->
                            val d = st.data
                            if (d != null) st.copy(data = d.copy(plot = result.story)) else st
                        }
                    }
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Success(result.story, result.sources)
                }
                is com.saydlawy.sahab.data.ai.GeminiResult.RateLimited ->
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.RateLimited
                is com.saydlawy.sahab.data.ai.GeminiResult.InvalidKey ->
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.InvalidKey
                is com.saydlawy.sahab.data.ai.GeminiResult.Error ->
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Error(result.message)
            }
        }
    }

    fun generateAiStory() {
        viewModelScope.launch {
            _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Loading
            val details = _state.value.data
            if (details == null) {
                _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Error("لا توجد بيانات معروضة")
                return@launch
            }
            val entity = withContext(Dispatchers.IO) {
                runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
            }
            val imdbId = entity?.imdbId ?: ""
            val result = generateStoryWithKeyRotation(
                container = container,
                rawName = details.name,
                year = details.year,
                imdbId = imdbId,
                posterUrl = details.image,
                contentType = com.saydlawy.sahab.data.ai.ContentType.MOVIE,
            )
            if (result == null) {
                _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.NoKey
                return@launch
            }
            when (result) {
                is com.saydlawy.sahab.data.ai.GeminiResult.Success -> {
                    val now = System.currentTimeMillis()
                    if (entity != null) {
                        withContext(Dispatchers.IO) {
                            container.catalogDb.movieDao().updateAiPlot(
                                sahabId = entity.sahabId,
                                plot = result.story,
                                source = "gemini_user_key",
                                confidence = result.confidence,
                                identifiedTitle = result.identifiedTitle,
                                now = now,
                                searchTitle = buildCatalogSearchTitle(
                                    entity.titleAr,
                                    entity.titleEn,
                                    result.identifiedTitle,
                                ),
                            )
                        }
                    } else {
                        val newEntity = CatalogMovieEntity(
                            sahabId = CatalogMovieEntity.idPending(id, "movie"),
                            novaStreamId = id,
                            titleAr = details.name,
                            year = details.year,
                            plot = result.story,
                            plotSource = "gemini_user_key",
                            plotConfidence = result.confidence,
                            identifiedTitle = result.identifiedTitle,
                            posterUrl = details.image,
                            backdropUrl = details.backdrop,
                            cast = details.cast,
                            director = details.director,
                            genre = details.genre,
                            runtime = details.duration,
                            rating = RatingSanitizer.format(details.rating),
                            containerExtension = details.ext,
                            needsEnrichment = 0,
                            lastEnriched = now,
                            lastSeen = now,
                            needsCloudPush = 1,
                            updatedAt = now,
                            searchTitle = buildCatalogSearchTitle(details.name, result.identifiedTitle),
                        )
                        withContext(Dispatchers.IO) {
                            runCatching { container.catalogDb.movieDao().upsert(newEntity) }
                        }
                    }
                    val updated = withContext(Dispatchers.IO) {
                        runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
                    }
                    if (updated != null) {
                        // رفع القصة الجديدة وفق بوابة الصلاحيات والإعدادات
                        container.appScope.launch(Dispatchers.IO) {
                            container.catalogSync.maybeAutoUploadToCloud(updated)
                        }
                        _state.update { DetailUiState(loading = false, data = updated.toMovieDetails()) }
                    } else {
                        _state.update { st ->
                            val d = st.data
                            if (d != null) st.copy(data = d.copy(plot = result.story)) else st
                        }
                    }
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Success(result.story, result.sources)
                }
                is com.saydlawy.sahab.data.ai.GeminiResult.RateLimited -> {
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.RateLimited
                }
                is com.saydlawy.sahab.data.ai.GeminiResult.InvalidKey -> {
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.InvalidKey
                }
                is com.saydlawy.sahab.data.ai.GeminiResult.Error -> {
                    _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Error(result.message)
                }
            }
        }
    }

    fun dismissAiDialog() {
        _aiState.value = com.saydlawy.sahab.data.ai.AiGenerationState.Idle
    }

    init {
        loadSuggestedFromSameCategory()
        load()
    }

    private fun CatalogMovieEntity.toMovieDetails(): MovieDetails {
        val posters = postersJson
            .lineSequence()
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
            .toList()
        return MovieDetails(
            id = novaStreamId,
            name = titleAr.ifBlank { titleEn },
            image = posterUrl,
            backdrop = backdropUrl.ifBlank { posterUrl },
            plot = plot,
            cast = cast,
            castMembers = com.saydlawy.sahab.data.catalog.parseCastMembersJson(castJson),
            director = director,
            genre = genre,
            year = year,
            duration = runtime,
            rating = RatingSanitizer.format(rating, tmdbVoteCount),
            ext = containerExtension,
            posterUrls = posters,
            trailerUrl = trailerUrl,
        )
    }

    fun load() {
        viewModelScope.launch {
            // 1. Instant: read from Room
            val fromRoom = withContext(Dispatchers.IO) {
                runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
            }

            if (fromRoom != null) {
                _isAdminLocked.value = fromRoom.plotSource == "admin_locked"
                var currentDetails = fromRoom.toMovieDetails()
                _state.update { DetailUiState(loading = false, data = currentDetails) }

                // 2. Run IPTV fast details and Admin TMDB enrichment in parallel — show whichever arrives first
                val shouldFetchRemote = currentDetails.plot.isBlank()
                val shouldEnrich = container.authManager.isAdmin &&
                    fromRoom.plotSource != "admin_locked" &&
                    (fromRoom.needsEnrichment == 1 || currentDetails.plot.isBlank())

                if (shouldFetchRemote) {
                    launch {
                        try {
                            val remote = container.repo.movieDetails(id)
                            if (remote.ext.isNotBlank()) {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        container.catalogDb.movieDao().updateMovieExtension(id, remote.ext, System.currentTimeMillis())
                                    }
                                }
                            }
                            _state.update { st ->
                                val base = st.data ?: currentDetails
                                val merged = base.copy(
                                    image = base.image.ifBlank { remote.image },
                                    backdrop = if (base.backdrop.isBlank() || base.backdrop == base.image) {
                                        remote.backdrop.ifBlank { base.backdrop }
                                    } else {
                                        base.backdrop
                                    },
                                    plot = base.plot.ifBlank { remote.plot },
                                    cast = base.cast.ifBlank { remote.cast },
                                    director = base.director.ifBlank { remote.director },
                                    genre = base.genre.ifBlank { remote.genre },
                                    year = base.year.ifBlank { remote.year },
                                    duration = base.duration.ifBlank { remote.duration },
                                    rating = RatingSanitizer.format(base.rating).ifBlank { RatingSanitizer.format(remote.rating) },
                                    ext = remote.ext.ifBlank { base.ext },
                                )
                                DetailUiState(loading = false, data = merged)
                            }
                        } catch (_: Exception) {
                            // Keep existing details if remote fallback fails
                        }
                    }
                }

                if (shouldEnrich) {
                    launch {
                        try {
                            container.catalogSync.enrichOne(container.repo, container.tmdb, id)
                            val updated = withContext(Dispatchers.IO) {
                                runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
                            }
                            if (updated != null) {
                                val enriched = updated.toMovieDetails()
                                _state.update { st ->
                                    val prev = st.data
                                    val merged = if (prev != null) {
                                        enriched.copy(
                                            plot = enriched.plot.ifBlank { prev.plot },
                                            cast = enriched.cast.ifBlank { prev.cast },
                                            director = enriched.director.ifBlank { prev.director },
                                            genre = enriched.genre.ifBlank { prev.genre },
                                            year = enriched.year.ifBlank { prev.year },
                                            duration = enriched.duration.ifBlank { prev.duration },
                                            rating = RatingSanitizer.format(enriched.rating).ifBlank { prev.rating },
                                            ext = enriched.ext.ifBlank { prev.ext },
                                        )
                                    } else {
                                        enriched
                                    }
                                    DetailUiState(loading = false, data = merged)
                                }
                            }
                        } catch (_: Exception) {
                            // Keep showing basic data on enrichment failure
                        }
                    }
                }
                return@launch
            }

            // 3. Fallback: movie not yet in Room — use original repo path
            _state.update { DetailUiState(loading = true) }
            try {
                val details = container.repo.movieDetails(id)
                _state.update { DetailUiState(loading = false, data = details) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { DetailUiState(loading = false, error = e.userMessage()) }
            }
        }
    }

    fun toggleFavorite(details: MovieDetails) {
        viewModelScope.launch {
            container.prefs.toggleFavorite(
                FavItem(Kind.MOVIE, details.id, details.name, details.image, details.ext, accountId = container.prefs.currentActiveAccountId())
            )
        }
    }

    fun refreshMetadata() {
        if (_refreshingMetadata.value) return
        viewModelScope.launch {
            _refreshingMetadata.value = true
            try {
                container.catalogSync.enrichOne(container.repo, container.tmdb, id, force = true)
                val updated = withContext(Dispatchers.IO) {
                    runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
                }
                if (updated != null) {
                    _state.update { DetailUiState(loading = false, data = updated.toMovieDetails()) }
                } else {
                    val details = container.repo.movieDetails(id)
                    _state.update { DetailUiState(loading = false, data = details) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing details visible if manual refresh fails
            } finally {
                _refreshingMetadata.value = false
            }
        }
    }

    suspend fun searchTmdbCandidates(query: String): List<com.saydlawy.sahab.data.TmdbSearchResult> {
        val q = query.trim()
        if (q.isBlank() || !container.tmdb.hasApiKey()) return emptyList()
        return withContext(Dispatchers.IO) {
            val directId = q.toIntOrNull()?.takeIf { it > 0 }
                ?: TMDB_URL_ID_REGEX.find(q)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val direct = directId?.let { id ->
                runCatching { container.tmdb.getMovieDetailsById(id) }.getOrNull()?.let { m ->
                    listOf(
                        com.saydlawy.sahab.data.TmdbSearchResult(
                            id = m.id,
                            title = m.title,
                            releaseDate = m.releaseDate,
                            voteCount = m.voteCount,
                            popularity = m.popularity,
                            posterPath = m.posterPath,
                            voteAverage = m.voteAverage,
                        )
                    )
                }
            }.orEmpty()
            val ar = (container.tmdb.searchMovieOutcome(q, null, "ar-SA") as? com.saydlawy.sahab.data.TmdbApi.SearchOutcome.Ok)?.results.orEmpty()
            val en = (container.tmdb.searchMovieOutcome(q, null, "en-US") as? com.saydlawy.sahab.data.TmdbApi.SearchOutcome.Ok)?.results.orEmpty()
            (direct + ar + en).distinctBy { it.id }.take(15)
        }
    }

    fun applyManualTmdbMatch(tmdbId: Int) {
        if (_refreshingMetadata.value) return
        viewModelScope.launch {
            _refreshingMetadata.value = true
            try {
                val ok = withContext(Dispatchers.IO) {
                    container.catalogSync.applyManualTmdbMatch(container.tmdb, id, tmdbId, "movie")
                }
                if (ok) {
                    val updated = withContext(Dispatchers.IO) {
                        runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
                    }
                    if (updated != null) {
                        _isAdminLocked.value = updated.plotSource == "admin_locked"
                        _state.update { DetailUiState(loading = false, data = updated.toMovieDetails()) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                _refreshingMetadata.value = false
            }
        }
    }

    fun clearAdminSaveMessage() {
        _adminSaveMessage.value = null
    }

    fun loadAvailableGenres() {
        viewModelScope.launch {
            _availableGenres.value = container.catalogSync.getAvailableGenres("movie")
        }
    }

    fun saveAdminCatalogEdit(
        title: String,
        posterUrl: String,
        genre: String,
        lockItem: Boolean,
    ) {
        if (_refreshingMetadata.value) return
        val current = _state.value.data
        viewModelScope.launch {
            _refreshingMetadata.value = true
            try {
                val res = container.catalogSync.applyAdminCatalogEdit(
                    streamId = id,
                    mediaType = "movie",
                    titleAr = title,
                    posterUrl = posterUrl,
                    genre = genre,
                    lockItem = lockItem,
                    fallbackTitle = current?.name.orEmpty(),
                    fallbackPoster = current?.image.orEmpty(),
                    fallbackBackdrop = current?.backdrop.orEmpty(),
                    fallbackPlot = current?.plot.orEmpty(),
                    fallbackYear = current?.year.orEmpty(),
                    fallbackCast = current?.cast.orEmpty(),
                    fallbackDirector = current?.director.orEmpty(),
                    fallbackRating = current?.rating.orEmpty(),
                    fallbackRuntime = current?.duration.orEmpty(),
                    fallbackExt = current?.ext.orEmpty(),
                    fallbackPosters = current?.posterUrls.orEmpty(),
                )
                val updated = withContext(Dispatchers.IO) {
                    runCatching { container.catalogDb.movieDao().findByStreamId(id, "movie") }.getOrNull()
                }
                if (updated != null) {
                    _isAdminLocked.value = updated.plotSource == "admin_locked"
                    _state.update { DetailUiState(loading = false, data = updated.toMovieDetails()) }
                }
                _adminSaveMessage.value = when {
                    res.pushedToCloud && lockItem -> "تم الحفظ والقفل 🔒 والمزامنة للسحابة لجميع المستخدمين"
                    res.pushedToCloud -> "تم الحفظ والمزامنة للسحابة لجميع المستخدمين"
                    else -> "تم الحفظ محلياً (سيُرفع للسحابة عند توفر الاتصال)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _adminSaveMessage.value = "تعذر الحفظ: ${e.userMessage()}"
            } finally {
                _refreshingMetadata.value = false
            }
        }
    }

    fun setAdminLock(locked: Boolean) {
        if (_refreshingMetadata.value) return
        viewModelScope.launch {
            _refreshingMetadata.value = true
            try {
                val res = container.catalogSync.setAdminCatalogLock(id, "movie", locked)
                if (res.savedInRoom) {
                    _isAdminLocked.value = locked
                    _adminSaveMessage.value = if (locked) {
                        if (res.pushedToCloud) "تم قفل العنصر 🔒 ومنع التعديل التلقائي" else "تم القفل محلياً 🔒"
                    } else {
                        if (res.pushedToCloud) "تم فك القفل 🔓" else "تم فك القفل محلياً 🔓"
                    }
                } else {
                    _adminSaveMessage.value = res.cloudError.ifBlank { "احفظ تعديلاً أولاً لتفعيل القفل" }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _refreshingMetadata.value = false
            }
        }
    }

    private companion object {
        val TMDB_URL_ID_REGEX = Regex("(?:movie|tv)/(\\d+)")
    }
}
