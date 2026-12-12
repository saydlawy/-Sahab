package com.saydlawy.sahab.ui.browse.layouts.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
import com.saydlawy.sahab.ui.components.SideNavItem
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
    val defaultHero = remember(state.featuredHeroItems, state.categoryGroups, items) {
        state.featuredHeroItems.firstOrNull()
            ?: state.categoryGroups.firstOrNull()?.posters?.firstOrNull()
            ?: items.firstOrNull()
    }
    val heroPoster = defaultHero

    val sideWidth = when {
        isTv -> 205.dp
        displayMode == DisplayMode.TABLET_OR_TV -> 185.dp
        else -> 132.dp
    }
    val cardWidth = if (isTv) 128.dp else 112.dp
    val gridMinCell = if (isTv) 136.dp else 114.dp
    val sideListState = rememberRestorableLazyListState("${route}_cinema_cats")

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // العمود الجانبي على يمين الشاشة (RTL Start) لتصنيفات الـ IPTV
        LazyColumn(
            state = sideListState,
            modifier = Modifier
                .width(sideWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B0F17).copy(alpha = 0.86f))
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                .focusRestorer(),
            contentPadding = PaddingValues(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = ALL_CAT_ID) {
                SideNavItem(
                    label = Ar.all,
                    selected = state.selectedId == null || state.selectedId == ALL_CAT_ID,
                    onClick = { callbacks.onSelectCategory(ALL_CAT_ID) },
                    icon = Ic.Home,
                    modifier = Modifier.restorableFocus(route, "cinema_cat_$ALL_CAT_ID"),
                )
            }
            if (screenRecents.isNotEmpty()) {
                item(key = RECENTS_CAT_ID) {
                    SideNavItem(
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
                SideNavItem(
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
                SideNavItem(
                    label = cat.name,
                    selected = state.selectedId == cat.id,
                    onClick = { callbacks.onSelectCategory(cat.id) },
                    modifier = Modifier.restorableFocus(route, "cinema_cat_${cat.id}"),
                )
            }
        }

        // الجزء الرئيسي (اليسار في RTL): البانر (30%) + الصفوف الأفقية أو الشبكة (70%)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val bannerHeight = (maxHeight * 0.30f).coerceIn(148.dp, 230.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        state.busy && items.isEmpty() && state.categoryGroups.isEmpty() -> SkeletonGrid(columnWidth = gridMinCell)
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
                                            modifier = Modifier

                                                .restorableFocus(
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
        }
    }
}
