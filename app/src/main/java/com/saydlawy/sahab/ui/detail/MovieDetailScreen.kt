package com.saydlawy.sahab.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saydlawy.sahab.data.Kind
import com.saydlawy.sahab.data.MovieDetails
import com.saydlawy.sahab.data.PlayItem
import com.saydlawy.sahab.data.PlayRequest
import com.saydlawy.sahab.data.ai.AiGenerationState
import com.saydlawy.sahab.data.forAccount
import com.saydlawy.sahab.data.isFav
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.LocalContainer
import com.saydlawy.sahab.ui.LocalDisplayMode
import com.saydlawy.sahab.ui.Routes
import com.saydlawy.sahab.ui.appViewModel
import com.saydlawy.sahab.ui.components.DotTitle
import com.saydlawy.sahab.ui.components.GlassPanel
import com.saydlawy.sahab.ui.components.Ic
import com.saydlawy.sahab.ui.components.LoadingBox
import com.saydlawy.sahab.ui.components.MessageBox
import com.saydlawy.sahab.ui.components.ProgressLine
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.components.SahabTopBar
import com.saydlawy.sahab.ui.components.Tag
import com.saydlawy.sahab.ui.components.TrailerAutoPlayBox
import com.saydlawy.sahab.ui.components.qualityOf
import com.saydlawy.sahab.ui.focus.LocalFocusNavigation
import com.saydlawy.sahab.ui.focus.rememberRestorableLazyListState
import com.saydlawy.sahab.ui.theme.LocalThemeCustomization
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.ui.theme.isVisible
import com.saydlawy.sahab.util.Ar
import com.saydlawy.sahab.util.RatingSanitizer
import com.saydlawy.sahab.util.formatDuration

private val NetflixMatchGreen = Color(0xFF46D369)

@Composable
fun MovieDetailScreen(id: String, onBack: () -> Unit, onPlay: (PlayRequest) -> Unit, onOpenMovie: (String) -> Unit = {}) {
    val vm = appViewModel(key = "movie_$id") { MovieDetailViewModel(it, id) }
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
    val feedState = rememberRestorableLazyListState("movie_detail_feed_$id")
    val showTopBar = true

    Box(Modifier.fillMaxSize().background(Palette.CinematicBg)) {
        when {
            state.loading -> Column(Modifier.fillMaxSize()) {
                if (showTopBar) SahabTopBar(current = Routes.MOVIES, onBack = onBack)
                LoadingBox()
            }
            details == null -> Column(Modifier.fillMaxSize()) {
                if (showTopBar) SahabTopBar(current = Routes.MOVIES, onBack = onBack)
                MessageBox(state.error ?: Ar.errUnknown, actionLabel = Ar.retry, onAction = vm::load)
            }
            else -> {
                    val isFavorite = favorites.isFav(activeAccountId, Kind.MOVIE, details.id)
                    val resume = recents.firstOrNull { it.kind == Kind.MOVIE && it.id == details.id }
                    val resumeMs = resume?.positionMs ?: 0L
                    val durationMs = resume?.durationMs ?: 0L

                    val showTmdbPicker = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    val showAdminEditor = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    MovieNetflixContent(
                        details = details,
                        resumeMs = resumeMs,
                        durationMs = durationMs,
                        isFavorite = isFavorite,
                        refreshingMetadata = refreshingMetadata,
                        isAdmin = container.authManager.isAdmin,
                        isAdminLocked = isAdminLocked,
                        aiState = aiState,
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
                        onOpenMovie = onOpenMovie,
                        topBar = { if (showTopBar) SahabTopBar(current = Routes.MOVIES, onBack = onBack) },
                        onPlay = onPlay,
                    )
                    if (showTmdbPicker.value) {
                        TmdbMatchPickerDialog(
                            initialQuery = details.name,
                            onSearch = { q -> vm.searchTmdbCandidates(q) },
                            onSelect = { tmdbId -> vm.applyManualTmdbMatch(tmdbId) },
                            onDismiss = {
                                showTmdbPicker.value = false
                                focusNav.restoreAfterDialogDismiss("movie/${details.id}")
                            },
                        )
                    }
                    if (showAdminEditor.value && container.authManager.isAdmin) {
                        AdminCatalogEditDialog(
                            initialTitle = details.name,
                            initialPosterUrl = details.image,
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
                                focusNav.restoreAfterDialogDismiss("movie/${details.id}")
                            },
                        )
                    }
                }
            }
    }
}

@Composable
private fun MovieNetflixContent(
    details: MovieDetails,
    resumeMs: Long,
    durationMs: Long,
    isFavorite: Boolean,
    refreshingMetadata: Boolean,
    isAdmin: Boolean,
    isAdminLocked: Boolean,
    aiState: AiGenerationState,
    feedState: LazyListState,
    onGenerateStory: () -> Unit,
    onTranslatePlot: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAdminEdit: () -> Unit,
    suggestedItems: List<com.saydlawy.sahab.data.Poster>,
    onOpenMovie: (String) -> Unit,
    topBar: @Composable () -> Unit = {},
    onPlay: (PlayRequest) -> Unit,
) {
    val screenKey = remember(details.id) { "movie/${details.id}" }
    val displayMode = LocalDisplayMode.current

    val posterList = remember(details.id, details.posterUrls, details.image) {
        buildList {
            if (details.image.isNotBlank()) add(details.image)
            details.posterUrls.forEach { if (it.isNotBlank() && it !in this) add(it) }
        }
    }
    var selectedPosterIndex by remember(details.id) { mutableIntStateOf(0) }
    val activePoster = posterList.getOrElse(selectedPosterIndex) { details.image }
    val item = remember(details, activePoster) {
        PlayItem(Kind.MOVIE, details.id, details.name, icon = activePoster, ext = details.ext)
    }
    val cleanRating = RatingSanitizer.format(details.rating)
    val resumeFraction = if (durationMs > 0 && resumeMs > 10_000) {
        (resumeMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else null
    val canResume = resumeMs > 10_000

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
            DetailPillButton(
                text = if (canResume && !compact) Ar.resumeFrom(formatDuration(resumeMs)) else Ar.play,
                icon = Ic.Play,
                primary = true,
                screenKey = screenKey,
                focusKey = if (compact) "movie_sticky_play_btn" else "movie_play_btn",
                isDefaultEntry = !compact,
                onClick = { onPlay(PlayRequest(listOf(item), 0, initialPositionMs = resumeMs)) },
            )
            if (canResume && !compact) {
                DetailPillButton(
                    text = Ar.fromStart,
                    icon = Ic.Refresh,
                    primary = false,
                    screenKey = screenKey,
                    focusKey = "movie_from_start_btn",
                    onClick = { onPlay(PlayRequest(listOf(item), 0, fromStart = true)) },
                )
            }
            if (compact) {
                DetailCircleIconButton(
                    icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                    description = if (isFavorite) "في قائمتي" else "+ قائمتي",
                    active = isFavorite,
                    screenKey = screenKey,
                    focusKey = "movie_fav_icon_btn",
                    onClick = onToggleFavorite,
                )
            } else {
                DetailPillButton(
                    text = if (isFavorite) "في قائمتي" else "+ قائمتي",
                    icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                    primary = false,
                    screenKey = screenKey,
                    focusKey = "movie_fav_btn",
                    onClick = onToggleFavorite,
                )
            }
            DetailCircleIconButton(
                icon = Ic.Refresh,
                description = Ar.refreshData,
                active = refreshingMetadata,
                screenKey = screenKey,
                focusKey = if (compact) "movie_sticky_refresh_btn" else "movie_refresh_btn",
                onClick = onRefresh,
            )
            if (isAdmin) {
                DetailCircleIconButton(
                    icon = if (isAdminLocked) Ic.Lock else Ic.Tune,
                    description = if (isAdminLocked) "تعديل الأدمن (مقفل)" else "تعديل الأدمن",
                    active = isAdminLocked,
                    screenKey = screenKey,
                    focusKey = if (compact) "movie_sticky_admin_btn" else "movie_admin_edit_btn",
                    onClick = onOpenAdminEdit,
                )
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            topBar()
            // الشريط المنكمش الثابت عند التمرير (يختفي البوستر والخلفية ويبقى الاسم + الشارات + الأزرار)
            androidx.compose.animation.AnimatedVisibility(visible = showStickyBar && spec.deviceClass == DetailDeviceClass.PHONE_PORTRAIT) {
                DetailStickyCompactBar(
                    title = details.name,
                    rating = cleanRating,
                    year = details.year,
                    quality = qualityOf(details.name),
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
                // أ. البانر الرئيسي الموسّع (الشارات والاسم الفاخر يميناً + بوستر الاشتراك يساراً)
                item(key = "movie_hero_expanded") {
                    DetailHeroExpanded(
                        title = details.name,
                        posterUrl = activePoster,
                        rating = cleanRating,
                        year = details.year,
                        duration = details.duration,
                        genre = details.genre,
                        quality = qualityOf(details.name),
                        spec = spec,
                        resumeFraction = resumeFraction,
                    ) {
                        renderActions(spec.compactActions)
                    }
                }

                // ب. بطاقة بوسترات الفيلم الزجاجية
                if (posterList.size > 1) {
                    item(key = "movie_alt_posters") {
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
                                DotTitle("بوسترات الفيلم", Palette.Royal, fontSize = 15.sp)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(horizontal = 2.dp),
                                ) {
                                    itemsIndexed(posterList.take(10), key = { idx, url -> "${url}_$idx" }) { idx, url ->
                                        val selected = idx == selectedPosterIndex
                                        val thumbShape = RoundedCornerShape(10.dp)
                                        val interaction = remember { MutableInteractionSource() }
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
                                            RemoteImage(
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

                // ج. الانقسام 70% يمين (القصة + الممثلين + الإخراج) / 30% يسار (بيانات IMDb/TMDB)
                item(key = "movie_main_split") {
                    val hasMeta = details.genre.isNotBlank() || details.year.isNotBlank() ||
                        details.duration.isNotBlank() || cleanRating.isNotBlank()

                    val primaryColumn: @Composable (Modifier) -> Unit = { mod ->
                        Column(mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DetailGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                padding = 16.dp,
                            ) {
                                AiStoryPlotSection(
                                    plot = details.plot,
                                    emptyLabel = "لا توجد قصة متاحة لهذا الفيلم.",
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
                                        MovieDetailRow(Ar.cast, details.cast)
                                    }
                                }
                            }

                            if (details.director.isNotBlank()) {
                                DetailGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    padding = 16.dp,
                                ) {
                                    MovieDetailRow(Ar.director, details.director)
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
                                    if (cleanRating.isNotBlank()) MovieDetailRow("التقييم", "★ $cleanRating")
                                    if (details.year.isNotBlank()) MovieDetailRow("السنة", details.year)
                                    if (details.duration.isNotBlank()) MovieDetailRow("المدة", details.duration)
                                    if (details.genre.isNotBlank()) MovieDetailRow("التصنيف", details.genre)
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

                // د. صف واحد: أفلام مقترحة من نفس تصنيف الاشتراك
                if (suggestedItems.isNotEmpty()) {
                    item(key = "movie_suggested_row") {
                        DetailSuggestedRow(
                            title = "أفلام مقترحة",
                            items = suggestedItems,
                            cardWidth = spec.suggestedCardWidth,
                            onSelect = { poster -> onOpenMovie(poster.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieHeroBackdrop(
    backdropUrl: String,
    fallbackPoster: String,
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
                val primaryImage = backdropUrl.ifBlank { fallbackPoster }
                val isPortraitOnly = backdropUrl.isBlank() || backdropUrl == fallbackPoster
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
private fun MovieHeroInfoBlock(
    screenKey: String,
    details: MovieDetails,
    resumeMs: Long,
    durationMs: Long,
    isFavorite: Boolean,
    refreshingMetadata: Boolean,
    isAdmin: Boolean,
    isAdminLocked: Boolean,
    item: PlayItem,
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
            if (details.ext.isNotBlank()) {
                Tag(details.ext.uppercase(), Palette.TextDim, fontSize = 10.sp)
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
            val primaryGenre = details.genre.substringBefore(",").substringBefore("،").trim()
            if (primaryGenre.isNotBlank()) add(primaryGenre)
            if (details.duration.isNotBlank()) add(details.duration)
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

        if (resumeMs > 10_000 && durationMs > 0) {
            ProgressLine(
                fraction = (resumeMs.toFloat() / durationMs).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(0.7f),
                height = 4.dp,
            )
        }

        Spacer(Modifier.height(2.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val canResume = resumeMs > 10_000
            DetailPillButton(
                text = if (canResume) Ar.resumeFrom(formatDuration(resumeMs)) else Ar.play,
                icon = Ic.Play,
                primary = true,
                screenKey = screenKey,
                focusKey = "movie_play_btn",
                isDefaultEntry = true,
                onClick = { onPlay(PlayRequest(listOf(item), 0, initialPositionMs = resumeMs)) },
            )
            if (canResume) {
                DetailPillButton(
                    text = Ar.fromStart,
                    icon = Ic.Refresh,
                    primary = false,
                    screenKey = screenKey,
                    focusKey = "movie_from_start_btn",
                    onClick = { onPlay(PlayRequest(listOf(item), 0, fromStart = true)) },
                )
            }
            DetailPillButton(
                text = if (isFavorite) "في قائمتي" else "+ قائمتي",
                icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                primary = false,
                screenKey = screenKey,
                focusKey = "movie_fav_btn",
                onClick = onToggleFavorite,
            )
            DetailCircleIconButton(
                icon = Ic.Refresh,
                description = Ar.refreshData,
                active = refreshingMetadata,
                screenKey = screenKey,
                focusKey = "movie_refresh_btn",
                onClick = onRefresh,
            )
            if (isAdmin) {
                DetailCircleIconButton(
                    icon = if (isAdminLocked) Ic.Lock else Ic.Tune,
                    description = if (isAdminLocked) "تعديل الأدمن (مقفل)" else "تعديل الأدمن",
                    active = isAdminLocked,
                    screenKey = screenKey,
                    focusKey = "movie_admin_edit_btn",
                    onClick = onOpenAdminEdit,
                )
            }
        }
    }
}

@Composable
private fun MovieDetailRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Palette.Glow,
            modifier = Modifier.width(88.dp),
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = Palette.Text,
            modifier = Modifier.weight(1f),
        )
    }
}
