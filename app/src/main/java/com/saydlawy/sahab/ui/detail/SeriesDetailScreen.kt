package com.saydlawy.sahab.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saydlawy.sahab.data.Episode
import com.saydlawy.sahab.data.Kind
import com.saydlawy.sahab.data.PlayItem
import com.saydlawy.sahab.data.PlayRequest
import com.saydlawy.sahab.data.RecentItem
import com.saydlawy.sahab.data.SeriesDetails
import com.saydlawy.sahab.data.ai.AiGenerationState
import com.saydlawy.sahab.data.forAccount
import com.saydlawy.sahab.data.isFav
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.LocalContainer
import com.saydlawy.sahab.ui.LocalDisplayMode
import com.saydlawy.sahab.ui.LocalIsTv
import com.saydlawy.sahab.ui.Routes
import com.saydlawy.sahab.ui.appViewModel
import com.saydlawy.sahab.ui.components.DotTitle
import com.saydlawy.sahab.ui.components.GlassPanel
import com.saydlawy.sahab.ui.components.Ic
import com.saydlawy.sahab.ui.components.LoadingBox
import com.saydlawy.sahab.ui.components.MessageBox
import com.saydlawy.sahab.ui.components.ProgressLine
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.components.SahabIcon
import com.saydlawy.sahab.ui.components.SahabTopBar
import com.saydlawy.sahab.ui.components.Tag
import com.saydlawy.sahab.ui.components.TrailerAutoPlayBox
import com.saydlawy.sahab.ui.components.qualityOf
import com.saydlawy.sahab.ui.focus.LocalFocusNavigation
import com.saydlawy.sahab.ui.focus.rememberRestorableLazyListState
import com.saydlawy.sahab.ui.focus.restorableFocus
import com.saydlawy.sahab.ui.theme.LocalThemeCustomization
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.ui.theme.isVisible
import com.saydlawy.sahab.util.Ar
import com.saydlawy.sahab.util.RatingSanitizer
import com.saydlawy.sahab.util.userMessage

private val NetflixMatchGreen = Color(0xFF46D369)

@Composable
fun SeriesDetailScreen(id: String, onBack: () -> Unit, onPlay: (PlayRequest) -> Unit, onOpenSeries: (String) -> Unit = {}) {
    val vm = appViewModel(key = "series_$id") { SeriesDetailViewModel(it, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val aiState by vm.aiState.collectAsStateWithLifecycle()
    val suggestedItems by vm.suggestedItems.collectAsStateWithLifecycle()
    val refreshingMetadata by vm.refreshingMetadata.collectAsStateWithLifecycle()
    val isAdminLocked by vm.isAdminLocked.collectAsStateWithLifecycle()
    val availableGenres by vm.availableGenres.collectAsStateWithLifecycle()
    val adminSaveMessage by vm.adminSaveMessage.collectAsStateWithLifecycle()
    val container = LocalContainer.current
    val context = androidx.compose.ui.platform.LocalContext.current

    androidx.compose.runtime.LaunchedEffect(adminSaveMessage) {
        val msg = adminSaveMessage ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        vm.clearAdminSaveMessage()
    }
    val focusNav = LocalFocusNavigation.current
    val activeAccountId by container.prefs.activeAccountId.collectAsStateWithLifecycle(
        initialValue = container.prefs.currentActiveAccountId(),
    )
    val favorites by container.prefs.favorites.collectAsStateWithLifecycle(initialValue = emptyList())
    val allRecents by container.prefs.recents.collectAsStateWithLifecycle(initialValue = emptyList())
    val recents = remember(allRecents, activeAccountId) { allRecents.forAccount(activeAccountId) }

    val details = state.data
    val displayMode = LocalDisplayMode.current
    val feedState = rememberRestorableLazyListState("series_detail_feed_$id")
    val showTopBar = true

    Box(Modifier.fillMaxSize().background(Palette.CinematicBg)) {
        when {
            state.loading -> Column(Modifier.fillMaxSize()) {
                if (showTopBar) SahabTopBar(current = Routes.SERIES, onBack = onBack)
                LoadingBox()
            }
            details == null -> Column(Modifier.fillMaxSize()) {
                if (showTopBar) SahabTopBar(current = Routes.SERIES, onBack = onBack)
                MessageBox(state.error ?: Ar.errUnknown, actionLabel = Ar.retry, onAction = vm::load)
            }
            else -> {
                    val isFavorite = favorites.isFav(activeAccountId, Kind.SERIES, details.id)
                    val showTmdbPicker = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    val showAdminEditor = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    SeriesNetflixContent(
                        details = details,
                        recents = recents,
                        isFavorite = isFavorite,
                        aiState = aiState,
                        refreshingMetadata = refreshingMetadata,
                        isAdmin = container.authManager.isAdmin,
                        isAdminLocked = isAdminLocked,
                        feedState = feedState,
                        onGenerateStory = { vm.generateAiStory() },
                        onTranslatePlot = { vm.translatePlot() },
                        onToggleFavorite = { vm.toggleFavorite(details) },
                        onRefresh = { showTmdbPicker.value = true },
                        onOpenAdminEdit = {
                            vm.loadAvailableGenres()
                            showAdminEditor.value = true
                        },
                        suggestedItems = suggestedItems,
                        onOpenSeries = onOpenSeries,
                        topBar = { if (showTopBar) SahabTopBar(current = Routes.SERIES, onBack = onBack) },
                        onPlay = onPlay,
                    )
                    if (showTmdbPicker.value) {
                        TmdbMatchPickerDialog(
                            initialQuery = details.name,
                            onSearch = { q -> vm.searchTmdbCandidates(q) },
                            onSelect = { tmdbId -> vm.applyManualTmdbMatch(tmdbId) },
                            onDismiss = {
                                showTmdbPicker.value = false
                                focusNav.restoreAfterDialogDismiss("series/${details.id}")
                            },
                        )
                    }
                    if (showAdminEditor.value && container.authManager.isAdmin) {
                        AdminCatalogEditDialog(
                            initialTitle = details.name,
                            initialPosterUrl = details.cover,
                            initialGenre = details.genre,
                            availablePosters = details.posterUrls,
                            availableGenres = availableGenres,
                            isLocked = isAdminLocked,
                            saving = refreshingMetadata,
                            onSave = { title, posterUrl, genre, lockItem ->
                                vm.saveAdminCatalogEdit(title, posterUrl, genre, lockItem)
                            },
                            onUnlock = { vm.setAdminLock(false) },
                            onDismiss = {
                                showAdminEditor.value = false
                                focusNav.restoreAfterDialogDismiss("series/${details.id}")
                            },
                        )
                    }
                }
            }
    }
}

private fun playItem(details: SeriesDetails, episode: Episode) = PlayItem(
    kind = Kind.EPISODE,
    id = episode.id,
    title = details.name,
    subtitle = Ar.seasonEpisode(episode.season, episode.number),
    icon = episode.image.ifBlank { details.cover },
    ext = episode.ext,
    groupId = details.id,
)

@Composable
private fun SeriesNetflixContent(
    details: SeriesDetails,
    recents: List<RecentItem>,
    isFavorite: Boolean,
    aiState: AiGenerationState,
    refreshingMetadata: Boolean,
    isAdmin: Boolean,
    isAdminLocked: Boolean,
    feedState: LazyListState,
    onGenerateStory: () -> Unit,
    onTranslatePlot: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAdminEdit: () -> Unit,
    suggestedItems: List<com.saydlawy.sahab.data.Poster>,
    onOpenSeries: (String) -> Unit,
    topBar: @Composable () -> Unit = {},
    onPlay: (PlayRequest) -> Unit,
) {
    val focusNav = LocalFocusNavigation.current
    val screenKey = remember(details.id) { "series/${details.id}" }
    val displayMode = LocalDisplayMode.current

    val posterList = remember(details.id, details.posterUrls, details.cover) {
        buildList {
            if (details.cover.isNotBlank()) add(details.cover)
            details.posterUrls.forEach { if (it.isNotBlank() && it !in this) add(it) }
        }
    }
    var selectedPosterIndex by remember(details.id) { mutableIntStateOf(0) }
    val activePoster = posterList.getOrElse(selectedPosterIndex) { details.cover }

    val seasons = details.seasons
    var selectedSeasonIndex by remember(details.id) {
        mutableIntStateOf(focusNav.getSelectedSeason(details.id).coerceAtLeast(0))
    }
    if (selectedSeasonIndex >= seasons.size && seasons.isNotEmpty()) {
        selectedSeasonIndex = 0
    }
    LaunchedEffect(details.id, selectedSeasonIndex) {
        focusNav.setSelectedSeason(details.id, selectedSeasonIndex)
    }
    val season = seasons.getOrNull(selectedSeasonIndex) ?: seasons.firstOrNull()
    val visibleEpisodes = remember(details.episodes, season) {
        if (season == null) details.episodes
        else details.episodes.filter { it.season == season }
    }
    val queue = remember(details) { details.episodes.map { playItem(details, it) } }
    val episodeIds = remember(details) { details.episodes.map { it.id }.toSet() }
    val progress = remember(recents, details.id, episodeIds) {
        recents.filter { it.kind == Kind.EPISODE && (it.groupId == details.id || it.id in episodeIds) }
            .associateBy { it.id }
    }
    val lastWatched = remember(recents, details.id, episodeIds) {
        recents.filter { it.kind == Kind.EPISODE && (it.groupId == details.id || it.id in episodeIds) }
            .maxByOrNull { it.updatedAt }
    }
    val resumeIndex = lastWatched?.let { last -> details.episodes.indexOfFirst { it.id == last.id } } ?: -1
    val resumePosMs = lastWatched?.positionMs ?: -1L
    val seasonsRowState = rememberRestorableLazyListState("series_seasons_${details.id}")
    val episodesRowState = rememberRestorableLazyListState("series_episodes_row_${details.id}_$selectedSeasonIndex")
    val cleanRating = com.saydlawy.sahab.util.RatingSanitizer.format(details.rating)
    val durationLabel = if (details.episodes.isNotEmpty()) "${details.episodes.size} حلقة" else ""

    val backdropAlpha by remember(feedState) {
        derivedStateOf {
            if (feedState.firstVisibleItemIndex > 0) 0.40f
            else (1f - (feedState.firstVisibleItemScrollOffset / 480f)).coerceIn(0.40f, 1f)
        }
    }
    val showStickyBar by remember(feedState) {
        derivedStateOf {
            feedState.firstVisibleItemIndex > 0 || feedState.firstVisibleItemScrollOffset > 180
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val spec = resolveDetailLayoutSpec(displayMode, maxWidth)

        // 1. الخلفية الكاملة من TMDB فقط (تختفي بسلاسة عند التمرير)
        DetailFullScreenBackdrop(
            backdropUrl = details.backdrop,
            scrollAlpha = backdropAlpha,
        )

        val renderActions: @Composable androidx.compose.foundation.layout.RowScope.(Boolean) -> Unit = { compact ->
            if (queue.isNotEmpty()) {
                val resumeItem = queue.getOrNull(resumeIndex)
                DetailPillButton(
                    text = if (compact) Ar.play else if (resumeItem != null) Ar.resumeEpisode else Ar.playFirst,
                    icon = Ic.Play,
                    primary = true,
                    screenKey = screenKey,
                    focusKey = if (compact) "series_sticky_play_btn" else "series_play_btn",
                    isDefaultEntry = !compact,
                    onClick = {
                        onPlay(
                            PlayRequest(
                                items = queue,
                                startIndex = resumeIndex.coerceAtLeast(0),
                                fromStart = false,
                                initialPositionMs = if (resumeItem != null) resumePosMs else -1L,
                            ),
                        )
                    },
                )
            }
            if (compact) {
                DetailCircleIconButton(
                    icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                    description = if (isFavorite) "في قائمتي" else "+ قائمتي",
                    active = isFavorite,
                    screenKey = screenKey,
                    focusKey = "series_fav_icon_btn",
                    onClick = onToggleFavorite,
                )
            } else {
                DetailPillButton(
                    text = if (isFavorite) "في قائمتي" else "+ قائمتي",
                    icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                    primary = false,
                    screenKey = screenKey,
                    focusKey = "series_fav_btn",
                    onClick = onToggleFavorite,
                )
            }
            DetailCircleIconButton(
                icon = Ic.Refresh,
                description = Ar.refreshData,
                active = refreshingMetadata,
                screenKey = screenKey,
                focusKey = if (compact) "series_sticky_refresh_btn" else "series_refresh_btn",
                onClick = onRefresh,
            )
            if (isAdmin) {
                DetailCircleIconButton(
                    icon = if (isAdminLocked) Ic.Lock else Ic.Tune,
                    description = if (isAdminLocked) "تعديل الأدمن (مقفل)" else "تعديل الأدمن",
                    active = isAdminLocked,
                    screenKey = screenKey,
                    focusKey = if (compact) "series_sticky_admin_btn" else "series_admin_edit_btn",
                    onClick = onOpenAdminEdit,
                )
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            topBar()
            // الشريط المنكمش الثابت عند التمرير
            androidx.compose.animation.AnimatedVisibility(visible = false) {
                DetailStickyCompactBar(
                    title = details.name,
                    rating = cleanRating,
                    year = details.year,
                    quality = com.saydlawy.sahab.ui.components.qualityOf(details.name),
                    spec = spec,
                    modifier = Modifier.padding(horizontal = spec.horizontalPadding, vertical = 6.dp),
                ) {
                    renderActions(true)
                }
            }

            LazyColumn(
                state = feedState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusRestorer(),
                contentPadding = PaddingValues(
                    start = spec.horizontalPadding,
                    end = spec.horizontalPadding,
                    top = 8.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // أ. البانر الرئيسي الموسّع
                item(key = "series_hero_expanded") {
                    DetailHeroExpanded(
                        title = details.name,
                        posterUrl = activePoster,
                        rating = cleanRating,
                        year = details.year,
                        duration = durationLabel,
                        genre = details.genre,
                        quality = com.saydlawy.sahab.ui.components.qualityOf(details.name),
                        spec = spec,
                    ) {
                        renderActions(spec.compactActions)
                    }
                }

                // ب. بطاقة بوسترات المسلسل الزجاجية
                if (posterList.size > 1) {
                    item(key = "series_alt_posters") {
                        val density = LocalDensity.current
                        val thumbWidth = 60.dp
                        val thumbWpx = remember(density) { with(density) { thumbWidth.roundToPx() } }
                        val thumbHpx = remember(thumbWpx) { (thumbWpx * 3) / 2 }

                        DetailGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            padding = 14.dp,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DotTitle("بوسترات المسلسل", Palette.Royal, fontSize = 15.sp)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(horizontal = 2.dp),
                                ) {
                                    itemsIndexed(posterList.take(10), key = { idx, url -> "${url}_$idx" }) { idx, url ->
                                        val selected = idx == selectedPosterIndex
                                        val thumbShape = RoundedCornerShape(10.dp)
                                        val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                        val focused by interaction.collectIsFocusedAsState()
                                        Box(
                                            modifier = Modifier
                                                .width(thumbWidth)
                                                .aspectRatio(2f / 3f)
                                                .clip(thumbShape)
                                                .border(
                                                    width = if (focused) 2.5.dp else if (selected) 2.dp else 1.dp,
                                                    color = when {
                                                        focused -> Palette.FocusCyan
                                                        selected -> Color.White
                                                        else -> Palette.GlassBorder
                                                    },
                                                    shape = thumbShape,
                                                )
                                                .clickable(interactionSource = interaction, indication = null) { selectedPosterIndex = idx },
                                        ) {
                                            com.saydlawy.sahab.ui.components.RemoteImage(
                                                url = url,
                                                fallbackText = details.name,
                                                alignment = Alignment.TopCenter,
                                                targetWidthPx = thumbWpx,
                                                targetHeightPx = thumbHpx,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ج. شريط تبويبات المواسم
                if (seasons.isNotEmpty()) {
                    item(key = "series_seasons_tabs") {
                        LazyRow(
                            state = seasonsRowState,
                            modifier = Modifier.fillMaxWidth().focusRestorer(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            itemsIndexed(seasons, key = { idx, s -> "season_${idx}_$s" }) { index, s ->
                                SeasonPillTab(
                                    label = Ar.season(s),
                                    selected = index == selectedSeasonIndex,
                                    screenKey = screenKey,
                                    focusKey = "season_tab_$s",
                                    onClick = { selectedSeasonIndex = index },
                                )
                            }
                        }
                    }
                }

                // د. سلايدر الحلقات الأفقي
                item(key = "series_episodes_slider") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DotTitle(
                            text = if (season != null) "${Ar.season(season)}  •  ${visibleEpisodes.size} حلقة" else Ar.seriesSub,
                            dot = Palette.Royal,
                            fontSize = 16.sp,
                        )

                        if (visibleEpisodes.isEmpty()) {
                            Text(Ar.noEpisodes, fontSize = 14.sp, color = Palette.TextDim)
                        } else {
                            val density = LocalDensity.current
                            val cardWidth = when (displayMode) {
                                DisplayMode.TABLET_OR_TV -> 210.dp
                                DisplayMode.PHONE_LANDSCAPE -> 185.dp
                                DisplayMode.PHONE_PORTRAIT -> 175.dp
                            }
                            val cardHeight = when (displayMode) {
                                DisplayMode.TABLET_OR_TV -> 118.dp
                                DisplayMode.PHONE_LANDSCAPE -> 104.dp
                                DisplayMode.PHONE_PORTRAIT -> 98.dp
                            }
                            val cardWidthPx = remember(density, cardWidth) { with(density) { cardWidth.roundToPx() } }
                            val cardHeightPx = remember(density, cardHeight) { with(density) { cardHeight.roundToPx() } }

                            LazyRow(
                                state = episodesRowState,
                                modifier = Modifier.fillMaxWidth().focusRestorer(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                            ) {
                                itemsIndexed(
                                    items = visibleEpisodes,
                                    key = { index, ep -> "ep_${season ?: 0}_${index}_${ep.id}" },
                                ) { index, episode ->
                                    val epNumber = if (episode.number > 0) episode.number else (index + 1)
                                    val focusKey = "ep_${season ?: 0}_${index}_${episode.id}"
                                    EpisodeNumberedSlideCard(
                                        number = epNumber,
                                        episode = episode,
                                        coverFallback = details.cover,
                                        saved = progress[episode.id],
                                        cardWidth = cardWidth,
                                        cardHeight = cardHeight,
                                        targetWidthPx = cardWidthPx,
                                        targetHeightPx = cardHeightPx,
                                        screenKey = screenKey,
                                        focusKey = focusKey,
                                        onClick = {
                                            focusNav.markNavigateFrom(screenKey, focusKey)
                                            val globalIndex = details.episodes.indexOfFirst { it.id == episode.id }
                                            if (globalIndex >= 0) {
                                                onPlay(PlayRequest(queue, globalIndex))
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // هـ. الانقسام 70% يمين (القصة + الممثلين) / 30% يسار (بيانات IMDb)
                item(key = "series_main_split") {
                    val hasMeta = details.genre.isNotBlank() || details.year.isNotBlank() ||
                        seasons.isNotEmpty() || details.episodes.isNotEmpty() || cleanRating.isNotBlank()

                    val primaryColumn: @Composable (Modifier) -> Unit = { mod ->
                        Column(mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DetailGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                padding = 16.dp,
                            ) {
                                AiStoryPlotSection(
                                    plot = details.plot,
                                    emptyLabel = "لا توجد قصة متاحة لهذا المسلسل.",
                                    aiState = aiState,
                                    onGenerateStory = onGenerateStory,
                                    onTranslatePlot = onTranslatePlot,
                                    plotFontSizeSp = 14,
                                    plotLineHeightSp = 23,
                                )
                            }

                            if (details.castMembers.isNotEmpty() || details.cast.isNotBlank()) {
                                DetailGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    padding = 16.dp,
                                ) {
                                    if (details.castMembers.isNotEmpty()) {
                                        CastMembersRow(members = details.castMembers)
                                    } else {
                                        SeriesMetaRow(Ar.cast, details.cast)
                                    }
                                }
                            }
                        }
                    }

                    val imdbMetaCard: @Composable (Modifier) -> Unit = { mod ->
                        if (hasMeta) {
                            DetailGlassCard(
                                modifier = mod,
                                shape = RoundedCornerShape(16.dp),
                                padding = 16.dp,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    DotTitle("بيانات IMDb", Palette.Gold, fontSize = 15.sp)
                                    if (cleanRating.isNotBlank()) SeriesMetaRow("التقييم", "★ $cleanRating")
                                    if (details.year.isNotBlank()) SeriesMetaRow("السنة", details.year)
                                    if (seasons.isNotEmpty()) SeriesMetaRow("المواسم", "${seasons.size}")
                                    if (details.episodes.isNotEmpty()) SeriesMetaRow("الحلقات", "${details.episodes.size}")
                                    if (details.genre.isNotBlank()) SeriesMetaRow("التصنيف", details.genre)
                                }
                            }
                        }
                    }

                    if (spec.useTwoColumns && hasMeta) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            primaryColumn(Modifier.weight(0.70f))
                            imdbMetaCard(Modifier.weight(0.30f))
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            primaryColumn(Modifier.fillMaxWidth())
                            imdbMetaCard(Modifier.fillMaxWidth())
                        }
                    }
                }

                // و. صف واحد: مسلسلات مقترحة من نفس تصنيف الاشتراك
                if (suggestedItems.isNotEmpty()) {
                    item(key = "series_suggested_row") {
                        DetailSuggestedRow(
                            title = "مسلسلات مقترحة",
                            items = suggestedItems,
                            cardWidth = spec.suggestedCardWidth,
                            onSelect = { poster -> onOpenSeries(poster.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesMetaRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Palette.Glow,
            modifier = Modifier.width(90.dp),
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = Palette.Text,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SeriesHeroBackdrop(
    backdropUrl: String,
    fallbackCover: String,
    trailerUrl: String,
    title: String,
    scrollAlpha: Float,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bg = Palette.CinematicBg
    val compact = LocalDisplayMode.current == DisplayMode.PHONE_PORTRAIT
    val clampedAlpha = scrollAlpha.coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize()) {
        if (clampedAlpha > 0.02f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(if (compact) 1f else 0.68f)
                    .then(if (compact) Modifier.height(230.dp) else Modifier.fillMaxHeight(0.72f))
                    .graphicsLayer { alpha = clampedAlpha },
            ) {
                val isTv = com.saydlawy.sahab.ui.LocalIsTv.current
                val lightMode = com.saydlawy.sahab.ui.LocalLightEffects.current
                val primaryImage = backdropUrl.ifBlank { fallbackCover }
                val isPortraitOnly = backdropUrl.isBlank() || backdropUrl == fallbackCover
                if (!isTv && !lightMode && trailerUrl.isNotBlank()) {
                    TrailerAutoPlayBox(
                        trailerUrl = trailerUrl,
                        posterUrl = primaryImage,
                        title = title,
                        autoPlayDelayMs = 250L,
                        startMuted = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    RemoteImage(
                        url = primaryImage,
                        fallbackText = title,
                        contentScale = ContentScale.Crop,
                        alignment = if (isPortraitOnly) Alignment.TopCenter else Alignment.Center,
                        targetWidthPx = 960,
                        targetHeightPx = 540,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                val sideStops = if (rtl) {
                    arrayOf(0.0f to bg.copy(alpha = 0.14f), 0.12f to Color.Transparent, 0.72f to bg.copy(alpha = 0.48f), 1.0f to bg)
                } else {
                    arrayOf(0.0f to bg, 0.28f to bg.copy(alpha = 0.48f), 0.88f to Color.Transparent, 1.0f to bg.copy(alpha = 0.14f))
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (compact) Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.18f)))
                            else Brush.horizontalGradient(colorStops = sideStops),
                        ),
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to bg.copy(alpha = 0.45f),
                            0.24f to Color.Transparent,
                            if (compact) 0.42f to bg else 0.65f to bg.copy(alpha = 0.94f),
                            1.0f to bg,
                        ),
                    ),
                ),
        )
    }
}

@Composable
private fun SeriesHeroInfoBlock(
    screenKey: String,
    details: SeriesDetails,
    resumeIndex: Int,
    resumePositionMs: Long,
    queue: List<PlayItem>,
    isFavorite: Boolean,
    refreshingMetadata: Boolean,
    isAdmin: Boolean,
    isAdminLocked: Boolean,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAdminEdit: () -> Unit,
    onPlay: (PlayRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = LocalDisplayMode.current == DisplayMode.PHONE_PORTRAIT
    val cleanRating = RatingSanitizer.format(details.rating)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            qualityOf(details.name)?.let { q ->
                Tag(q, if (q == "4K") Palette.Gold else Palette.Glow, fontSize = 10.sp)
            }
        }

        Text(
            text = details.name,
            color = Color.White,
            fontSize = if (compact) 21.sp else 25.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val metaParts = buildList {
            if (details.year.isNotBlank()) add(details.year)
            if (details.seasons.isNotEmpty()) add("${details.seasons.size} مواسم")
            val primaryGenre = details.genre.substringBefore(",").substringBefore("،").trim()
            if (primaryGenre.isNotBlank()) add(primaryGenre)
        }
        if (cleanRating.isNotBlank() || metaParts.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cleanRating.isNotBlank()) {
                    Text(
                        text = "تقييم $cleanRating",
                        color = NetflixMatchGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  •  "),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (details.plot.isNotBlank()) {
            Text(
                text = details.plot,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(2.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (queue.isNotEmpty()) {
                val resumeItem = queue.getOrNull(resumeIndex)
                DetailPillButton(
                    text = if (resumeItem != null) Ar.resumeEpisode else Ar.playFirst,
                    icon = Ic.Play,
                    primary = true,
                    screenKey = screenKey,
                    focusKey = "series_play_btn",
                    isDefaultEntry = true,
                    onClick = {
                        onPlay(
                            PlayRequest(
                                items = queue,
                                startIndex = resumeIndex.coerceAtLeast(0),
                                fromStart = false,
                                initialPositionMs = if (resumeItem != null) resumePositionMs else -1L,
                            ),
                        )
                    },
                )
            }
            DetailPillButton(
                text = if (isFavorite) "في قائمتي" else "+ قائمتي",
                icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                primary = false,
                screenKey = screenKey,
                focusKey = "series_fav_btn",
                onClick = onToggleFavorite,
            )
            DetailCircleIconButton(
                icon = Ic.Refresh,
                description = Ar.refreshData,
                active = refreshingMetadata,
                screenKey = screenKey,
                focusKey = "series_refresh_btn",
                onClick = onRefresh,
            )
            if (isAdmin) {
                DetailCircleIconButton(
                    icon = if (isAdminLocked) Ic.Lock else Ic.Tune,
                    description = if (isAdminLocked) "تعديل الأدمن (مقفل)" else "تعديل الأدمن",
                    active = isAdminLocked,
                    screenKey = screenKey,
                    focusKey = "series_admin_edit_btn",
                    onClick = onOpenAdminEdit,
                )
            }
        }
    }
}

@Composable
private fun SeasonPillTab(
    label: String,
    selected: Boolean,
    screenKey: String,
    focusKey: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val bgColor = when {
        selected -> Palette.Royal
        focused -> Color.White.copy(alpha = 0.25f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val borderColor = when {
        focused -> Color.White
        selected -> Palette.Royal
        else -> Color.White.copy(alpha = 0.22f)
    }

    Box(
        modifier = Modifier
            .height(34.dp)
            .restorableFocus(screenKey, focusKey)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(bgColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeNumberedSlideCard(
    number: Int,
    episode: Episode,
    coverFallback: String,
    saved: RecentItem?,
    cardWidth: androidx.compose.ui.unit.Dp,
    cardHeight: androidx.compose.ui.unit.Dp,
    targetWidthPx: Int,
    targetHeightPx: Int,
    screenKey: String,
    focusKey: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val isTv = LocalIsTv.current
    val scale by animateFloatAsState(
        targetValue = if (focused && isTv) 1.04f else 1f,
        animationSpec = tween(130),
        label = "epSlideScale",
    )
    val shape = RoundedCornerShape(10.dp)
    val borderModifier = if (focused) Modifier.border(2.5.dp, Color.White, shape) else Modifier

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // رقم كبير بجانب الحلقة 1، 2، 3... بنفس أسلوب Top 10
        Box(Modifier.padding(bottom = 4.dp)) {
            Text(
                text = "$number",
                color = if (focused) Palette.Royal else Color.White.copy(alpha = 0.80f),
                fontSize = 46.sp,
                fontWeight = FontWeight.Black,
            )
        }

        Box(
            modifier = Modifier
                .width(cardWidth)
                .height(cardHeight)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .restorableFocus(screenKey, focusKey)
                .onFocusChanged { focused = it.isFocused }
                .clip(shape)
                .background(Palette.CardSurface)
                .then(borderModifier)
                .combinedClickable(onClick = onClick),
        ) {
            RemoteImage(
                url = episode.image.ifBlank { coverFallback },
                fallbackText = episode.title,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                targetWidthPx = targetWidthPx,
                targetHeightPx = targetHeightPx,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.90f)),
                        ),
                    ),
            )

            // شارة المدة في الأعلى
            if (episode.duration.isNotBlank()) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp),
                ) {
                    Text(
                        text = episode.duration,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // عنوان الحلقة وشريط التقدم في الأسفل
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = episode.title.ifBlank { Ar.episodeNumber(number) },
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (saved != null && saved.durationMs > 0L) {
                    ProgressLine(
                        fraction = (saved.positionMs.toFloat() / saved.durationMs).coerceIn(0f, 1f),
                        height = 3.dp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DetailPillButton(
    text: String,
    icon: ImageVector,
    primary: Boolean,
    screenKey: String,
    focusKey: String,
    isDefaultEntry: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val isTv = LocalIsTv.current
    val scale by animateFloatAsState(
        targetValue = if (focused && isTv) 1.05f else 1f,
        animationSpec = tween(130),
        label = "detailPillScale",
    )
    val shape = RoundedCornerShape(8.dp)
    val bgColor = when {
        primary && focused -> Color(0xFFFF1F2C)
        primary -> Palette.Royal
        focused -> Color.White.copy(alpha = 0.28f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val borderColor = when {
        focused -> Color.White
        primary -> Color.Transparent
        else -> Color.White.copy(alpha = 0.28f)
    }

    Row(
        modifier = Modifier
            .height(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .restorableFocus(screenKey, focusKey, isDefaultEntry = isDefaultEntry)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(bgColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        SahabIcon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun DetailCircleIconButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    screenKey: String,
    focusKey: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val isTv = LocalIsTv.current
    val scale by animateFloatAsState(
        targetValue = if (focused && isTv) 1.06f else 1f,
        animationSpec = tween(130),
        label = "detailCircleScale",
    )

    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .restorableFocus(screenKey, focusKey)
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(if (focused) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f))
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SahabIcon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) Palette.Gold else Color.White,
            modifier = Modifier.size(17.dp),
        )
    }
}
