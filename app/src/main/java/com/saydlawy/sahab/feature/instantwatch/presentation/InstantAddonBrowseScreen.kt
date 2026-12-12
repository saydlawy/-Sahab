package com.saydlawy.sahab.feature.instantwatch.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.ui.theme.Palette
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun AddonHomeSummaryRow(
    addonName: String,
    items: List<AddonCatalogItem>,
    catalogCount: Int,
    horizontalPad: Dp,
    onSelectItem: (AddonCatalogItem) -> Unit,
    onSeeMore: () -> Unit,
) {
    if (items.isEmpty()) return
    val config = LocalConfiguration.current
    val cardWidth = if (config.screenWidthDp >= 840) 216.dp else 184.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = addonName,
                    color = Palette.Gold,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$catalogCount تصنيف • ${items.size} عمل",
                    color = Palette.TextDim,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            SeeMoreChip(onClick = onSeeMore)
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(items, key = { "${it.addonId}_${it.type}_${it.id}" }) { item ->
                AddonHorizontalPosterCard(
                    item = item,
                    modifier = Modifier.width(cardWidth),
                    onClick = { onSelectItem(item) },
                )
            }
        }
    }
}

@Composable
internal fun InstantAddonCategoriesScreen(
    addonName: String,
    rows: List<AddonCatalogRow>,
    onSelectItem: (AddonCatalogItem) -> Unit,
    onSeeMoreCategory: (AddonCatalogRow) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val config = LocalConfiguration.current
    val horizontalPad = if (config.screenWidthDp >= 840) 24.dp else 14.dp
    val cardWidth = if (config.screenWidthDp >= 840) 216.dp else 184.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg)
            .padding(vertical = 12.dp),
    ) {
        AddonBrowseHeader(
            title = addonName,
            subtitle = "${rows.size} تصنيف متاح داخل الإضافة",
            horizontalPad = horizontalPad,
            onBack = onBack,
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "لا توجد تصنيفات متاحة حالياً في هذه الإضافة",
                    color = Palette.TextDim,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                rows.forEach { row ->
                    if (row.items.isNotEmpty()) {
                        item(key = "cat_row_${row.addonId}_${row.type}_${row.catalogId}_${row.id}") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = horizontalPad),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${row.title} (${row.items.size})",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    SeeMoreChip(onClick = { onSeeMoreCategory(row) })
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    items(row.items, key = { "${row.id}_${it.type}_${it.id}" }) { item ->
                                        AddonHorizontalPosterCard(
                                            item = item,
                                            modifier = Modifier.width(cardWidth),
                                            onClick = { onSelectItem(item) },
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
internal fun InstantAddonCategoryGridScreen(
    row: AddonCatalogRow,
    onSelectItem: (AddonCatalogItem) -> Unit,
    onLoadMorePage: suspend (skip: Int) -> List<AddonCatalogItem>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val config = LocalConfiguration.current
    val isTv = config.screenWidthDp >= 840
    val horizontalPad = if (isTv) 24.dp else 14.dp
    val columns = if (isTv) 4 else 2
    val scope = rememberCoroutineScope()

    var itemsList by remember(row.id) { mutableStateOf(row.items) }
    var isLoadingMore by remember(row.id) { mutableStateOf(false) }
    var hasMore by remember(row.id) { mutableStateOf(row.supportsSkip) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg)
            .padding(vertical = 12.dp),
    ) {
        AddonBrowseHeader(
            title = row.title,
            subtitle = "${row.addonName} • ${itemsList.size} عمل",
            horizontalPad = horizontalPad,
            onBack = onBack,
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (itemsList.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "لا توجد أعمال في هذا التصنيف",
                    color = Palette.TextDim,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(itemsList, key = { "${it.addonId}_${it.type}_${it.id}" }) { item ->
                    AddonHorizontalPosterCard(
                        item = item,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectItem(item) },
                    )
                }

                if (hasMore) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLoadingMore) {
                                CircularProgressIndicator(
                                    color = Palette.FocusCyan,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                Surface(
                                    color = Palette.CardSurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .border(1.dp, Palette.FocusCyan, RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch {
                                                isLoadingMore = true
                                                val extra = runCatching { onLoadMorePage(itemsList.size) }.getOrDefault(emptyList())
                                                val existingIds = itemsList.map { "${it.type}_${it.id}" }.toHashSet()
                                                val fresh = extra.filter { "${it.type}_${it.id}" !in existingIds }
                                                if (fresh.isEmpty()) {
                                                    hasMore = false
                                                } else {
                                                    itemsList = itemsList + fresh
                                                }
                                                isLoadingMore = false
                                            }
                                        },
                                ) {
                                    Text(
                                        text = "تحميل المزيد",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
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

@Composable
private fun AddonBrowseHeader(
    title: String,
    subtitle: String,
    horizontalPad: Dp,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        var backFocused by remember { mutableStateOf(false) }
        Surface(
            color = if (backFocused) Palette.Royal else Palette.CardSurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .border(
                    width = if (backFocused) 2.dp else 1.dp,
                    color = if (backFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                    shape = RoundedCornerShape(10.dp),
                )
                .onFocusChanged { backFocused = it.isFocused }
                .clickable(onClick = onBack),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "← رجوع",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = Palette.TextDim,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SeeMoreChip(onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        color = if (focused) Palette.Royal else Palette.CardSurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Palette.FocusCyan else Palette.Gold.copy(alpha = 0.6f),
                shape = RoundedCornerShape(8.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
    ) {
        Text(
            text = "شاهد المزيد ←",
            color = if (focused) Color.White else Palette.Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun AddonHorizontalPosterCard(
    item: AddonCatalogItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .scale(if (isFocused) 1.04f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.CardSurfaceElevated)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                shape = RoundedCornerShape(12.dp),
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Palette.CinematicBgSecondary),
        ) {
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            item.rating?.let { score ->
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(bottomStart = 8.dp),
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Text(
                        text = "★ ${String.format(Locale.US, "%.1f", score)}",
                        color = Palette.Gold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.releaseYear?.takeIf { it.isNotBlank() }?.let { year ->
                Text(
                    text = year,
                    color = Palette.TextDim,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}
