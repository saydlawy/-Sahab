package com.saydlawy.sahab.ui.browse.layouts.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saydlawy.sahab.data.Poster
import com.saydlawy.sahab.data.RecentItem
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.LocalDisplayMode
import com.saydlawy.sahab.ui.LocalIsTv
import com.saydlawy.sahab.ui.browse.ALL_CAT_ID
import com.saydlawy.sahab.ui.browse.BrowseLayoutCallbacks
import com.saydlawy.sahab.ui.browse.BrowseUiState
import com.saydlawy.sahab.ui.browse.FAV_CAT_ID
import com.saydlawy.sahab.ui.browse.FocusedPosterDetails
import com.saydlawy.sahab.ui.browse.RECENTS_CAT_ID
import com.saydlawy.sahab.ui.components.DotTitle
import com.saydlawy.sahab.ui.components.Ic
import com.saydlawy.sahab.ui.components.MessageBox
import com.saydlawy.sahab.ui.components.PosterCard
import com.saydlawy.sahab.ui.components.SkeletonGrid
import com.saydlawy.sahab.ui.components.qualityOf
import com.saydlawy.sahab.ui.focus.rememberRestorableLazyListState
import com.saydlawy.sahab.ui.focus.restorableFocus
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.util.Ar
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun CinemaBrowseLayout(
    route: String,
    series: Boolean,
    state: BrowseUiState,
    focusedDetailsFlow: StateFlow<FocusedPosterDetails?>,
    items: List<Poster>,
    favoriteIds: Set<String>,
    screenRecents: List<RecentItem>,
    listState: LazyListState = rememberRestorableLazyListState("${route}_cinema_feed"),
    gridState: LazyGridState,
    callbacks: BrowseLayoutCallbacks,
) {
    val isTv = LocalIsTv.current
    val displayMode = LocalDisplayMode.current
    val focusedDetails by focusedDetailsFlow.collectAsStateWithLifecycle()

    val isHomeView = (state.selectedId == null || state.selectedId == ALL_CAT_ID) && state.query.isBlank()
    val heroPool = remember(isHomeView, state.selectedId, state.featuredHeroItems, state.categoryGroups, items) {
        when {
            !isHomeView -> items.take(8)
            state.featuredHeroItems.isNotEmpty() -> state.featuredHeroItems
            state.categoryGroups.isNotEmpty() -> state.categoryGroups.first().posters.take(8)
            else -> items.take(8)
        }
    }
    var heroIndex by remember(state.selectedId, heroPool.size) { mutableIntStateOf(0) }
    val heroPoster = heroPool.getOrNull(heroIndex.coerceIn(0, (heroPool.size - 1).coerceAtLeast(0)))

    LaunchedEffect(heroPoster?.id) {
        heroPoster?.let(callbacks.onPosterFocused)
    }

    val sideListState = rememberRestorableLazyListState("${route}_cinema_cats")
    val tabsListState = rememberRestorableLazyListState("${route}_cinema_tabs")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        val useTopTabs = !isTv && maxWidth < 600.dp
        val sideWidth = when {
            isTv -> 196.dp
            displayMode == DisplayMode.TABLET_OR_TV -> 176.dp
            else -> 150.dp
        }
        val cardWidth = if (isTv) 128.dp else 112.dp
        val gridMinCell = if (isTv) 134.dp else 108.dp
        val bannerHeight = if (useTopTabs) {
            (maxHeight * 0.28f).coerceIn(185.dp, 235.dp)
        } else {
            (maxHeight * 0.34f).coerceIn(175.dp, 245.dp)
        }

        if (useTopTabs) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                com.saydlawy.sahab.ui.components.SearchBox(
                    value = state.query,
                    onValueChange = callbacks.onQuery,
                    placeholder = Ar.searchTitles,
                    modifier = Modifier.fillMaxWidth(),
                )
                // شريط تصنيفات أفقي قابل للتمرير في الهاتف العمودي
                LazyRow(
                    state = tabsListState,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                ) {
                    item(key = ALL_CAT_ID) {
                        CinemaCategoryTab(
                            label = Ar.all,
                            selected = state.selectedId == null || state.selectedId == ALL_CAT_ID,
                            onClick = { callbacks.onSelectCategory(ALL_CAT_ID) },
                            icon = Ic.Home,
                        )
                    }
                    if (screenRecents.isNotEmpty()) {
                        item(key = RECENTS_CAT_ID) {
                            CinemaCategoryTab(
                                label = Ar.continueWatching,
                                selected = state.selectedId == RECENTS_CAT_ID,
                                onClick = { callbacks.onSelectCategory(RECENTS_CAT_ID) },
                                count = screenRecents.size,
                                icon = Ic.Clock,
                                iconTint = Palette.Gold,
                            )
                        }
                    }
                    item(key = FAV_CAT_ID) {
                        CinemaCategoryTab(
                            label = Ar.favorites,
                            selected = state.selectedId == FAV_CAT_ID,
                            onClick = { callbacks.onSelectCategory(FAV_CAT_ID) },
                            count = favoriteIds.size.takeIf { it > 0 },
                            icon = Ic.HeartOutline,
                            iconTint = Palette.Glow,
                        )
                    }
                    items(state.categories, key = { it.id }) { cat ->
                        CinemaCategoryTab(
                            label = cat.name,
                            selected = state.selectedId == cat.id,
                            onClick = { callbacks.onSelectCategory(cat.id) },
                        )
                    }
                }

                CinemaMainContent(
                    route = route,
                    state = state,
                    isHomeView = isHomeView,
                    heroPoster = heroPoster,
                    focusedDetails = focusedDetails,
                    canCycleHero = heroPool.size > 1,
                    onPrevHero = { heroIndex = (heroIndex - 1 + heroPool.size) % heroPool.size },
                    onNextHero = { heroIndex = (heroIndex + 1) % heroPool.size },
                    items = items,
                    favoriteIds = favoriteIds,
                    listState = listState,
                    gridState = gridState,
                    bannerHeight = bannerHeight,
                    cardWidth = cardWidth,
                    gridMinCell = gridMinCell,
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // العمود الجانبي الزجاجي على يمين الشاشة (RTL Start) للتلفاز والوضع الأفقي
                LazyColumn(
                    state = sideListState,
                    modifier = Modifier
                        .width(sideWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF10131A).copy(alpha = 0.78f))
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                        .focusRestorer(),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(key = "cinema_search_box") {
                        com.saydlawy.sahab.ui.components.SearchBox(
                            value = state.query,
                            onValueChange = callbacks.onQuery,
                            placeholder = Ar.searchTitles,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        )
                    }
                    item(key = ALL_CAT_ID) {
                        CinemaCategoryItem(
                            label = Ar.all,
                            selected = state.selectedId == null || state.selectedId == ALL_CAT_ID,
                            onClick = { callbacks.onSelectCategory(ALL_CAT_ID) },
                            icon = Ic.Home,
                            modifier = Modifier.restorableFocus(route, "cinema_cat_$ALL_CAT_ID"),
                        )
                    }
                    if (screenRecents.isNotEmpty()) {
                        item(key = RECENTS_CAT_ID) {
                            CinemaCategoryItem(
                                label = Ar.continueWatching,
                                selected = state.selectedId == RECENTS_CAT_ID,
                                onClick = { callbacks.onSelectCategory(RECENTS_CAT_ID) },
                                count = screenRecents.size,
                                icon = Ic.Clock,
                                iconTint = Palette.Gold,
                                modifier = Modifier.restorableFocus(route, "cinema_cat_$RECENTS_CAT_ID"),
                            )
                        }
                    }
                    item(key = FAV_CAT_ID) {
                        CinemaCategoryItem(
                            label = Ar.favorites,
                            selected = state.selectedId == FAV_CAT_ID,
                            onClick = { callbacks.onSelectCategory(FAV_CAT_ID) },
                            count = favoriteIds.size.takeIf { it > 0 },
                            icon = Ic.HeartOutline,
                            iconTint = Palette.Glow,
                            modifier = Modifier.restorableFocus(route, "cinema_cat_$FAV_CAT_ID"),
                        )
                    }
                    items(state.categories, key = { it.id }) { cat ->
                        CinemaCategoryItem(
                            label = cat.name,
                            selected = state.selectedId == cat.id,
                            onClick = { callbacks.onSelectCategory(cat.id) },
                            modifier = Modifier.restorableFocus(route, "cinema_cat_${cat.id}"),
                        )
                    }
                }

                CinemaMainContent(
                    route = route,
                    state = state,
                    isHomeView = isHomeView,
                    heroPoster = heroPoster,
                    focusedDetails = focusedDetails,
                    canCycleHero = heroPool.size > 1,
                    onPrevHero = { heroIndex = (heroIndex - 1 + heroPool.size) % heroPool.size },
                    onNextHero = { heroIndex = (heroIndex + 1) % heroPool.size },
                    items = items,
                    favoriteIds = favoriteIds,
                    listState = listState,
                    gridState = gridState,
                    bannerHeight = bannerHeight,
                    cardWidth = cardWidth,
                    gridMinCell = gridMinCell,
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun CinemaMainContent(
    route: String,
    state: BrowseUiState,
    isHomeView: Boolean,
    heroPoster: Poster?,
    focusedDetails: FocusedPosterDetails?,
    canCycleHero: Boolean,
    onPrevHero: () -> Unit,
    onNextHero: () -> Unit,
    items: List<Poster>,
    favoriteIds: Set<String>,
    listState: LazyListState,
    gridState: LazyGridState,
    bannerHeight: Dp,
    cardWidth: Dp,
    gridMinCell: Dp,
    callbacks: BrowseLayoutCallbacks,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when {
            state.busy && items.isEmpty() && state.categoryGroups.isEmpty() ->
                SkeletonGrid(columnWidth = gridMinCell)
            !isHomeView -> {
                if (items.isEmpty()) {
                    MessageBox(
                        message = state.error ?: "لا توجد نتائج",
                        actionLabel = Ar.retry,
                        onAction = callbacks.onRetry,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = gridMinCell),
                        state = gridState,
                        modifier = Modifier.fillMaxSize().focusRestorer(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (heroPoster != null) {
                            item(key = "cinema_hero_grid", span = { GridItemSpan(maxLineSpan) }) {
                                CinemaHeroBanner(
                                    poster = heroPoster,
                                    details = focusedDetails,
                                    onOpen = { callbacks.onOpenPoster(heroPoster) },
                                    onToggleFavorite = { callbacks.onToggleFavorite(heroPoster) },
                                    isFavorite = heroPoster.id in favoriteIds,
                                    canCycle = canCycleHero,
                                    onPrevHero = onPrevHero,
                                    onNextHero = onNextHero,
                                    modifier = Modifier.height(bannerHeight),
                                )
                            }
                        }
                        itemsIndexed(items, key = { _, p -> p.id }) { index, poster ->
                            val itemKey = "cinema_grid_${poster.id}"
                            PosterCard(
                                title = poster.name,
                                imageUrl = poster.image,
                                fallbackImageUrl = poster.fallbackImage,
                                badge = poster.rating,
                                quality = qualityOf(poster.name),
                                subtitle = poster.year,
                                genre = poster.genre,
                                onClick = { callbacks.onOpenPosterWithKey(poster, itemKey) },
                                onLongClick = { callbacks.onToggleFavorite(poster) },
                                modifier = Modifier.restorableFocus(
                                    screenKey = route,
                                    itemKey = itemKey,
                                    isDefaultEntry = index == 0,
                                ),
                            )
                        }
                    }
                }
            }
            else -> {
                val groups = state.categoryGroups
                if (groups.isEmpty() && items.isEmpty()) {
                    MessageBox(
                        message = state.error ?: "لا توجد نتائج",
                        actionLabel = Ar.retry,
                        onAction = callbacks.onRetry,
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().focusRestorer(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (heroPoster != null) {
                            item(key = "cinema_hero_home") {
                                CinemaHeroBanner(
                                    poster = heroPoster,
                                    details = focusedDetails,
                                    onOpen = { callbacks.onOpenPoster(heroPoster) },
                                    onToggleFavorite = { callbacks.onToggleFavorite(heroPoster) },
                                    isFavorite = heroPoster.id in favoriteIds,
                                    canCycle = canCycleHero,
                                    onPrevHero = onPrevHero,
                                    onNextHero = onNextHero,
                                    modifier = Modifier.height(bannerHeight),
                                )
                            }
                        }
                        if (groups.isNotEmpty()) {
                            itemsIndexed(groups, key = { _, g -> g.category.id }) { gIdx, group ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DotTitle(group.category.name, Palette.FocusCyan)
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth().focusRestorer(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        itemsIndexed(
                                            group.posters,
                                            key = { _, p -> "${group.category.id}_${p.id}" },
                                        ) { pIdx, poster ->
                                            val itemKey = "cinema_row_${group.category.id}_${poster.id}"
                                            PosterCard(
                                                title = poster.name,
                                                imageUrl = poster.image,
                                                fallbackImageUrl = poster.fallbackImage,
                                                badge = poster.rating,
                                                quality = qualityOf(poster.name),
                                                subtitle = poster.year,
                                                genre = poster.genre,
                                                onClick = { callbacks.onOpenPosterWithKey(poster, itemKey) },
                                                onLongClick = { callbacks.onToggleFavorite(poster) },
                                                modifier = Modifier
                                                    .width(cardWidth)
                                                    .restorableFocus(
                                                        screenKey = route,
                                                        itemKey = itemKey,
                                                        isDefaultEntry = gIdx == 0 && pIdx == 0,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            item(key = "cinema_fallback_row") {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth().focusRestorer(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    itemsIndexed(items, key = { _, p -> p.id }) { idx, poster ->
                                        val itemKey = "cinema_fb_${poster.id}"
                                        PosterCard(
                                            title = poster.name,
                                            imageUrl = poster.image,
                                            fallbackImageUrl = poster.fallbackImage,
                                            badge = poster.rating,
                                            quality = qualityOf(poster.name),
                                            subtitle = poster.year,
                                            genre = poster.genre,
                                            onClick = { callbacks.onOpenPosterWithKey(poster, itemKey) },
                                            onLongClick = { callbacks.onToggleFavorite(poster) },
                                            modifier = Modifier
                                                .width(cardWidth)
                                                .restorableFocus(
                                                    screenKey = route,
                                                    itemKey = itemKey,
                                                    isDefaultEntry = idx == 0,
                                                ),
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
}

@Composable
private fun CinemaCategoryTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
    icon: ImageVector? = null,
    iconTint: Color = Color.White.copy(alpha = 0.82f),
) {
    val bg = if (selected) Color.White.copy(alpha = 0.18f) else Color(0xFF10131A).copy(alpha = 0.78f)
    val border = if (selected) Color.White.copy(alpha = 0.40f) else Color.White.copy(alpha = 0.10f)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else iconTint,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.76f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
        if (count != null) {
            Text(
                text = count.toString(),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun CinemaCategoryItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    icon: ImageVector? = null,
    iconTint: Color = Color.White.copy(alpha = 0.82f),
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val bg = when {
        focused -> Color.White.copy(alpha = 0.18f)
        selected -> Color.White.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val borderColor = when {
        focused -> Color.White.copy(alpha = 0.85f)
        selected -> Color.White.copy(alpha = 0.22f)
        else -> Color.Transparent
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(if (focused) 1.5.dp else 1.dp, borderColor, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected || focused) Color.White else iconTint,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            color = if (selected || focused) Color.White else Color.White.copy(alpha = 0.74f),
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = count.toString(),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
