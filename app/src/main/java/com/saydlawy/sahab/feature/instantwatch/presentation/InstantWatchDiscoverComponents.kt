package com.saydlawy.sahab.feature.instantwatch.presentation

import com.saydlawy.sahab.ui.theme.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaType
import com.saydlawy.sahab.feature.instantwatch.local.InstantWatchHistoryEntity
import java.util.Locale

@Composable
internal fun SectionHeader(
    title: String,
    horizontalPad: Dp,
    subtitle: String? = null,
    accentColor: Color = Palette.Gold,
) {
    Column(modifier = Modifier.padding(horizontal = horizontalPad)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(accentColor),
            )
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = Palette.TextDim,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
            )
        }
    }
}

@Composable
internal fun MediaCarouselSection(
    title: String,
    items: List<InstantMediaItem>,
    horizontalPad: Dp,
    cardWidth: Dp,
    cardImageHeight: Dp,
    onSelect: (InstantMediaItem) -> Unit,
    onFocusItem: (InstantMediaItem) -> Unit,
    subtitle: String? = null,
    showRank: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            horizontalPad = horizontalPad,
            subtitle = subtitle,
            accentColor = if (showRank) Palette.FocusCyan else Palette.Gold,
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items, key = { _, it -> "${title}:${it.contentKey}" }) { index, item ->
                MediaPosterCard(
                    item = item,
                    cardWidth = cardWidth,
                    imageHeight = cardImageHeight,
                    rank = if (showRank && index < 10) index + 1 else null,
                    onClick = { onSelect(item) },
                    onFocused = { onFocusItem(item) },
                )
            }
        }
    }
}

@Composable
internal fun MediaPosterCard(
    item: InstantMediaItem,
    cardWidth: Dp,
    imageHeight: Dp,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    rank: Int? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .width(cardWidth)
            .scale(if (isFocused) 1.05f else 1f)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Palette.FocusCyan else Palette.CardSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
            )
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Palette.CardSurface),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(imageHeight)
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xEE162033)),
                            ),
                        ),
                )
                if (rank != null) {
                    Surface(
                        color = Color(0xE6FBBF24),
                        shape = RoundedCornerShape(bottomEnd = 10.dp),
                        modifier = Modifier.align(Alignment.TopStart),
                    ) {
                        Text(
                            text = "#$rank",
                            color = Palette.CinematicBg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Surface(
                    color = if (item.mediaType == InstantMediaType.TV) Color(0xDD1D4ED8) else Color(0xCC0F172A),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                ) {
                    Text(
                        text = if (item.mediaType == InstantMediaType.TV) "مسلسل" else "فيلم",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item.rating?.let { score ->
                        Text(
                            text = "★ ${String.format(Locale.US, "%.1f", score)}",
                            color = Palette.Gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    item.releaseYear?.let { year ->
                        Text(
                            text = "$year",
                            color = Palette.Text,
                            fontSize = 11.sp,
                        )
                    }
                    com.saydlawy.sahab.feature.instantwatch.data.TmdbCatalog.primaryGenreLabel(item.genreIds)?.let { g ->
                        Text(
                            text = "• $g",
                            color = Palette.FocusCyan,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

            }
        }
    }
}

@Composable
internal fun RecentWatchCard(
    entry: InstantWatchHistoryEntity,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .width(136.dp)
            .scale(if (isFocused) 1.05f else 1f)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Palette.FocusCyan else Palette.CardSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Palette.CardSurfaceElevated),
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.CinematicBgSecondary),
            ) {
                if (!entry.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = entry.posterUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.title,
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (entry.seasonNumber != null && entry.episodeNumber != null) {
                    "متابعة • م${entry.seasonNumber} ح${entry.episodeNumber}"
                } else {
                    "متابعة المشاهدة"
                },
                color = Palette.Glow,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

internal enum class InstantQuickFilter(
    val label: String,
    val movieGenreId: Int? = null,
    val tvGenreId: Int? = null,
) {
    ALL("الكل"),
    MOVIES("أفلام"),
    TV("مسلسلات"),
    ACTION("أكشن", movieGenreId = 28, tvGenreId = 10759),
    DRAMA("دراما", movieGenreId = 18, tvGenreId = 18),
    COMEDY("كوميدي", movieGenreId = 35, tvGenreId = 35),
    ANIME("أنمي", movieGenreId = 16, tvGenreId = 16),
    TOP_RATED("أعلى تقييم"),
}

@Composable
internal fun InstantWatchTopBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPasteAndSearch: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    isLoading: Boolean,
    statusMessage: String?,
    selectedFilter: InstantQuickFilter,
    onFilterSelected: (InstantQuickFilter) -> Unit,
    focusedItem: InstantMediaItem?,
    isLandscape: Boolean,
    isTv: Boolean,
    horizontalPad: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF05070C))
            .padding(horizontal = horizontalPad, vertical = if (isTv || isLandscape) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isTv || isLandscape) 8.dp else 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "المشاهدة الفورية",
                    color = Color.White,
                    style = if (isLandscape && !isTv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )

            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRefresh) { Text("تحديث", color = Palette.TextDim) }
                TextButton(onClick = onBack) { Text("رجوع", color = Palette.Glow) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f).tvFieldEscape(),
                singleLine = true,
                placeholder = {
                    Text(
                        text = "اسم فيلم/مسلسل، رابط TMDB أو IMDb، أو رقم...",
                        color = Palette.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingIcon = {
                    if (inputText.isNotEmpty()) {
                        TextButton(onClick = { onInputChange("") }) { Text("✕", color = Palette.TextDim) }
                    }
                },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch() }),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Palette.FocusCyan,
                    unfocusedBorderColor = Palette.CardBorderIdle,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Palette.FocusCyan,
                    focusedContainerColor = Palette.CinematicBg,
                    unfocusedContainerColor = Palette.CinematicBg,
                ),
            )
            OutlinedButton(
                onClick = onPasteAndSearch,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Palette.CardBorderIdle),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
            ) {
                Text("لصق", color = Palette.Text, fontWeight = FontWeight.Medium)
            }
            Button(
                onClick = onSearch,
                enabled = !isLoading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Royal),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("بحث", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(text = statusMessage, color = Palette.Danger, style = MaterialTheme.typography.bodySmall)
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(InstantQuickFilter.entries) { filter ->
                val selected = selectedFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onFilterSelected(filter) },
                    label = { Text(filter.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Palette.Royal,
                        selectedLabelColor = Color.White,
                        containerColor = Palette.CardSurfaceElevated,
                        labelColor = Palette.Text,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = Palette.CardBorderIdle,
                        selectedBorderColor = Palette.Glow,
                    ),
                )
            }
        }


    }
}

/**
 * Lets D-pad UP / DOWN leave a text field instead of being swallowed by it (Android TV).
 */
@Composable
internal fun Modifier.tvFieldEscape(): Modifier {
    val focusManager = LocalFocusManager.current
    return this.onPreviewKeyEvent { e ->
        if (e.key != Key.DirectionUp && e.key != Key.DirectionDown) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) {
            focusManager.moveFocus(
                if (e.key == Key.DirectionDown) FocusDirection.Down else FocusDirection.Up,
            )
        }
        true
    }
}
