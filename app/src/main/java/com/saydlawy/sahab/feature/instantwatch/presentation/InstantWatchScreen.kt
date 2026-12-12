package com.saydlawy.sahab.feature.instantwatch.presentation


import com.saydlawy.sahab.ui.theme.Palette
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.feature.instantwatch.data.InstantDiscoverFeed
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.feature.instantwatch.data.DriveStreamCandidate
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.instantwatch.data.InstantSeasonSummary
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaType
import com.saydlawy.sahab.feature.instantwatch.data.InstantGenreTile
import com.saydlawy.sahab.feature.instantwatch.data.TmdbCatalog
import com.saydlawy.sahab.feature.instantwatch.domain.GateResult
import com.saydlawy.sahab.feature.instantwatch.domain.InputResolutionResult
import com.saydlawy.sahab.feature.instantwatch.domain.OrchestrationResult
import com.saydlawy.sahab.feature.instantwatch.domain.PlaybackSessionRequest
import com.saydlawy.sahab.feature.instantwatch.domain.ResolvedPlaybackSource
import com.saydlawy.sahab.feature.instantwatch.player.ActivePlaybackSession
import com.saydlawy.sahab.feature.torrent.domain.TorrentResolutionResult
import com.saydlawy.sahab.feature.torrent.domain.TorrentStreamCandidate
import com.saydlawy.sahab.feature.instantwatch.local.InstantCustomWatchlist
import com.saydlawy.sahab.feature.instantwatch.local.InstantWatchlistEntry
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private sealed class InstantWatchRoute {
    data object Home : InstantWatchRoute()
    data class SearchResults(val query: String, val items: List<InstantMediaItem>, val people: List<Pair<Int, String>> = emptyList(), val addonResults: List<AddonCatalogItem> = emptyList()) : InstantWatchRoute()
    data class Details(val item: InstantMediaItem) : InstantWatchRoute()
    data class Browse(val target: InstantBrowseTarget) : InstantWatchRoute()
    data class AddonCategories(val addonId: String, val addonName: String, val rows: List<AddonCatalogRow>) : InstantWatchRoute()
    data class AddonCategoryGrid(val row: AddonCatalogRow) : InstantWatchRoute()
}

@Composable
fun InstantWatchScreen(
    sessionManager: PlayerSessionManager,
    onRequireLogin: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTv = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION ||
        config.screenWidthDp >= 840

    val settings by sessionManager.preferences.settings.collectAsState()
    val customWatchlists by sessionManager.preferences.customWatchlists.collectAsState()
    var showCreateWatchlistDialog by remember { mutableStateOf(false) }
    var watchlistDialogItem by remember { mutableStateOf<InstantMediaItem?>(null) }
    val torrentSettings by sessionManager.torrentBridge.settings.collectAsState()
    var torrentTarget by remember { mutableStateOf<Triple<InstantMediaItem, Int?, Int?>?>(null) }
    var torrentStreams by remember { mutableStateOf<List<TorrentStreamCandidate>>(emptyList()) }
    val torrentCache = remember { mutableStateMapOf<String, List<TorrentStreamCandidate>>() }
    var isTorrentLoading by remember { mutableStateOf(false) }
    var resolvingTorrentId by remember { mutableStateOf<String?>(null) }
    var torrentError by remember { mutableStateOf<String?>(null) }
    val isSignedIn by sessionManager.authGate.observeAuthSignedIn()
        .collectAsState(initial = sessionManager.authGate.hasCachedUser())
    val activeSession by sessionManager.activeSession.collectAsState()
    val recentHistory by sessionManager.orchestrator.observeRecentHistory().collectAsState(initial = emptyList())

    val backStack = remember { mutableStateListOf<InstantWatchRoute>(InstantWatchRoute.Home) }
    val homeListState = rememberLazyListState()
    val route = backStack.lastOrNull() ?: InstantWatchRoute.Home
    fun navigateTo(next: InstantWatchRoute) {
        if (backStack.lastOrNull() != next) backStack.add(next)
    }
    fun navigateBack() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    fun resetToHome() {
        backStack.clear()
        backStack.add(InstantWatchRoute.Home)
    }
    var inputText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var discoverFeed by remember { mutableStateOf(InstantDiscoverFeed()) }
    var addonCatalogRows by remember { mutableStateOf<List<AddonCatalogRow>>(emptyList()) }
    var isFeedLoading by remember { mutableStateOf(false) }
    var isDiscoverMode by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf("home") } // home | discover | library | addons
    var selectedType by remember { mutableStateOf(StremioTypeFilter.ALL) }
    var selectedCatalogId by remember { mutableStateOf("latest") }
    var selectedGenre by remember { mutableStateOf(StremioGenreOption(null, "الافتراضي")) }
    val genreOptions = remember {
        listOf(
            StremioGenreOption(null, "الافتراضي"),
            StremioGenreOption(28, "أكشن"),
            StremioGenreOption(12, "مغامرة"),
            StremioGenreOption(16, "أنيميشن"),
            StremioGenreOption(35, "كوميديا"),
            StremioGenreOption(80, "جريمة"),
            StremioGenreOption(99, "وثائقي"),
            StremioGenreOption(18, "دراما"),
            StremioGenreOption(10751, "عائلي"),
            StremioGenreOption(14, "فانتازيا"),
            StremioGenreOption(27, "رعب"),
            StremioGenreOption(9648, "غموض"),
            StremioGenreOption(10749, "رومانسي"),
            StremioGenreOption(878, "خيال علمي"),
            StremioGenreOption(53, "إثارة"),
        )
    }
    val catalogOptions = remember(addonCatalogRows, selectedType) {
        buildList {
            add(StremioCatalogOption("latest", "أحدث الإصدارات"))
            add(StremioCatalogOption("trending", "الأكثر رواجاً"))
            add(StremioCatalogOption("top_rated", "الأعلى تقييماً"))
            add(StremioCatalogOption("arabic", "عربي"))
            add(StremioCatalogOption("anime", "أنمي"))
            addonCatalogRows
                .filter { row ->
                    when (selectedType) {
                        StremioTypeFilter.MOVIES -> row.type.equals("movie", ignoreCase = true)
                        StremioTypeFilter.SERIES -> row.type.equals("series", ignoreCase = true) || row.type.equals("tv", ignoreCase = true)
                        StremioTypeFilter.PLAYS -> row.title.contains("مسرح") || row.title.lowercase().contains("play")
                        StremioTypeFilter.ALL -> true
                    }
                }
                .forEach { row ->
                    add(StremioCatalogOption("addon_${row.id}", "${row.addonName} | ${row.title}", addonRow = row))
                }
        }
    }
    val selectedCatalog = catalogOptions.firstOrNull { it.id == selectedCatalogId } ?: catalogOptions.first()
    val activeGenreOptions = remember(selectedCatalog, genreOptions) {
        val rowGenres = selectedCatalog.addonRow?.genres.orEmpty()
        if (rowGenres.isNotEmpty()) {
            listOf(StremioGenreOption(null, "الافتراضي")) +
                rowGenres.mapIndexed { idx, g -> StremioGenreOption(idx + 1, g) }
        } else {
            genreOptions
        }
    }
    var addonDiscoverItems by remember { mutableStateOf<List<AddonCatalogItem>>(emptyList()) }
    var addonDiscoverLoading by remember { mutableStateOf(false) }
    var addonDiscoverHasMore by remember { mutableStateOf(false) }

    LaunchedEffect(selectedCatalog.id, selectedGenre.label, isDiscoverMode) {
        val row = selectedCatalog.addonRow
        if (!isDiscoverMode || row == null) {
            addonDiscoverItems = emptyList()
            addonDiscoverHasMore = false
            return@LaunchedEffect
        }
        if (selectedGenre.id == null) {
            addonDiscoverItems = row.items
            addonDiscoverHasMore = row.supportsSkip && row.addonId.isNotBlank() && row.catalogId.isNotBlank() && row.items.isNotEmpty()
        } else if (row.addonId.isNotBlank() && row.catalogId.isNotBlank()) {
            addonDiscoverLoading = true
            val fetched = runCatching {
                sessionManager.addonCacheRepository.loadDiscoverPage(
                    addonId = row.addonId,
                    catalogType = row.type,
                    catalogId = row.catalogId,
                    genre = selectedGenre.label,
                    skip = 0,
                )
            }.getOrDefault(emptyList())
            addonDiscoverItems = fetched
            addonDiscoverHasMore = row.supportsSkip && fetched.isNotEmpty()
            addonDiscoverLoading = false
        }
    }

    var playsItems by remember { mutableStateOf<List<InstantMediaItem>>(emptyList()) }
    var isPlaysLoading by remember { mutableStateOf(false) }
    var focusedItem by remember { mutableStateOf<InstantMediaItem?>(null) }

    BackHandler(enabled = activeSession == null && backStack.size > 1) {
        navigateBack()
    }

    LaunchedEffect(isSignedIn, settings.enabled) {
        if (!isSignedIn || !settings.enabled) {
            sessionManager.onServiceDisabledOrSignedOut()
            resetToHome()
        } else {
            isFeedLoading = true
            discoverFeed = sessionManager.tmdbRepository.loadDiscoverFeed()
            isFeedLoading = false
        }
    }

    LaunchedEffect(isSignedIn, settings.enabled, torrentSettings.enabled, torrentSettings.addons) {
        if (isSignedIn && settings.enabled && torrentSettings.enabled && torrentSettings.hasConfiguredAddons) {
            val cached = sessionManager.addonCacheRepository.loadCachedCatalogRows()
            if (cached.isNotEmpty()) {
                addonCatalogRows = cached
            }
            val fresh = sessionManager.addonCacheRepository.refreshCatalogRows(forceRefresh = false)
            if (fresh.isNotEmpty() || cached.isEmpty()) {
                addonCatalogRows = fresh
            }
        } else {
            addonCatalogRows = emptyList()
        }
    }

    LaunchedEffect(isDiscoverMode, selectedType) {
        if (isDiscoverMode && selectedType == StremioTypeFilter.PLAYS && playsItems.isEmpty()) {
            isPlaysLoading = true
            val res = sessionManager.inputResolver.resolve("مسرحية")
            playsItems = when (res) {
                is InputResolutionResult.MultipleMatches -> res.items
                is InputResolutionResult.SingleMatch -> listOf(res.item)
                else -> emptyList()
            }
            isPlaysLoading = false
        }
    }

    if (!settings.enabled) {
        GateMessageView(
            title = "المشاهدة الفورية معطلة",
            body = "تم تعطيل خدمة المشاهدة الفورية من الإعدادات. يمكنك إعادة تفعيلها في أي وقت.",
            primaryLabel = "رجوع",
            onPrimary = onBack,
            modifier = modifier,
        )
        return
    }

    if (!isSignedIn) {
        GateMessageView(
            title = "تسجيل الدخول مطلوب",
            body = "خدمة المشاهدة الفورية متاحة فقط بعد تسجيل الدخول بحسابك في سحاب.",
            primaryLabel = "تسجيل الدخول",
            onPrimary = onRequireLogin,
            secondaryLabel = "رجوع",
            onSecondary = onBack,
            modifier = modifier,
        )
        return
    }

    fun startPlayback(item: InstantMediaItem, season: Int? = null, episode: Int? = null) {
        scope.launch {
            isLoading = true
            statusMessage = null
            when (
                val res = sessionManager.orchestrator.preparePlayback(
                    PlaybackSessionRequest(item = item, seasonNumber = season, episodeNumber = episode),
                )
            ) {
                is OrchestrationResult.Ready -> {
                    sessionManager.startSession(
                        ActivePlaybackSession(
                            item = res.item,
                            seasonNumber = res.seasonNumber,
                            episodeNumber = res.episodeNumber,
                            source = res.source,
                            resumePositionMs = res.resumePositionMs,
                        ),
                    )
                }
                is OrchestrationResult.Denied -> {
                    statusMessage = when (val g = res.gate) {
                        GateResult.ServiceDisabled -> "الخدمة معطلة من الإعدادات."
                        GateResult.Unauthenticated -> {
                            onRequireLogin()
                            "يرجى تسجيل الدخول أولاً."
                        }
                        is GateResult.SessionInvalid -> g.reason
                        is GateResult.Authorized -> null
                    }
                }
                is OrchestrationResult.Error -> statusMessage = res.message
            }
            isLoading = false
        }
    }

    fun handleMediaSelected(item: InstantMediaItem) {
        navigateTo(InstantWatchRoute.Details(item))
    }

    fun handleAddonItemSelected(addonItem: AddonCatalogItem) {
        scope.launch {
            isLoading = true
            statusMessage = "جارٍ جلب تفاصيل ${addonItem.title}..."
            val isLiveChannel = addonItem.type.equals("tv", ignoreCase = true) ||
                addonItem.type.equals("channel", ignoreCase = true)

            if (!isLiveChannel) {
                val resolved = sessionManager.tmdbRepository.resolveAddonItemToTmdb(
                    rawId = addonItem.id,
                    rawType = addonItem.type,
                    title = addonItem.title,
                    releaseYear = addonItem.releaseYear,
                )
                if (resolved != null) {
                    isLoading = false
                    statusMessage = null
                    handleMediaSelected(
                        resolved.copy(
                            addonId = addonItem.addonId,
                            addonType = addonItem.type,
                            addonItemId = addonItem.id,
                        ),
                    )
                    return@launch
                }
            }

            // Step 2: Fetch addon /meta/ (works for movies, series, YouTube videos/channels, and IPTV)
            val addonMeta = sessionManager.addonCacheRepository.getAddonMetaCached(
                addonId = addonItem.addonId,
                type = addonItem.type,
                itemId = addonItem.id,
            )
            if (addonMeta != null && !isLiveChannel) {
                val metaResolved = sessionManager.tmdbRepository.resolveAddonItemToTmdb(
                    rawId = addonMeta.imdbId ?: addonMeta.id,
                    rawType = addonMeta.type,
                    title = addonMeta.name.ifBlank { addonItem.title },
                    releaseYear = addonMeta.releaseYear ?: addonItem.releaseYear,
                )
                if (metaResolved != null) {
                    isLoading = false
                    statusMessage = null
                    handleMediaSelected(
                        metaResolved.copy(
                            addonId = addonItem.addonId,
                            addonType = addonMeta.type.ifBlank { addonItem.type },
                            addonItemId = addonMeta.id.ifBlank { addonItem.id },
                            addonEpisodes = addonMeta.episodes,
                        ),
                    )
                    return@launch
                }
            }

            // Step 3: Open unified detail screen for non-TMDB items (YouTube, IPTV, custom addon series/movies)
            val addonEpisodes = addonMeta?.episodes.orEmpty()
            val groupedSeasons = addonEpisodes
                .groupBy { it.season }
                .toSortedMap()
                .map { (seasonNum, eps) ->
                    InstantSeasonSummary(
                        seasonNumber = seasonNum,
                        name = "الموسم $seasonNum",
                        episodeCount = eps.size,
                    )
                }
            val hasSeriesStructure = groupedSeasons.isNotEmpty() ||
                addonItem.type.equals("series", ignoreCase = true)

            val detailItem = InstantMediaItem(
                tmdbId = -(addonItem.id.hashCode() and 0x7FFFFFFF).coerceAtLeast(1),
                mediaType = if (hasSeriesStructure) InstantMediaType.TV else InstantMediaType.MOVIE,
                title = addonMeta?.name?.takeIf { it.isNotBlank() } ?: addonItem.title,
                originalTitle = addonMeta?.name?.takeIf { it.isNotBlank() } ?: addonItem.title,
                releaseYear = (addonMeta?.releaseYear ?: addonItem.releaseYear)?.toIntOrNull(),
                posterUrl = addonMeta?.posterUrl?.takeIf { it.isNotBlank() } ?: addonItem.posterUrl,
                overview = addonMeta?.description.orEmpty(),
                imdbId = addonMeta?.imdbId?.takeIf { it.startsWith("tt") }
                    ?: addonItem.id.takeIf { it.startsWith("tt") },
                seasons = groupedSeasons,
                rating = addonItem.rating,
                addonId = addonItem.addonId,
                addonType = addonMeta?.type?.takeIf { it.isNotBlank() } ?: addonItem.type,
                addonItemId = addonMeta?.id?.takeIf { it.isNotBlank() } ?: addonItem.id,
                addonEpisodes = addonEpisodes,
            )
            isLoading = false
            statusMessage = null
            handleMediaSelected(detailItem)
        }
    }

    fun performSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: inputText).trim()
        scope.launch {
            isLoading = true
            statusMessage = null
            val peopleDef = async { sessionManager.tmdbRepository.searchPeople(q) }
            val addonDef = async { sessionManager.torrentBridge.searchAddonCatalogs(q) }
            val res = sessionManager.inputResolver.resolve(q)
            val people = peopleDef.await()
            val addonItems = addonDef.await()
            when (res) {
                is InputResolutionResult.SingleMatch -> {
                    if (people.isNotEmpty() || addonItems.isNotEmpty()) {
                        navigateTo(InstantWatchRoute.SearchResults(q, listOf(res.item), people, addonItems))
                    } else {
                        handleMediaSelected(res.item)
                    }
                }
                is InputResolutionResult.MultipleMatches -> navigateTo(InstantWatchRoute.SearchResults(q, res.items, people, addonItems))
                InputResolutionResult.NoResults -> {
                    if (people.isNotEmpty() || addonItems.isNotEmpty()) {
                        navigateTo(InstantWatchRoute.SearchResults(q, emptyList(), people, addonItems))
                    } else {
                        statusMessage = "لم يتم العثور على نتائج مطابقة."
                    }
                }
                is InputResolutionResult.InvalidInput -> statusMessage = res.message
                is InputResolutionResult.Denied -> {
                    statusMessage = when (val g = res.gate) {
                        GateResult.Unauthenticated -> {
                            onRequireLogin()
                            "يرجى تسجيل الدخول أولاً."
                        }
                        GateResult.ServiceDisabled -> "الخدمة معطلة من الإعدادات."
                        is GateResult.SessionInvalid -> g.reason
                        is GateResult.Authorized -> null
                    }
                }
            }
            isLoading = false
        }
    }

    val currentSession = activeSession
    if (currentSession != null) {
        InstantPlayerScreen(
            session = currentSession,
            sessionManager = sessionManager,
            onProgressUpdate = { pos, dur ->
                scope.launch {
                    sessionManager.orchestrator.saveProgress(
                        item = currentSession.item,
                        seasonNumber = currentSession.seasonNumber,
                        episodeNumber = currentSession.episodeNumber,
                        positionMs = pos,
                        durationMs = dur,
                    )
                }
            },
            onClose = { sessionManager.endSession() },
            modifier = modifier,
        )
        return
    }

    when (val r = route) {
        is InstantWatchRoute.SearchResults -> {
            Column(modifier = modifier.fillMaxSize().background(Palette.CinematicBg)) {
                com.saydlawy.sahab.ui.components.SahabTopBar(
                    current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
                    onBack = { navigateBack() },
                )
                SearchResultsScreen(
                    query = r.query,
                    results = r.items,
                    people = r.people,
                    onSelect = { handleMediaSelected(it) },
                    onSelectPerson = { pid, pname ->
                        navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Person(pid, pname)))
                    },
                    addonResults = r.addonResults,
                    onSelectAddonItem = { handleAddonItemSelected(it) },
                    onBack = { navigateBack() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            return
        }
        is InstantWatchRoute.Details -> {
            fun loadTorrentSources(
                item: InstantMediaItem,
                season: Int?,
                episode: Int?,
                forceRefresh: Boolean = false,
            ) {
                val cacheKey = "${item.contentKey}:${season ?: 0}:${episode ?: 0}"
                torrentTarget = Triple(item, season, episode)
                torrentError = null
                resolvingTorrentId = null
                if (!forceRefresh) {
                    val cached = torrentCache[cacheKey]
                    if (!cached.isNullOrEmpty()) {
                        torrentStreams = cached
                        isTorrentLoading = false
                        return
                    }
                }
                torrentStreams = emptyList()
                if (!sessionManager.torrentBridge.isEnabledAndReady()) {
                    isTorrentLoading = false
                    torrentError = "يرجى إضافة رابط Stremio Manifest واحد على الأقل من إعدادات المشاهدة الفورية."
                    return
                }
                isTorrentLoading = true
                scope.launch {
                    val directList = if (!item.addonId.isNullOrBlank() && !item.addonItemId.isNullOrBlank()) {
                        val primaryType = item.addonType?.takeIf { it.isNotBlank() }
                            ?: if (item.mediaType == InstantMediaType.TV) "series" else "movie"
                        val epTargetId = if (season != null && episode != null) {
                            item.addonEpisodes.firstOrNull { it.season == season && it.episode == episode }?.id
                        } else null
                        val firstId = epTargetId ?: item.addonItemId
                        var found = sessionManager.torrentBridge.fetchDirectAddonStreams(
                            addonId = item.addonId,
                            type = primaryType,
                            itemId = firstId,
                        )
                        if (found.isEmpty() && season != null && episode != null) {
                            val fallbackEpId = item.addonEpisodes.firstOrNull()?.id
                            if (!fallbackEpId.isNullOrBlank() && fallbackEpId != firstId) {
                                found = sessionManager.torrentBridge.fetchDirectAddonStreams(
                                    addonId = item.addonId,
                                    type = primaryType,
                                    itemId = fallbackEpId,
                                )
                            }
                        }
                        if (found.isEmpty() && season != null && episode != null && !item.addonItemId.contains(":")) {
                            found = sessionManager.torrentBridge.fetchDirectAddonStreams(
                                addonId = item.addonId,
                                type = primaryType,
                                itemId = "${item.addonItemId}:$season:$episode",
                            )
                        }
                        if (found.isEmpty() && !primaryType.equals("movie", ignoreCase = true)) {
                            found = sessionManager.torrentBridge.fetchDirectAddonStreams(
                                addonId = item.addonId,
                                type = "movie",
                                itemId = item.addonItemId,
                            )
                        }
                        found
                    } else {
                        emptyList()
                    }
                    val imdbId = item.imdbId?.takeIf { it.isNotBlank() }
                        ?: if (item.tmdbId > 0) sessionManager.imdbResolver.fetchImdbId(item.tmdbId, item.mediaType) else null
                    val searchTitle = item.originalTitle.ifBlank { item.title }
                    val allAddonsList = if (item.tmdbId > 0 || !imdbId.isNullOrBlank()) {
                        sessionManager.torrentBridge.fetchStreams(
                            imdbId = imdbId.orEmpty(),
                            isSeries = item.mediaType == InstantMediaType.TV,
                            season = season,
                            episode = episode,
                            tmdbId = item.tmdbId,
                            searchTitle = searchTitle,
                        )
                    } else {
                        emptyList()
                    }
                    val list = (directList + allAddonsList).distinctBy { c ->
                        c.directUrl ?: c.externalUrl ?: c.infoHash ?: c.id
                    }
                    if (list.isNotEmpty()) {
                        torrentCache[cacheKey] = list
                    }
                    torrentStreams = list
                    isTorrentLoading = false
                    if (list.isEmpty()) {
                        torrentError = "لم ترجع الإضافات أي مصادر لهذا العمل."
                    }
                }
            }

            var driveStreams by remember(r.item.contentKey) {
                mutableStateOf<List<DriveStreamCandidate>>(emptyList())
            }
            var showDrivePicker by remember(r.item.contentKey) { mutableStateOf(false) }
            var drivePickerQuery by remember(r.item.contentKey) { mutableStateOf("") }
            var drivePickerResults by remember(r.item.contentKey) {
                mutableStateOf<List<DriveStreamCandidate>>(emptyList())
            }
            LaunchedEffect(showDrivePicker, drivePickerQuery) {
                if (showDrivePicker) {
                    drivePickerResults = sessionManager.googleDriveRepository.searchIndexedFiles(drivePickerQuery)
                }
            }

            fun openUnifiedSources(
                item: InstantMediaItem,
                season: Int?,
                episode: Int?,
            ) {
                scope.launch {
                    val extras = listOf(r.item.title, r.item.originalTitle)
                    var found = sessionManager.googleDriveRepository.findStreamsFor(
                        item, season, episode, extraTitles = extras
                    )
                    if (found.isEmpty()) {
                        val enTitle = sessionManager.tmdbRepository.getEnglishTitle(item.tmdbId, item.mediaType)
                        if (!enTitle.isNullOrBlank()) {
                            found = sessionManager.googleDriveRepository.findStreamsFor(
                                item, season, episode, extraTitles = extras + enTitle
                            )
                        }
                    }
                    driveStreams = found
                }
                loadTorrentSources(item, season, episode)
            }

            val activeTarget = torrentTarget?.takeIf { it.first.contentKey == r.item.contentKey }
            val inlineHeader = if (activeTarget != null) {
                val (_, tSeason, tEp) = activeTarget
                if (tSeason != null && tEp != null) "م$tSeason ح$tEp" else r.item.title
            } else {
                r.item.title
            }

            Column(modifier = modifier.fillMaxSize().background(Palette.CinematicBg)) {
                com.saydlawy.sahab.ui.components.SahabTopBar(
                    current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
                    onBack = { navigateBack() },
                )
                InstantMediaDetailScreen(
                initialItem = r.item,
                tmdbRepository = sessionManager.tmdbRepository,
                onPlayMovie = { openUnifiedSources(it, it.episodeSeason, it.episodeNumber) },
                onPlayEpisode = { series, season, ep ->
                    torrentTarget = null
                    torrentError = null
                    navigateTo(
                        InstantWatchRoute.Details(
                            series.copy(
                                title = "${series.title} — م$season ح$ep",
                                episodeSeason = season,
                                episodeNumber = ep,
                            ),
                        ),
                    )
                },
                onSelectSimilar = {
                    torrentTarget = null
                    torrentError = null
                    navigateTo(InstantWatchRoute.Details(it))
                },
                onSelectPerson = { pid, pname ->
                    navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Person(pid, pname)))
                },
                onSelectGenre = { gid, gname ->
                    val matched = TmdbCatalog.featuredGenres.firstOrNull { it.movieGenreId == gid || it.tvGenreId == gid }
                        ?: InstantGenreTile("g_$gid", gname, gid, gid, 0xFF2563EB)
                    navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Genre(matched)))
                },
                onBrowseTorrentSources = if (torrentSettings.enabled) {
                    { item, season, ep -> loadTorrentSources(item, season, ep) }
                } else null,
                showInlineTorrentSources = activeTarget != null,
                torrentHeaderLabel = inlineHeader,
                driveStreams = driveStreams,
                onOpenDriveLibrary = { showDrivePicker = true },
                onSelectDriveStream = { drv ->
                    val target = activeTarget ?: return@InstantMediaDetailScreen
                    val (tItem, tSeason, tEp) = target
                    scope.launch {
                        val resumePos = sessionManager.orchestrator.getResumePositionMs(tItem.contentKey, tSeason, tEp)
                        sessionManager.startSession(
                            ActivePlaybackSession(
                                item = tItem,
                                seasonNumber = tSeason,
                                episodeNumber = tEp,
                                source = ResolvedPlaybackSource.NativeMedia3(streamUrl = drv.streamUrl),
                                resumePositionMs = resumePos,
                                releaseHint = drv.fileName,
                            )
                        )
                    }
                },
                torrentStreams = torrentStreams,
                isTorrentLoading = isTorrentLoading,
                resolvingTorrentId = resolvingTorrentId,
                torrentError = torrentError,
                onSelectTorrentStream = { candidate ->
                    val extUrl = candidate.externalUrl
                    val isYouTubeExt = !extUrl.isNullOrBlank() && (
                        extUrl.contains("youtube.com/", ignoreCase = true) ||
                            extUrl.contains("youtu.be/", ignoreCase = true)
                    )
                    if (candidate.isExternalOnly && !isYouTubeExt) {
                        if (!extUrl.isNullOrBlank()) {
                            runCatching { uriHandler.openUri(extUrl) }
                                .onFailure { torrentError = "تعذّر فتح الرابط الخارجي" }
                        }
                        return@InstantMediaDetailScreen
                    }
                    val target = activeTarget ?: return@InstantMediaDetailScreen
                    val (tItem, tSeason, tEp) = target
                    resolvingTorrentId = candidate.id
                    torrentError = null
                    scope.launch {
                        when (val res = sessionManager.torrentBridge.resolveForPlayback(candidate)) {
                            is TorrentResolutionResult.Ready -> {
                                resolvingTorrentId = null
                                val resumePos = sessionManager.orchestrator.getResumePositionMs(tItem.contentKey, tSeason, tEp)
                                sessionManager.startSession(
                                    ActivePlaybackSession(
                                        item = tItem,
                                        seasonNumber = tSeason,
                                        episodeNumber = tEp,
                                        source = ResolvedPlaybackSource.NativeMedia3(streamUrl = res.streamUrl, audioUrl = res.audioUrl),
                                        resumePositionMs = resumePos,
                                        headers = res.headers,
                                        torrServerHashToCleanup = res.torrServerHashToCleanup,
                                        releaseHint = candidate.rawTitle,
                                    ),
                                )
                            }
                            is TorrentResolutionResult.Error -> {
                                resolvingTorrentId = null
                                torrentError = res.message
                            }
                        }
                    }
                },
                onRetryTorrentSources = {
                    val target = activeTarget ?: return@InstantMediaDetailScreen
                    loadTorrentSources(target.first, target.second, target.third, forceRefresh = true)
                },
                onAddToWatchlistClick = { watchlistDialogItem = r.item },
                onBack = {
                    torrentTarget = null
                    torrentError = null
                    resolvingTorrentId = null
                    navigateBack()
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            }
            if (showDrivePicker) {
                AlertDialog(
                    onDismissRequest = { showDrivePicker = false },
                    containerColor = Palette.CinematicBg,
                    title = { Text("مكتبة Google Drive", color = Palette.Text, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = drivePickerQuery,
                                onValueChange = { drivePickerQuery = it },
                                singleLine = true,
                                placeholder = { Text("ابحث باسم الفيلم أو المجلد...", color = Palette.TextDim) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (drivePickerResults.isEmpty()) {
                                Text("لا توجد ملفات مطابقة في الفهرس.", color = Palette.TextDim, fontSize = 13.sp)
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(drivePickerResults, key = { it.fileId }) { drv ->
                                        Surface(
                                            onClick = {
                                                showDrivePicker = false
                                                val target = activeTarget ?: Triple(r.item, null, null)
                                                val (tItem, tSeason, tEp) = target
                                                scope.launch {
                                                    val resumePos = sessionManager.orchestrator.getResumePositionMs(tItem.contentKey, tSeason, tEp)
                                                    sessionManager.startSession(
                                                        ActivePlaybackSession(
                                                            item = tItem,
                                                            seasonNumber = tSeason,
                                                            episodeNumber = tEp,
                                                            source = ResolvedPlaybackSource.NativeMedia3(streamUrl = drv.streamUrl),
                                                            resumePositionMs = resumePos,
                                                            releaseHint = drv.fileName,
                                                        )
                                                    )
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = Palette.Glass,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(Modifier.padding(10.dp)) {
                                                Text(drv.fileName, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                                if (drv.qualityLabel.isNotBlank()) {
                                                    Text(drv.qualityLabel, color = Palette.TextDim, fontSize = 11.sp, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showDrivePicker = false }) {
                            Text("إغلاق", color = Palette.Text)
                        }
                    },
                )
            }
            return
        }
        is InstantWatchRoute.Browse -> {
            Column(modifier = modifier.fillMaxSize().background(Palette.CinematicBg)) {
                com.saydlawy.sahab.ui.components.SahabTopBar(
                    current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
                    onBack = { navigateBack() },
                )
                InstantBrowseScreen(
                    target = r.target,
                    tmdbRepository = sessionManager.tmdbRepository,
                    onSelectItem = { navigateTo(InstantWatchRoute.Details(it))},
                    onBack = { navigateBack() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            return
        }
        is InstantWatchRoute.AddonCategories -> {
            Column(modifier = modifier.fillMaxSize().background(Palette.CinematicBg)) {
                com.saydlawy.sahab.ui.components.SahabTopBar(
                    current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
                    onBack = { navigateBack() },
                )
                InstantAddonCategoriesScreen(
                    addonName = r.addonName,
                    rows = r.rows,
                    onSelectItem = { handleAddonItemSelected(it) },
                    onSeeMoreCategory = { row -> navigateTo(InstantWatchRoute.AddonCategoryGrid(row)) },
                    onBack = { navigateBack() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            return
        }
        is InstantWatchRoute.AddonCategoryGrid -> {
            Column(modifier = modifier.fillMaxSize().background(Palette.CinematicBg)) {
                com.saydlawy.sahab.ui.components.SahabTopBar(
                    current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
                    onBack = { navigateBack() },
                )
                InstantAddonCategoryGridScreen(
                    row = r.row,
                    onSelectItem = { handleAddonItemSelected(it) },
                    onLoadMorePage = { skip ->
                        sessionManager.torrentBridge.fetchCatalogPage(
                            addonId = r.row.addonId,
                            catalogType = r.row.type,
                            catalogId = r.row.catalogId,
                            genre = null,
                            skip = skip,
                        )
                    },
                    onBack = { navigateBack() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            return
        }
        InstantWatchRoute.Home -> Unit
    }

    val horizontalPad = if (isTv) 28.dp else if (isLandscape) 18.dp else 14.dp
    val cardWidth = if (isTv) 156.dp else if (isLandscape) 128.dp else 134.dp
    val cardImageHeight = if (isTv) 216.dp else if (isLandscape) 168.dp else 186.dp

    val useTopTabBar = isTv || isLandscape
    val handleSelectTab: (String) -> Unit = { tab ->
        activeTab = tab
        when (tab) {
            "home" -> isDiscoverMode = false
            "discover" -> isDiscoverMode = true
            else -> Unit
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg),
    ) {
        com.saydlawy.sahab.ui.components.SahabTopBar(
            current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
            onBack = onBack,
        )
        if (useTopTabBar) {
            Spacer(modifier = Modifier.height(6.dp))
            InstantSubTabBar(
                activeTab = activeTab,
                onSelectTab = handleSelectTab,
                isTv = isTv,
                horizontalPad = horizontalPad,
                isBottomBar = false,
            )
        }
        when (activeTab) {
            "addons" -> {
                InstantAddonsManagerScreen(
                    sessionManager = sessionManager,
                    horizontalPad = horizontalPad,
                    onAddonsChanged = {
                        scope.launch {
                            if (torrentSettings.enabled && torrentSettings.hasConfiguredAddons) {
                                addonCatalogRows = sessionManager.addonCacheRepository.refreshCatalogRows(forceRefresh = true)
                            } else {
                                addonCatalogRows = emptyList()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            "settings" -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = horizontalPad),
                ) {
                    item(key = "iw_settings_panel") {
                        InstantWatchSettingsPanel(sessionManager = sessionManager)
                    }
                }
            }
            "library" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "lib_watchlists") {
                        CustomWatchlistsCarouselSection(
                            watchlists = customWatchlists,
                            horizontalPad = horizontalPad,
                            onCreateClick = { showCreateWatchlistDialog = true },
                            onOpenWatchlist = { wl ->
                                if (wl.kind == InstantCustomWatchlist.KIND_ACTOR && wl.personId != null) {
                                    navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Person(wl.personId, wl.name)))
                                } else {
                                    navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.CustomList(wl)))
                                }
                            },
                            onDeleteWatchlist = { id -> sessionManager.preferences.deleteCustomWatchlist(id) },
                        )
                    }
                    item(key = "lib_recent_header") {
                        Text(
                            text = "إكمال المشاهدة وآخر المشاهدات",
                            color = Palette.Text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = horizontalPad),
                        )
                    }
                    if (recentHistory.isEmpty()) {
                        item(key = "lib_recent_empty") {
                            Text(
                                text = "لا توجد عناصر محفوظة في سجل المشاهدة بعد.",
                                color = Palette.TextDim,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = horizontalPad),
                            )
                        }
                    } else {
                        val libCols = if (isTv) 4 else 2
                        val libRows = recentHistory.chunked(libCols)
                        items(libRows, key = { row -> "lib_row_${row.first().contentKey}" }) { rowEntries ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = horizontalPad),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowEntries.forEach { entry ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        RecentWatchCard(
                                            entry = entry,
                                            onClick = {
                                                val type = if (entry.mediaType == "tv") InstantMediaType.TV else InstantMediaType.MOVIE
                                                handleMediaSelected(
                                                    InstantMediaItem(
                                                        tmdbId = entry.tmdbId,
                                                        mediaType = type,
                                                        title = entry.title,
                                                        originalTitle = entry.originalTitle ?: entry.title,
                                                        releaseYear = entry.releaseYear,
                                                        posterUrl = entry.posterUrl,
                                                        imdbId = entry.imdbId,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                }
                                repeat(libCols - rowEntries.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
            else -> {
        LazyColumn(
            state = homeListState,
            modifier = Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "instant_watch_top_bar") {
                InstantStremioHeader(
                    inputText = inputText,
                    onInputChange = { inputText = it; statusMessage = null },
                    onSearch = { performSearch() },
                    onPasteAndSearch = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            inputText = pasted
                            performSearch(pasted)
                        }
                    },
                    onRefresh = {
                        scope.launch {
                            isFeedLoading = true
                            discoverFeed = sessionManager.tmdbRepository.loadDiscoverFeed(forceRefresh = true)
                            if (torrentSettings.enabled && torrentSettings.hasConfiguredAddons) {
                                addonCatalogRows = sessionManager.torrentBridge.fetchCatalogRows(forceRefresh = true)
                            }
                            isFeedLoading = false
                        }
                    },
                    onBack = onBack,
                    isLoading = isLoading,
                    statusMessage = statusMessage,
                    isDiscoverMode = isDiscoverMode,
                    onSelectHome = { isDiscoverMode = false },
                    selectedType = selectedType,
                    onTypeSelected = {
                        selectedType = it
                        isDiscoverMode = true
                    },
                    catalogOptions = catalogOptions,
                    selectedCatalog = selectedCatalog,
                    onCatalogSelected = {
                        selectedCatalogId = it.id
                        selectedGenre = StremioGenreOption(null, "الافتراضي")
                        isDiscoverMode = true
                    },
                    genreOptions = activeGenreOptions,
                    selectedGenre = selectedGenre,
                    onGenreSelected = {
                        selectedGenre = it
                        isDiscoverMode = true
                    },
                    isTv = isTv,
                    horizontalPad = horizontalPad,
                )
            }
            if (isLoading || isFeedLoading || isPlaysLoading || addonDiscoverLoading) {
                item(key = "instant_watch_loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            color = Palette.FocusCyan,
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                        )
                        if (isLoading) {
                            Text(
                                text = statusMessage ?: "جارٍ البحث في TMDB والإضافات...",
                                color = Palette.Text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            if (!isDiscoverMode) {
                    if (recentHistory.isNotEmpty()) {
                        item {
                            SectionHeader(title = "آخر المشاهدات", horizontalPad = horizontalPad)
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(recentHistory, key = { it.contentKey }) { entry ->
                                    RecentWatchCard(
                                        entry = entry,
                                        onClick = {
                                            val type = if (entry.mediaType == "tv") InstantMediaType.TV else InstantMediaType.MOVIE
                                            val item = InstantMediaItem(
                                                tmdbId = entry.tmdbId,
                                                mediaType = type,
                                                title = entry.title,
                                                originalTitle = entry.originalTitle ?: entry.title,
                                                releaseYear = entry.releaseYear,
                                                posterUrl = entry.posterUrl,
                                                imdbId = entry.imdbId,
                                            )
                                            handleMediaSelected(item)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (discoverFeed.latestMovies.isNotEmpty()) {
                        item {
                            BackdropMediaCarouselSection(
                                title = "أحدث الأفلام",
                                subtitle = "أحدث الإصدارات المعروضة حالياً",
                                items = discoverFeed.latestMovies,
                                horizontalPad = horizontalPad,
                                isTv = isTv,
                                onSelect = ::handleMediaSelected,
                                onFocusItem = { focusedItem = it },
                            )
                        }
                    }
                    if (discoverFeed.trendingAll.isNotEmpty()) {
                        item {
                            TopTenDetailedCarouselSection(
                                title = "أفضل 10 أعمال هذا الأسبوع",
                                subtitle = "الأكثر بحثاً ومشاهدة عالمياً",
                                items = discoverFeed.trendingAll,
                                horizontalPad = horizontalPad,
                                isTv = isTv,
                                onSelect = ::handleMediaSelected,
                                onFocusItem = { focusedItem = it },
                            )
                        }
                    }
                    if (discoverFeed.topRatedMovies.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                "روائع السينما",
                                discoverFeed.topRatedMovies,
                                horizontalPad,
                                cardWidth,
                                cardImageHeight,
                                ::handleMediaSelected,
                                { focusedItem = it },
                                subtitle = "الأعلى تقييماً في تاريخ TMDB",
                            )
                        }
                    }
                    if (discoverFeed.trendingToday.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                "الأكثر رواجاً اليوم",
                                discoverFeed.trendingToday,
                                horizontalPad,
                                cardWidth,
                                cardImageHeight,
                                ::handleMediaSelected,
                                { focusedItem = it },
                                subtitle = "الأكثر تداولاً خلال آخر 24 ساعة",
                            )
                        }
                    }
                    if (discoverFeed.arabicContent.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                "أفلام عربية حديثة",
                                discoverFeed.arabicContent,
                                horizontalPad,
                                cardWidth,
                                cardImageHeight,
                                ::handleMediaSelected,
                                { focusedItem = it },
                                subtitle = "أحدث الإصدارات العربية على TMDB",
                            )
                        }
                    }
                    item {
                        CollectionsCarouselSection(
                            collections = TmdbCatalog.featuredCollections,
                            horizontalPad = horizontalPad,
                            onSelect = { col -> navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Collection(col))) },
                        )
                    }
                    item {
                        CustomWatchlistsCarouselSection(
                            watchlists = customWatchlists,
                            horizontalPad = horizontalPad,
                            onCreateClick = { showCreateWatchlistDialog = true },
                            onOpenWatchlist = { wl ->
                                if (wl.kind == InstantCustomWatchlist.KIND_ACTOR && wl.personId != null) {
                                    navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Person(wl.personId, wl.name)))
                                } else {
                                    navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.CustomList(wl)))
                                }
                            },
                            onDeleteWatchlist = { id -> sessionManager.preferences.deleteCustomWatchlist(id) },
                        )
                    }
                    item {
                        RegionsCarouselSection(
                            regions = TmdbCatalog.featuredRegions,
                            horizontalPad = horizontalPad,
                            onSelect = { reg -> navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Region(reg))) },
                        )
                    }
                    item {
                        GenresCarouselSection(
                            genres = TmdbCatalog.featuredGenres,
                            horizontalPad = horizontalPad,
                            onSelect = { gen -> navigateTo(InstantWatchRoute.Browse(InstantBrowseTarget.Genre(gen))) },
                        )
                    }

                    if (discoverFeed.latestTv.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                "أحدث المسلسلات",
                                discoverFeed.latestTv,
                                horizontalPad,
                                cardWidth,
                                cardImageHeight,
                                ::handleMediaSelected,
                                { focusedItem = it },
                                subtitle = "حلقات ومواسم تُعرض هذا الأسبوع",
                            )
                        }
                    }
                    val trendingTv = discoverFeed.trendingAll.filter { it.mediaType == InstantMediaType.TV }
                    if (trendingTv.isNotEmpty()) {
                        item {
                            TopTenDetailedCarouselSection(
                                title = "مسلسلات رائجة هذا الأسبوع",
                                subtitle = "الأكثر مشاهدة عالمياً",
                                items = trendingTv,
                                horizontalPad = horizontalPad,
                                isTv = isTv,
                                onSelect = ::handleMediaSelected,
                                onFocusItem = { focusedItem = it },
                            )
                        }
                    }
                    if (discoverFeed.topRatedTv.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                "روائع المسلسلات",
                                discoverFeed.topRatedTv,
                                horizontalPad,
                                cardWidth,
                                cardImageHeight,
                                ::handleMediaSelected,
                                { focusedItem = it },
                                subtitle = "الأعلى تقييماً في تاريخ TMDB",
                            )
                        }
                    }
                    if (discoverFeed.popularAnime.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                "أشهر مسلسلات الأنمي",
                                discoverFeed.popularAnime,
                                horizontalPad,
                                cardWidth,
                                cardImageHeight,
                                ::handleMediaSelected,
                                { focusedItem = it },
                                subtitle = "الأنمي الياباني الأكثر شعبية",
                            )
                        }
                    }
                    val groupedHomeAddons = addonCatalogRows
                        .filter { it.items.isNotEmpty() }
                        .groupBy { it.addonId.ifBlank { it.addonName.ifBlank { it.id } } }
                        .values
                        .toList()
                    groupedHomeAddons.forEach { groupRows ->
                        val firstRow = groupRows.first()
                        val addonKey = firstRow.addonId.ifBlank { firstRow.addonName.ifBlank { firstRow.id } }
                        val addonLabel = firstRow.addonName.ifBlank { firstRow.title }
                        val mergedItems = groupRows
                            .flatMap { it.items }
                            .distinctBy { "${it.type}_${it.id}" }
                            .take(24)
                        if (mergedItems.isNotEmpty()) {
                            item(key = "home_addon_$addonKey") {
                                AddonHomeSummaryRow(
                                    addonName = addonLabel,
                                    items = mergedItems,
                                    catalogCount = groupRows.size,
                                    horizontalPad = horizontalPad,
                                    onSelectItem = ::handleAddonItemSelected,
                                    onSeeMore = {
                                        navigateTo(
                                            InstantWatchRoute.AddonCategories(
                                                addonId = addonKey,
                                                addonName = addonLabel,
                                                rows = groupRows,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
            } else {
                val gridItems: List<StremioGridItem> = when {
                    selectedCatalog.addonRow != null -> {
                        val source = if (addonDiscoverItems.isNotEmpty() || selectedGenre.id != null) {
                            addonDiscoverItems
                        } else {
                            selectedCatalog.addonRow.items
                        }
                        source.map { StremioGridItem.Addon(it) }
                    }
                    selectedType == StremioTypeFilter.PLAYS -> {
                        playsItems.map { StremioGridItem.Tmdb(it) }
                    }
                    else -> {
                        val base: List<InstantMediaItem> = when (selectedCatalog.id) {
                            "trending" -> (discoverFeed.trendingToday + discoverFeed.trendingAll).distinctBy { it.contentKey }
                            "top_rated" -> (discoverFeed.topRatedMovies + discoverFeed.topRatedTv).distinctBy { it.contentKey }
                            "arabic" -> discoverFeed.arabicContent
                            "anime" -> discoverFeed.popularAnime
                            else -> (discoverFeed.latestMovies + discoverFeed.latestTv).distinctBy { it.contentKey }
                        }
                        base
                            .filter { item ->
                                when (selectedType) {
                                    StremioTypeFilter.MOVIES -> item.mediaType == InstantMediaType.MOVIE
                                    StremioTypeFilter.SERIES -> item.mediaType == InstantMediaType.TV
                                    else -> true
                                }
                            }
                            .filter { item ->
                                val gid = selectedGenre.id
                                gid == null || item.genreIds.contains(gid)
                            }
                            .map { StremioGridItem.Tmdb(it) }
                    }
                }
                if (gridItems.isEmpty() && !isFeedLoading && !isPlaysLoading) {
                    item(key = "discover_empty") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("لا توجد نتائج مطابقة لهذا الفلتر.", color = Palette.TextMuted)
                        }
                    }
                } else {
                    val cols = when {
                        isTv -> 5
                        isLandscape -> 4
                        else -> 3
                    }
                    stremioDiscoverGridItems(
                        items = gridItems,
                        columns = cols,
                        horizontalPad = horizontalPad,
                        onSelectTmdb = ::handleMediaSelected,
                        onSelectAddon = ::handleAddonItemSelected,
                    )
                    val activeAddonRow = selectedCatalog.addonRow
                    if (activeAddonRow != null && addonDiscoverHasMore && !addonDiscoverLoading) {
                        item(key = "addon_discover_load_more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    onClick = {
                                        scope.launch {
                                            addonDiscoverLoading = true
                                            val next = runCatching {
                                                sessionManager.addonCacheRepository.loadDiscoverPage(
                                                    addonId = activeAddonRow.addonId,
                                                    catalogType = activeAddonRow.type,
                                                    catalogId = activeAddonRow.catalogId,
                                                    genre = selectedGenre.id?.let { selectedGenre.label },
                                                    skip = addonDiscoverItems.size,
                                                )
                                            }.getOrDefault(emptyList())
                                            val merged = (addonDiscoverItems + next).distinctBy { it.id }
                                            addonDiscoverHasMore = next.isNotEmpty() && merged.size > addonDiscoverItems.size
                                            addonDiscoverItems = merged
                                            addonDiscoverLoading = false
                                        }
                                    },
                                    color = Palette.CardSurfaceElevated,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, Palette.FocusCyan),
                                ) {
                                    Text(
                                        text = "تحميل المزيد",
                                        color = Palette.FocusCyan,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
            }
        }
        if (!useTopTabBar) {
            InstantSubTabBar(
                activeTab = activeTab,
                onSelectTab = handleSelectTab,
                isTv = false,
                horizontalPad = horizontalPad,
                isBottomBar = true,
            )
        }
    }

    watchlistDialogItem?.let { targetItem ->
        AddToWatchlistDialog(
            item = targetItem,
            watchlists = customWatchlists,
            onToggleItemInWatchlist = { wl, media ->
                val exists = wl.items.any {
                    it.tmdbId == media.tmdbId && it.mediaType == media.mediaType.name
                }
                val updatedItems = if (exists) {
                    wl.items.filterNot {
                        it.tmdbId == media.tmdbId && it.mediaType == media.mediaType.name
                    }
                } else {
                    wl.items + InstantWatchlistEntry(
                        tmdbId = media.tmdbId,
                        mediaType = media.mediaType.name,
                        title = media.title,
                        originalTitle = media.originalTitle,
                        releaseYear = media.releaseYear,
                        posterUrl = media.posterUrl,
                        rating = media.rating,
                    )
                }
                sessionManager.preferences.saveCustomWatchlist(wl.copy(items = updatedItems))
            },
            onCreateWatchlistWithItem = { name, media ->
                val entry = InstantWatchlistEntry(
                    tmdbId = media.tmdbId,
                    mediaType = media.mediaType.name,
                    title = media.title,
                    originalTitle = media.originalTitle,
                    releaseYear = media.releaseYear,
                    posterUrl = media.posterUrl,
                    rating = media.rating,
                )
                sessionManager.preferences.saveCustomWatchlist(
                    InstantCustomWatchlist(
                        id = "wl_${System.currentTimeMillis()}",
                        name = name,
                        kind = InstantCustomWatchlist.KIND_CUSTOM,
                        items = listOf(entry),
                    ),
                )
            },
            onDismiss = { watchlistDialogItem = null },
        )
    }

    if (showCreateWatchlistDialog) {
        CreateWatchlistDialog(
            tmdbRepository = sessionManager.tmdbRepository,
            onDismiss = { showCreateWatchlistDialog = false },
            onCreated = { wl ->
                sessionManager.preferences.saveCustomWatchlist(wl)
                showCreateWatchlistDialog = false
            },
        )
    }
}

@Composable
private fun GateMessageView(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Palette.CardSurfaceElevated, RoundedCornerShape(16.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = body,
                color = Palette.Text,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPrimary,
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Royal),
                ) {
                    Text(primaryLabel, color = Color.White)
                }
                if (secondaryLabel != null && onSecondary != null) {
                    TextButton(onClick = onSecondary) {
                        Text(secondaryLabel, color = Palette.TextDim)
                    }
                }
            }
        }
    }
}

@Composable
private fun InstantSubTabBar(
    activeTab: String,
    onSelectTab: (String) -> Unit,
    isTv: Boolean,
    horizontalPad: Dp,
    isBottomBar: Boolean = false,
) {
    val tabs = listOf(
        "home" to "الرئيسية",
        "discover" to "اكتشف",
        "library" to "المكتبة",
        "addons" to "الإضافات",
        "settings" to "الإعدادات",
    )
    Surface(
        color = if (isBottomBar) Palette.CardSurfaceElevated else Palette.CardSurface,
        shape = if (isBottomBar) RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) else RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Palette.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!isBottomBar) Modifier.padding(horizontal = horizontalPad) else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 12.dp else 8.dp, vertical = if (isTv) 8.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (key, label) ->
                val selected = activeTab == key
                Surface(
                    onClick = { onSelectTab(key) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) Palette.FocusCyan.copy(alpha = 0.22f) else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, Palette.FocusCyan) else null,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = if (isTv) 9.dp else 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Palette.FocusCyan else Palette.TextDim,
                            fontSize = if (isTv) 14.sp else 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
