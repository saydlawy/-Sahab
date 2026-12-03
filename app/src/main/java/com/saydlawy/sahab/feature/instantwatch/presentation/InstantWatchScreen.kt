package com.saydlawy.sahab.feature.instantwatch.presentation

import com.saydlawy.sahab.feature.instantwatch.plugins.JsPluginSearchRequest

import com.saydlawy.sahab.ui.theme.Palette
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.feature.instantwatch.data.InstantDiscoverFeed
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.feature.instantwatch.data.DriveStreamCandidate
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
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
import com.saydlawy.sahab.feature.instantwatch.player.EmbedServerProbeResult
import com.saydlawy.sahab.feature.instantwatch.player.SniffedQualityOption
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private sealed class InstantWatchRoute {
    data object Home : InstantWatchRoute()
    data class SearchResults(val query: String, val items: List<InstantMediaItem>, val people: List<Pair<Int, String>> = emptyList(), val addonResults: List<AddonCatalogItem> = emptyList()) : InstantWatchRoute()
    data class Details(val item: InstantMediaItem) : InstantWatchRoute()
    data class Browse(val target: InstantBrowseTarget) : InstantWatchRoute()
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
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTv = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION ||
        config.screenWidthDp >= 840

    val settings by sessionManager.preferences.settings.collectAsState()
    val customWatchlists by sessionManager.preferences.customWatchlists.collectAsState()
    var showCreateWatchlistDialog by remember { mutableStateOf(false) }
    var watchlistDialogItem by remember { mutableStateOf<InstantMediaItem?>(null) }
    val embedServers by sessionManager.preferences.embedServers.collectAsState()
    val jsPlugins by sessionManager.preferences.jsPlugins.collectAsState()
    var embedProbeResults by remember { mutableStateOf<List<EmbedServerProbeResult>>(emptyList()) }
    var isEmbedProbing by remember { mutableStateOf(false) }
    var embedProbeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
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
            addonCatalogRows = sessionManager.torrentBridge.fetchCatalogRows()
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
            val isLiveChannel = addonItem.type.equals("tv", ignoreCase = true) ||
                addonItem.type.equals("channel", ignoreCase = true)

            if (!isLiveChannel) {
                statusMessage = "جارٍ جلب تفاصيل ${addonItem.title}..."
                val resolved = sessionManager.tmdbRepository.resolveAddonItemToTmdb(
                    rawId = addonItem.id,
                    rawType = addonItem.type,
                    title = addonItem.title,
                    releaseYear = addonItem.releaseYear,
                )
                if (resolved != null) {
                    isLoading = false
                    statusMessage = null
                    handleMediaSelected(resolved)
                    return@launch
                }
            }

            // Step 2: Try addon /meta/ endpoint (may provide IMDb ID, cleaner title, or episode IDs for series)
            var streamTargetId = addonItem.id
            var streamTargetType = addonItem.type
            if (!isLiveChannel) {
                val addonMeta = sessionManager.torrentBridge.fetchAddonMeta(
                    addonId = addonItem.addonId,
                    type = addonItem.type,
                    itemId = addonItem.id,
                )
                if (addonMeta != null) {
                    val metaResolved = sessionManager.tmdbRepository.resolveAddonItemToTmdb(
                        rawId = addonMeta.imdbId ?: addonMeta.id,
                        rawType = addonMeta.type,
                        title = addonMeta.name.ifBlank { addonItem.title },
                        releaseYear = addonMeta.releaseYear ?: addonItem.releaseYear,
                    )
                    if (metaResolved != null) {
                        isLoading = false
                        statusMessage = null
                        handleMediaSelected(metaResolved)
                        return@launch
                    }
                    // For series without TMDB match, Stremio addons serve streams under episode video.id
                    val firstEp = addonMeta.episodes.firstOrNull()
                    if (firstEp != null) {
                        streamTargetId = firstEp.id
                        streamTargetType = addonMeta.type
                    }
                }
            }

            // Step 3: Direct playback fallback from the addon itself (for Live TV or non-TMDB items)
            statusMessage = "جارٍ جلب البث المباشر لـ ${addonItem.title}..."
            val directStreams = sessionManager.torrentBridge.fetchDirectAddonStreams(
                addonId = addonItem.addonId,
                type = streamTargetType,
                itemId = streamTargetId,
            )
            val best = directStreams.firstOrNull()
            if (best == null) {
                isLoading = false
                statusMessage = "لم ترجع الإضافة رابط بث لـ «${addonItem.title}»."
                return@launch
            }
            when (val res = sessionManager.torrentBridge.resolveForPlayback(best)) {
                is TorrentResolutionResult.Ready -> {
                    isLoading = false
                    statusMessage = null
                    val fallbackItem = InstantMediaItem(
                        tmdbId = -(addonItem.id.hashCode() and 0x7FFFFFFF).coerceAtLeast(1),
                        mediaType = if (addonItem.type.equals("movie", ignoreCase = true)) InstantMediaType.MOVIE else InstantMediaType.TV,
                        title = addonItem.title,
                        originalTitle = addonItem.title,
                        releaseYear = addonItem.releaseYear?.toIntOrNull(),
                        posterUrl = addonItem.posterUrl,
                        imdbId = addonItem.id.takeIf { it.startsWith("tt") },
                        rating = addonItem.rating,
                    )
                    val resumePos = sessionManager.orchestrator.getResumePositionMs(fallbackItem.contentKey, null, null)
                    sessionManager.startSession(
                        ActivePlaybackSession(
                            item = fallbackItem,
                            seasonNumber = null,
                            episodeNumber = null,
                            source = ResolvedPlaybackSource.NativeMedia3(streamUrl = res.streamUrl),
                            resumePositionMs = resumePos,
                            headers = res.headers,
                            torrServerHashToCleanup = res.torrServerHashToCleanup,
                            releaseHint = best.rawTitle,
                        ),
                    )
                }
                is TorrentResolutionResult.Error -> {
                    isLoading = false
                    statusMessage = res.message
                }
            }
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
                    val imdbId = item.imdbId?.takeIf { it.isNotBlank() }
                        ?: sessionManager.imdbResolver.fetchImdbId(item.tmdbId, item.mediaType)
                    val searchTitle = item.originalTitle.ifBlank { item.title }
                    val list = sessionManager.torrentBridge.fetchStreams(
                        imdbId = imdbId.orEmpty(),
                        isSeries = item.mediaType == InstantMediaType.TV,
                        season = season,
                        episode = episode,
                        tmdbId = item.tmdbId,
                        searchTitle = searchTitle,
                    )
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

            fun loadEmbedSources(
                item: InstantMediaItem,
                season: Int?,
                episode: Int?,
            ) {
                embedProbeJob?.cancel()
                val enabledServers = embedServers.filter { it.enabled }
                val enabledPlugins = jsPlugins.filter { it.enabled && it.normalizedBaseUrl().isNotBlank() }
                if (enabledServers.isEmpty() && enabledPlugins.isEmpty()) {
                    embedProbeResults = emptyList()
                    isEmbedProbing = false
                    return
                }
                isEmbedProbing = true
                embedProbeJob = scope.launch {
                    val resolvedImdbId = item.imdbId?.takeIf { it.isNotBlank() }
                        ?: sessionManager.imdbResolver.fetchImdbId(item.tmdbId, item.mediaType)
                    val isTvItem = item.mediaType == InstantMediaType.TV
                    val initialList = enabledServers.mapNotNull { srv ->
                        val url = srv.buildUrl(
                            isTv = isTvItem,
                            tmdbId = item.tmdbId,
                            imdbId = resolvedImdbId,
                            seasonNumber = season,
                            episodeNumber = episode,
                            title = item.originalTitle.ifBlank { item.title },
                        ).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        EmbedServerProbeResult(
                            serverId = srv.id,
                            serverName = srv.name,
                            embedUrl = url,
                            isProbing = true,
                            statusNote = "جاري الاصطياد في الخلفية...",
                        )
                    }
                    val pluginPlaceholders = enabledPlugins.map { pl ->
                        EmbedServerProbeResult(
                            serverId = "plugin_${pl.id}",
                            serverName = "🧩 ${pl.name}",
                            embedUrl = "",
                            isProbing = true,
                            statusNote = "جاري البحث عبر الإضافة...",
                        )
                    }
                    embedProbeResults = pluginPlaceholders + initialList
                    if (pluginPlaceholders.isEmpty() && initialList.isEmpty()) {
                        isEmbedProbing = false
                        return@launch
                    }
                    val pluginReq = JsPluginSearchRequest(
                        title = item.title,
                        originalTitle = item.originalTitle.ifBlank { item.title },
                        arabicTitle = item.title,
                        year = item.releaseYear,
                        isTv = isTvItem,
                        season = season,
                        episode = episode,
                        tmdbId = item.tmdbId,
                        imdbId = resolvedImdbId,
                    )
                    enabledPlugins.forEach { pl ->
                        val pid = "plugin_${pl.id}"
                        val exec = sessionManager.jsPluginRuntime.execute(pl, pluginReq)
                        val best = exec.matches.firstOrNull()
                        if (best == null || best.watchUrl.isBlank()) {
                            embedProbeResults = embedProbeResults.map {
                                if (it.serverId == pid) {
                                    it.copy(
                                        isProbing = false,
                                        statusNote = exec.error ?: "لم يتم العثور على رابط مطابق",
                                    )
                                } else it
                            }
                        } else {
                            embedProbeResults = embedProbeResults.map {
                                if (it.serverId == pid) {
                                    it.copy(
                                        embedUrl = best.watchUrl,
                                        statusNote = "جاري الاصطياد في الخلفية...",
                                    )
                                } else it
                            }
                            val tempSrv = com.saydlawy.sahab.feature.instantwatch.local.CustomEmbedServer(
                                id = pid,
                                name = "🧩 ${pl.name}",
                                movieUrlTemplate = best.watchUrl,
                            )
                            val probed = sessionManager.backgroundEmbedSniffer.probeServer(
                                server = tempSrv,
                                embedUrl = best.watchUrl,
                            )
                            embedProbeResults = embedProbeResults.map {
                                if (it.serverId == pid) probed else it
                            }
                        }
                    }
                    val serverMap = enabledServers.associateBy { it.id }
                    initialList.forEach { initial ->
                        val srv = serverMap[initial.serverId] ?: return@forEach
                        val probed = sessionManager.backgroundEmbedSniffer.probeServer(
                            server = srv,
                            embedUrl = initial.embedUrl,
                        )
                        embedProbeResults = embedProbeResults.map {
                            if (it.serverId == probed.serverId) probed else it
                        }
                    }
                    isEmbedProbing = false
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
                loadEmbedSources(item, season, episode)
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
                onPlayMovie = { openUnifiedSources(it, null, null) },
                onPlayEpisode = { series, season, ep -> openUnifiedSources(series, season, ep) },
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
                                        source = ResolvedPlaybackSource.NativeMedia3(streamUrl = res.streamUrl),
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
                embedProbeResults = embedProbeResults,
                isEmbedProbing = isEmbedProbing,
                hasConfiguredEmbedServers = embedServers.any { it.enabled } || jsPlugins.any { it.enabled && it.normalizedBaseUrl().isNotBlank() },
                onSelectEmbedQuality = { quality ->
                    val target = activeTarget ?: Triple(r.item, null, null)
                    scope.launch {
                        val resumePos = sessionManager.orchestrator.getResumePositionMs(
                            target.first.contentKey,
                            target.second,
                            target.third,
                        )
                        sessionManager.startSession(
                            ActivePlaybackSession(
                                item = target.first,
                                seasonNumber = target.second,
                                episodeNumber = target.third,
                                source = ResolvedPlaybackSource.NativeMedia3(streamUrl = quality.streamUrl),
                                resumePositionMs = resumePos,
                                headers = quality.headers,
                            ),
                        )
                    }
                },
                onOpenEmbedWebView = { probed ->
                    val target = activeTarget ?: Triple(r.item, null, null)
                    scope.launch {
                        val resumePos = sessionManager.orchestrator.getResumePositionMs(
                            target.first.contentKey,
                            target.second,
                            target.third,
                        )
                        sessionManager.startSession(
                            ActivePlaybackSession(
                                item = target.first,
                                seasonNumber = target.second,
                                episodeNumber = target.third,
                                source = ResolvedPlaybackSource.IsolatedEmbed(
                                    embedUrl = probed.embedUrl,
                                ),
                                resumePositionMs = resumePos,
                            ),
                        )
                    }
                },
                onRetryEmbedSources = {
                    val target = activeTarget ?: Triple(r.item, null, null)
                    loadEmbedSources(target.first, target.second, target.third)
                },
                onAddToWatchlistClick = { watchlistDialogItem = r.item },
                onBack = {
                    embedProbeJob?.cancel()
                    embedProbeResults = emptyList()
                    isEmbedProbing = false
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
        InstantWatchRoute.Home -> Unit
    }

    val horizontalPad = if (isTv) 28.dp else if (isLandscape) 18.dp else 14.dp
    val cardWidth = if (isTv) 156.dp else if (isLandscape) 128.dp else 134.dp
    val cardImageHeight = if (isTv) 216.dp else if (isLandscape) 168.dp else 186.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg),
    ) {
        com.saydlawy.sahab.ui.components.SahabTopBar(
            current = com.saydlawy.sahab.ui.Routes.INSTANT_WATCH,
            onBack = onBack,
        )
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
                        isDiscoverMode = true
                    },
                    genreOptions = genreOptions,
                    selectedGenre = selectedGenre,
                    onGenreSelected = {
                        selectedGenre = it
                        isDiscoverMode = true
                    },
                    isTv = isTv,
                    horizontalPad = horizontalPad,
                )
            }
            if (isFeedLoading || isPlaysLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Palette.FocusCyan)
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
            } else {
                val gridItems: List<StremioGridItem> = when {
                    selectedCatalog.addonRow != null -> {
                        selectedCatalog.addonRow.items.map { StremioGridItem.Addon(it) }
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
                }
            }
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
