package com.saydlawy.sahab.ui.home
import androidx.compose.foundation.border
import coil3.request.crossfade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import com.saydlawy.sahab.data.DEFAULT_VOD_EXT
import com.saydlawy.sahab.data.forAccount
import com.saydlawy.sahab.data.HomeChannelsLayout
import com.saydlawy.sahab.data.HomeChannelsSource
import com.saydlawy.sahab.data.Kind
import com.saydlawy.sahab.data.PlayItem
import com.saydlawy.sahab.data.PlayRequest
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.LocalContainer
import com.saydlawy.sahab.ui.LocalDisplayMode
import com.saydlawy.sahab.ui.Routes
import com.saydlawy.sahab.ui.appViewModel
import com.saydlawy.sahab.ui.components.GlassCard
import com.saydlawy.sahab.ui.components.SahabTopBar
import com.saydlawy.sahab.ui.focus.LocalFocusNavigation
import com.saydlawy.sahab.ui.focus.rememberRestorableLazyListState
import com.saydlawy.sahab.ui.home.components.TrendingMoviesSection
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.ui.theme.LocalThemeCustomization
import com.saydlawy.sahab.ui.theme.LocalThemePreferences
import com.saydlawy.sahab.ui.theme.isVisible
import com.saydlawy.sahab.util.Ar
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onOpen: (String) -> Unit,
    onPlay: (PlayRequest) -> Unit,
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: HomeViewModel = appViewModel { HomeViewModel(it, context.applicationContext) }
    val homeState by vm.state.collectAsStateWithLifecycle()
    val focusNav = LocalFocusNavigation.current
    val themeCustomization = LocalThemeCustomization.current
    val activeThemeId = LocalThemePreferences.current.selectedThemeId

    val activeAccountId by container.prefs.activeAccountId.collectAsStateWithLifecycle(
        initialValue = container.prefs.currentActiveAccountId(),
    )
    val allRecents by container.prefs.recents.collectAsStateWithLifecycle(initialValue = emptyList())
    val allFavorites by container.prefs.favorites.collectAsStateWithLifecycle(initialValue = emptyList())
    val recents = remember(allRecents, activeAccountId) { allRecents.forAccount(activeAccountId) }
    val favorites = remember(allFavorites, activeAccountId) { allFavorites.forAccount(activeAccountId) }
    val showRecents by container.prefs.showRecents.collectAsStateWithLifecycle(initialValue = true)
    val showLiveChannels by container.prefs.showLiveChannelsOnHome.collectAsStateWithLifecycle(initialValue = true)
    val showRecommended by container.prefs.showRecommendedOnHome.collectAsStateWithLifecycle(initialValue = true)
    val showQuickCategories by container.prefs.showQuickCategoriesOnHome.collectAsStateWithLifecycle(initialValue = true)

    val homeChannelsLayout by container.prefs.homeChannelsLayout.collectAsStateWithLifecycle(
        initialValue = HomeChannelsLayout.CAROUSEL,
    )
    val homeChannelsSource by container.prefs.homeChannelsSource.collectAsStateWithLifecycle(
        initialValue = HomeChannelsSource.AUTO,
    )
    val homeChannelsCategoryId by container.prefs.homeChannelsCategoryId.collectAsStateWithLifecycle(
        initialValue = "",
    )
    val homeCustomChannelIds by container.prefs.homeCustomChannelIds.collectAsStateWithLifecycle(
        initialValue = emptySet(),
    )

    val featuredChannels = homeState.featuredChannels
    val trendingMovies = homeState.trendingMovies

    LaunchedEffect(
        container.repo.account,
        homeChannelsSource,
        homeChannelsCategoryId,
        homeCustomChannelIds,
        favorites,
    ) {
        vm.refreshFeaturedChannels(
            source = homeChannelsSource,
            categoryId = homeChannelsCategoryId,
            customIds = homeCustomChannelIds,
            favorites = favorites,
        )
    }

    LaunchedEffect(container.repo.account) {
        vm.refreshTrendingMovies()
    }

    val continueWatchingItems = remember(recents, trendingMovies) {
        if (recents.isNotEmpty()) {
            recents.take(10).mapIndexed { idx, item ->
                val rawProgress = if (item.durationMs > 0) {
                    (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0.08f, 0.96f)
                } else {
                    0f
                }
                val itemFocusKey = "home_recent_${item.kind}_${item.id}_$idx"
                ContinueCardModel(
                    id = itemFocusKey,
                    title = item.title,
                    subtitle = item.subtitle.ifBlank { Ar.kindLabel(item.kind) },
                    imageUrl = item.icon,
                    progress = rawProgress,
                    onClick = {
                        focusNav.markNavigateFrom(Routes.HOME, itemFocusKey)
                        when (item.kind) {
                            Kind.LIVE -> onPlay(
                                PlayRequest(
                                    listOf(PlayItem(Kind.LIVE, item.id, item.title, icon = item.icon, url = item.url)),
                                    0,
                                ),
                            )
                            Kind.MOVIE -> onPlay(
                                PlayRequest(
                                    listOf(
                                        PlayItem(
                                            Kind.MOVIE,
                                            item.id,
                                            item.title,
                                            subtitle = item.subtitle,
                                            icon = item.icon,
                                            ext = item.ext.ifBlank { DEFAULT_VOD_EXT },
                                        ),
                                    ),
                                    startIndex = 0,
                                    fromStart = false,
                                    initialPositionMs = item.positionMs,
                                ),
                            )
                            Kind.EPISODE -> onPlay(
                                PlayRequest(
                                    listOf(
                                        PlayItem(
                                            Kind.EPISODE,
                                            item.id,
                                            item.title,
                                            subtitle = item.subtitle,
                                            icon = item.icon,
                                            ext = item.ext,
                                            groupId = item.groupId,
                                        ),
                                    ),
                                    startIndex = 0,
                                    fromStart = false,
                                    initialPositionMs = item.positionMs,
                                ),
                            )
                            else -> onOpen(Routes.series(item.id))
                        }
                    },
                )
            }
        } else {
            emptyList()
        }
    }

    val currentDisplayMode = LocalDisplayMode.current
    val isTvOrTablet = currentDisplayMode == DisplayMode.TABLET_OR_TV
    val mainFeedState = rememberRestorableLazyListState("home_main_vertical_feed")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Palette.CinematicBg,
                        Palette.CinematicBgSecondary,
                        Palette.CinematicBg,
                    ),
                ),
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // A. Top Navigation Bar (RTL)
            SahabTopBar(current = Routes.HOME)

            // Main scrollable vertical feed with preserved scroll & focus state
            LazyColumn(
                state = mainFeedState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(if (isTvOrTablet) 14.dp else 12.dp),
            ) {
                val sectionDefaultOrder = listOf(
                    "section_continue_watching", "section_live_channels", "section_trending_movies",
                    "section_quick_categories",
                )
                val orderedHomeSections = when (themeCustomization.componentPlacement["home_sections"]) {
                    "live_first" -> listOf("section_live_channels", "section_continue_watching", "section_trending_movies", "section_quick_categories")
                    "movies_first" -> listOf("section_trending_movies", "section_continue_watching", "section_live_channels", "section_quick_categories")
                    else -> sectionDefaultOrder
                }
                val visibleHomeSections = orderedHomeSections.filter { section ->
                    when (section) {
                        "section_continue_watching" -> showRecents && themeCustomization.isVisible("home_continue") && continueWatchingItems.isNotEmpty()
                        "section_live_channels" -> showLiveChannels && themeCustomization.isVisible("home_live_channels")
                        "section_trending_movies" -> showRecommended && themeCustomization.isVisible("home_recommendations")
                        "section_quick_categories" -> showQuickCategories && themeCustomization.isVisible("home_categories")
                        else -> false
                    }
                }
                if (activeThemeId == "dynamic_bento" && themeCustomization.isVisible("home_highlights")) {
                    item(key = "bento_home_highlights") {
                        BentoHomeHighlights(
                            vertical = LocalDisplayMode.current == DisplayMode.PHONE_PORTRAIT,
                            channelCount = featuredChannels.size,
                            movieCount = trendingMovies.size,
                            placement = themeCustomization.componentPlacement["home_highlights"] ?: "start",
                            onLive = { onOpen(Routes.LIVE) },
                            onMovies = { onOpen(Routes.MOVIES) },
                            onSeries = { onOpen(Routes.SERIES) },
                        )
                    }
                }
                if (activeThemeId == "oled_cinema" && themeCustomization.isVisible("home_spotlight") && currentDisplayMode != DisplayMode.PHONE_LANDSCAPE) {
                    trendingMovies.firstOrNull()?.let { spotlight ->
                        item(key = "oled_home_spotlight") {
                            val spotlightArt = spotlight.backdropUrl.ifBlank { spotlight.posterUrl }
                            OledHomeSpotlight(
                                title = spotlight.titleAr,
                                subtitle = spotlight.year,
                                imageUrl = spotlightArt,
                                compact = LocalDisplayMode.current == DisplayMode.PHONE_PORTRAIT,
                                onClick = { onOpen(Routes.movie(spotlight.novaStreamId.ifEmpty { spotlight.sahabId })) },
                            )
                        }
                    }
                }

                items(visibleHomeSections, key = { it }) { section ->
                    val isDefaultSection = section == visibleHomeSections.firstOrNull()
                    when (section) {
                        "section_continue_watching" -> ContinueWatchingSection(
                            items = continueWatchingItems,
                            hasRealRecents = recents.isNotEmpty(),
                            hasDefaultEntry = isDefaultSection,
                            onClearRecents = { scope.launch { container.prefs.clearRecentsForAccount(activeAccountId) } },
                        )
                        "section_live_channels" -> FeaturedChannelsSection(
                            layout = homeChannelsLayout,
                            channels = featuredChannels,
                            onPlay = onPlay,
                            onSeeAll = {
                                focusNav.markNavigateFrom(Routes.HOME, "home_live_see_all")
                                onOpen(Routes.LIVE)
                            },
                            hasDefaultEntry = isDefaultSection,
                        )
                        "section_trending_movies" -> TrendingMoviesSection(
                            movies = trendingMovies,
                            title = "أفلام مختارة",
                            onMovieClick = { movie -> onOpen(Routes.movie(movie.novaStreamId.ifEmpty { movie.sahabId })) },
                            hasDefaultEntry = isDefaultSection,
                        )
                        "section_quick_categories" -> QuickCategoriesSection(
                            onOpenLive = { focusNav.markNavigateFrom(Routes.HOME, "home_quick_live"); onOpen(Routes.LIVE) },
                            onOpenMovies = { focusNav.markNavigateFrom(Routes.HOME, "home_quick_movies"); onOpen(Routes.MOVIES) },
                            onOpenSeries = { focusNav.markNavigateFrom(Routes.HOME, "home_quick_series"); onOpen(Routes.SERIES) },
                            hasDefaultEntry = isDefaultSection,
                        )
                        else -> Unit
                    }
                }
            }
        }
    }
}

internal data class ContinueCardModel(
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val progress: Float,
    val onClick: () -> Unit,
)

@Composable
private fun BentoHomeHighlights(
    vertical: Boolean,
    channelCount: Int,
    movieCount: Int,
    placement: String,
    onLive: () -> Unit,
    onMovies: () -> Unit,
    onSeries: () -> Unit,
) {
    val live = Triple("البث المباشر", "$channelCount قناة", onLive)
    val movies = Triple("أفلام مقترحة", "$movieCount عملاً", onMovies)
    val series = Triple("المسلسلات", "تصفح المكتبة", onSeries)
    val highlights = when (placement) {
        "center" -> listOf(movies, live, series)
        "end" -> listOf(series, movies, live)
        else -> listOf(live, movies, series)
    }
    if (vertical) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            highlights.forEach { (title, subtitle, action) -> BentoHighlightCard(title, subtitle, action, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            highlights.forEach { (title, subtitle, action) ->
                BentoHighlightCard(title, subtitle, action, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BentoHighlightCard(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val compact = com.saydlawy.sahab.ui.LocalDisplayMode.current == com.saydlawy.sahab.ui.DisplayMode.PHONE_PORTRAIT
    GlassCard(onClick = onClick, modifier = modifier.height(if (compact) 76.dp else 104.dp)) { focused ->
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, color = if (focused) Palette.FocusCyan else Palette.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(subtitle, color = Palette.TextDim, fontSize = 12.sp)
        }
    }
}

@Composable
private fun OledHomeSpotlight(
    title: String,
    subtitle: String,
    imageUrl: String,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val bannerHeight = if (compact) 186.dp else 264.dp
    val shape = RoundedCornerShape(20.dp)
    GlassCard(
        onClick = onClick,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(bannerHeight),
    ) { focused ->
        val context = LocalContext.current
        val request = remember(context, imageUrl) {
            ImageRequest.Builder(context)
                .data(imageUrl)
                .crossfade(true)
                .build()
        }
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Palette.CardSurface)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Palette.FocusCyan else Palette.GlassBorder,
                    shape = shape,
                ),
        ) {
            AsyncImage(
                model = request,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.45f to Color.Black.copy(alpha = 0.25f),
                            1.0f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 16.dp else 22.dp, vertical = if (compact) 14.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "مقترح لك",
                    color = Palette.FocusCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = if (compact) 18.sp else 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = Palette.TextDim,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

