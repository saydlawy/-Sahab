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
import com.saydlawy.sahab.feature.instantwatch.data.InstantDiscoverFeed
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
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
    var selectedTab by remember { mutableStateOf<InstantHomeTab>(InstantHomeTab.Movies) }
    val homeTabs = remember(addonCatalogRows) {
        buildList {
            add(InstantHomeTab.Movies)
            add(InstantHomeTab.Series)
            add(InstantHomeTab.Plays)
            addonCatalogRows.map { it.addonName }.distinct().forEach { name ->
                add(InstantHomeTab.Addon(name))
            }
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
            addonCatalogRows = sessionManager.torrentBridge.fetchCatalogRows()
        } else {
            addonCatalogRows = emptyList()
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab is InstantHomeTab.Plays && playsItems.isEmpty()) {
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
                modifier = modifier,
            )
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

            fun openUnifiedSources(
                item: InstantMediaItem,
                season: Int?,
                episode: Int?,
            ) {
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
                modifier = modifier.fillMaxSize(),
            )
            return
        }
        is InstantWatchRoute.Browse -> {
            InstantBrowseScreen(
                target = r.target,
                tmdbRepository = sessionManager.tmdbRepository,
                onSelectItem = { navigateTo(InstantWatchRoute.Details(it))},
                onBack = { navigateBack() },
                modifier = modifier,
            )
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
        LazyColumn(
            state = homeListState,
            modifier = Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "instant_watch_top_bar") {
                InstantWatchTopBar(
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
                    tabs = homeTabs,
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    isLandscape = isLandscape,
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

            when (val tab = selectedTab) {
                InstantHomeTab.Movies -> {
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
                }

                InstantHomeTab.Series -> {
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
                }

                InstantHomeTab.Plays -> {
                    val playAddonRows = addonCatalogRows.filter { row ->
                        val titleL = row.title.lowercase()
                        titleL.contains("مسرح") || titleL.contains("play") || titleL.contains("theater") || titleL.contains("theatre")
                    }
                    playAddonRows.forEach { row ->
                        item(key = "play_addon_${row.id}") {
                            val byKey = remember(row.items) {
                                row.items.mapIndexed { idx, addonItem ->
                                    val preview = InstantMediaItem(
                                        tmdbId = -(idx + 1),
                                        mediaType = if (addonItem.type == "movie") InstantMediaType.MOVIE else InstantMediaType.TV,
                                        title = addonItem.title,
                                        originalTitle = addonItem.title,
                                        releaseYear = addonItem.releaseYear?.toIntOrNull(),
                                        posterUrl = addonItem.posterUrl,
                                        imdbId = addonItem.id.takeIf { it.startsWith("tt") },
                                        rating = addonItem.rating,
                                    )
                                    preview to addonItem
                                }
                            }
                            val previewItems = remember(byKey) { byKey.map { it.first } }
                            val lookup = remember(byKey) { byKey.associate { it.first.contentKey to it.second } }
                            MediaCarouselSection(
                                title = row.title,
                                items = previewItems,
                                horizontalPad = horizontalPad,
                                cardWidth = cardWidth,
                                cardImageHeight = cardImageHeight,
                                onSelect = { clicked -> lookup[clicked.contentKey]?.let { handleAddonItemSelected(it) } },
                                onFocusItem = { focusedItem = it },
                                subtitle = "كتالوج إضافة ${row.addonName}",
                            )
                        }
                    }
                    if (playsItems.isNotEmpty()) {
                        item {
                            MediaCarouselSection(
                                title = "مسرحيات",
                                items = playsItems,
                                horizontalPad = horizontalPad,
                                cardWidth = cardWidth,
                                cardImageHeight = cardImageHeight,
                                onSelect = ::handleMediaSelected,
                                onFocusItem = { focusedItem = it },
                                subtitle = "مسرحيات عربية وعالمية من TMDB",
                            )
                        }
                    } else if (!isPlaysLoading && playAddonRows.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("لا توجد مسرحيات متاحة حالياً.", color = Palette.TextDim)
                            }
                        }
                    }
                }

                is InstantHomeTab.Addon -> {
                    val rowsForAddon = addonCatalogRows.filter { it.addonName == tab.addonName }
                    rowsForAddon.forEach { row ->
                        item(key = "addon_row_${row.id}") {
                            val byKey = remember(row.items) {
                                row.items.mapIndexed { idx, addonItem ->
                                    val fakeId = -(idx + 1)
                                    val mType = if (addonItem.type == "movie") InstantMediaType.MOVIE else InstantMediaType.TV
                                    val preview = InstantMediaItem(
                                        tmdbId = fakeId,
                                        mediaType = mType,
                                        title = addonItem.title,
                                        originalTitle = addonItem.title,
                                        releaseYear = addonItem.releaseYear?.toIntOrNull(),
                                        posterUrl = addonItem.posterUrl,
                                        imdbId = addonItem.id.takeIf { it.startsWith("tt") },
                                        rating = addonItem.rating,
                                    )
                                    preview to addonItem
                                }
                            }
                            val previewItems = remember(byKey) { byKey.map { it.first } }
                            val lookup = remember(byKey) { byKey.associate { it.first.contentKey to it.second } }
                            MediaCarouselSection(
                                title = row.title,
                                items = previewItems,
                                horizontalPad = horizontalPad,
                                cardWidth = cardWidth,
                                cardImageHeight = cardImageHeight,
                                onSelect = { clicked ->
                                    lookup[clicked.contentKey]?.let { handleAddonItemSelected(it) }
                                },
                                onFocusItem = { focusedItem = it },
                                subtitle = "كتالوج إضافة ${row.addonName}",
                            )
                        }
                    }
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
