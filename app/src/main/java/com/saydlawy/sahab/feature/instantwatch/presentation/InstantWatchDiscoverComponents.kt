package com.saydlawy.sahab.feature.instantwatch.presentation
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape

import com.saydlawy.sahab.ui.Routes
import com.saydlawy.sahab.ui.components.SahabTopBar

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
    accentColor: Color = Palette.FocusCyan,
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
            accentColor = Palette.FocusCyan,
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
                                colors = listOf(Color.Transparent, Palette.CinematicBg.copy(alpha = 0.93f)),
                            ),
                        ),
                )
                if (rank != null) {
                    Surface(
                        color = Palette.Gold.copy(alpha = 0.90f),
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
                    color = if (item.mediaType == InstantMediaType.TV) Palette.Royal.copy(alpha = 0.87f) else Palette.CardSurface.copy(alpha = 0.85f),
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

internal sealed class InstantHomeTab(val key: String, val label: String) {
    data object Movies : InstantHomeTab("movies", "أفلام")
    data object Series : InstantHomeTab("series", "مسلسلات")
    data object Plays : InstantHomeTab("plays", "مسرحيات")
    data class Addon(val addonName: String) : InstantHomeTab("addon_$addonName", addonName)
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
    tabs: List<InstantHomeTab>,
    selectedTab: InstantHomeTab,
    onTabSelected: (InstantHomeTab) -> Unit,
    isLandscape: Boolean,
    isTv: Boolean,
    horizontalPad: Dp,
) {
    var searchExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Bg),
    ) {
        SahabTopBar(
            current = Routes.INSTANT_WATCH,
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = if (isTv || isLandscape) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val rowHeight = if (isTv || isLandscape) 40.dp else 42.dp
            val pillHPad = if (isTv || isLandscape) 14.dp else 16.dp
            val pillVPad = if (isTv || isLandscape) 7.dp else 8.dp
            val pillFont = if (isTv || isLandscape) 12.sp else 13.sp

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                var searchBtnFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = { searchExpanded = !searchExpanded },
                    shape = CircleShape,
                    color = if (searchExpanded || searchBtnFocused) Palette.FocusCyan else Palette.CardSurface.copy(alpha = 0.80f),
                    border = BorderStroke(
                        width = if (searchBtnFocused) 2.dp else 1.dp,
                        color = if (searchExpanded || searchBtnFocused) Palette.FocusCyan else Palette.GlassBorder,
                    ),
                    modifier = Modifier
                        .size(rowHeight)
                        .onFocusChanged { searchBtnFocused = it.isFocused },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "بحث",
                            tint = if (searchExpanded || searchBtnFocused) Palette.CinematicBg else Palette.Text,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(tabs, key = { it.key }) { tab ->
                        val selected = selectedTab.key == tab.key
                        var tabFocused by remember { mutableStateOf(false) }
                        val isAddon = tab is InstantHomeTab.Addon
                        Surface(
                            onClick = { onTabSelected(tab) },
                            shape = CircleShape,
                            color = when {
                                selected -> if (isAddon) Palette.Gold else Palette.FocusCyan
                                tabFocused -> Palette.Royal.copy(alpha = 0.75f)
                                else -> Palette.CardSurface.copy(alpha = 0.72f)
                            },
                            border = BorderStroke(
                                width = if (tabFocused || selected) 1.5.dp else 1.dp,
                                color = when {
                                    selected -> if (isAddon) Palette.Gold else Palette.FocusCyan
                                    tabFocused -> Palette.FocusCyan
                                    else -> Palette.GlassBorder
                                },
                            ),
                            modifier = Modifier.onFocusChanged { state ->
                                tabFocused = state.isFocused
                                if (state.isFocused && selectedTab.key != tab.key) {
                                    onTabSelected(tab)
                                }
                            },
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = pillFont,
                                fontWeight = if (selected || tabFocused) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Palette.CinematicBg else Palette.Text.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = pillHPad, vertical = pillVPad),
                            )
                        }
                    }
                }
            }

            if (searchExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(if (isTv || isLandscape) 42.dp else 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    var searchFieldFocused by remember { mutableStateOf(false) }
                    androidx.compose.foundation.text.BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onFocusChanged { searchFieldFocused = it.isFocused }
                            .tvFieldEscape(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            color = Palette.Text,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.FocusCyan),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch() }),
                        decorationBox = { innerTextField ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Palette.CardSurface.copy(alpha = if (searchFieldFocused) 0.85f else 0.70f))
                                    .border(
                                        width = 1.dp,
                                        color = if (searchFieldFocused) Palette.FocusCyan else Palette.GlassBorder,
                                        shape = CircleShape,
                                    )
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (inputText.isEmpty()) {
                                        Text(
                                            text = "ابحث في IMDb والإضافات (اسم، رابط، أو رقم)...",
                                            color = Palette.TextMuted,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                                if (inputText.isNotEmpty()) {
                                    Text(
                                        text = "✕",
                                        color = Palette.TextDim,
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .clickable { onInputChange("") }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        },
                    )
                    OutlinedButton(
                        onClick = onPasteAndSearch,
                        modifier = Modifier.fillMaxHeight(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Palette.GlassBorder),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    ) {
                        Text("لصق", color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                    Button(
                        onClick = onSearch,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxHeight(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Royal),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("بحث", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(text = statusMessage, color = Palette.Danger, style = MaterialTheme.typography.bodySmall)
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
