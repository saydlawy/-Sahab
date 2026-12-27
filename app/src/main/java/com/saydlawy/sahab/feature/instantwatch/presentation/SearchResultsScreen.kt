package com.saydlawy.sahab.feature.instantwatch.presentation

import com.saydlawy.sahab.ui.theme.Palette
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaType
import com.saydlawy.sahab.feature.instantwatch.data.TmdbCatalog
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import java.util.Locale

@Composable
fun SearchResultsScreen(
    query: String,
    results: List<InstantMediaItem>,
    onSelect: (InstantMediaItem) -> Unit,
    onBack: () -> Unit,
    people: List<Pair<Int, String>> = emptyList(),
    onSelectPerson: (Int, String) -> Unit = { _, _ -> },
    addonResults: List<AddonCatalogItem> = emptyList(),
    onSelectAddonItem: (AddonCatalogItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val config = LocalConfiguration.current
    val horizontalPad = if (config.screenWidthDp >= 840) 24.dp else 16.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg)
            .padding(horizontal = horizontalPad, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        text = "→ رجوع",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "نتائج البحث (${results.size + addonResults.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "اختر العمل المطلوب لـ: $query",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (people.isNotEmpty()) {
            Text(
                text = "ممثلون ومخرجون (${people.size}) — اضغط لفتح كل الأعمال",
                color = Palette.FocusCyan,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(people, key = { it.first }) { (personId, personName) ->
                    var pFocused by remember { mutableStateOf(false) }
                    Surface(
                        color = if (pFocused) Palette.Royal else Palette.CardSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .border(
                                width = if (pFocused) 2.dp else 1.dp,
                                color = if (pFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .onFocusChanged { pFocused = it.isFocused }
                            .clickable { onSelectPerson(personId, personName) },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "👤 $personName",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        val cardWidth = if (config.screenWidthDp >= 840) 216.dp else 184.dp
        val groupedAddons = remember(addonResults) {
            addonResults
                .groupBy { it.addonId.ifBlank { it.addonName.ifBlank { "إضافة" } } }
                .values
                .filter { it.isNotEmpty() }
                .map { group ->
                    val label = group.first().addonName.ifBlank { group.first().addonId.ifBlank { "إضافة" } }
                    label to group
                }
        }

        if (results.isEmpty() && people.isEmpty() && groupedAddons.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "لا توجد نتائج مطابقة لـ \"$query\"",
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
                if (results.isNotEmpty()) {
                    item(key = "tmdb_search_row") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "TMDB (${results.size})",
                                color = Palette.FocusCyan,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(results, key = { it.contentKey }) { item ->
                                    HorizontalTmdbSearchCard(
                                        item = item,
                                        cardWidth = cardWidth,
                                        onClick = { onSelect(item) },
                                    )
                                }
                            }
                        }
                    }
                }

                groupedAddons.forEach { (addonLabel, groupItems) ->
                    item(key = "addon_search_row_$addonLabel") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "$addonLabel (${groupItems.size})",
                                color = Palette.Gold,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(groupItems, key = { "${it.addonId}_${it.type}_${it.id}" }) { item ->
                                    HorizontalAddonSearchCard(
                                        item = item,
                                        cardWidth = cardWidth,
                                        onClick = { onSelectAddonItem(item) },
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
private fun HorizontalTmdbSearchCard(
    item: InstantMediaItem,
    cardWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val imageUrl = item.backdropUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl

    Column(
        modifier = Modifier
            .width(cardWidth)
            .scale(if (isFocused) 1.04f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.CardSurface)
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
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Surface(
                color = if (item.mediaType == InstantMediaType.TV) Palette.Royal.copy(alpha = 0.88f) else Palette.FocusCyan.copy(alpha = 0.88f),
                shape = RoundedCornerShape(bottomEnd = 8.dp),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                Text(
                    text = if (item.mediaType == InstantMediaType.TV) "مسلسل" else "فيلم",
                    color = if (item.mediaType == InstantMediaType.TV) Color.White else Palette.CinematicBg,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
            item.releaseYear?.let { year ->
                Text(
                    text = "$year",
                    color = Palette.TextDim,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HorizontalAddonSearchCard(
    item: AddonCatalogItem,
    cardWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(cardWidth)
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
                .aspectRatio(2f / 3f)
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
                    color = Palette.CinematicBg.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(bottomStart = 8.dp),
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Text(
                        text = "★ ${String.format(Locale.US, "%.1f", score)}",
                        color = Palette.Gold,
                        fontSize = 11.sp,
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
