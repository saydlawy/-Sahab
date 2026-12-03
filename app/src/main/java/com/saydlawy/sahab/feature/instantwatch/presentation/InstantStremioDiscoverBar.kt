package com.saydlawy.sahab.feature.instantwatch.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogItem
import com.saydlawy.sahab.feature.torrent.domain.AddonCatalogRow
import com.saydlawy.sahab.ui.theme.Palette

enum class StremioTypeFilter(val label: String) {
    ALL("الكل"),
    MOVIES("أفلام"),
    SERIES("مسلسلات"),
    PLAYS("مسرحيات"),
}

data class StremioCatalogOption(
    val id: String,
    val label: String,
    val addonRow: AddonCatalogRow? = null,
)

data class StremioGenreOption(
    val id: Int?,
    val label: String,
)

sealed interface StremioGridItem {
    val stableKey: String
    val title: String
    val posterUrl: String?
    val badgeText: String?
    val yearText: String?

    data class Tmdb(val item: InstantMediaItem) : StremioGridItem {
        override val stableKey: String get() = "tmdb_${item.contentKey}"
        override val title: String get() = item.title
        override val posterUrl: String? get() = item.posterUrl
        override val badgeText: String? get() = item.rating?.takeIf { it > 0.0 }?.let { "★ ${"%.1f".format(it)}" }
        override val yearText: String? get() = item.releaseYear?.toString()
    }

    data class Addon(val item: AddonCatalogItem) : StremioGridItem {
        override val stableKey: String get() = "addon_${item.addonId}_${item.id}"
        override val title: String get() = item.title
        override val posterUrl: String? get() = item.posterUrl
        override val badgeText: String? get() = item.rating?.takeIf { it > 0.0 }?.let { "★ ${"%.1f".format(it)}" }
            ?: item.addonName.takeIf { it.isNotBlank() }
        override val yearText: String? get() = item.releaseYear
    }
}

@Composable
internal fun InstantStremioHeader(
    inputText: String,
    onInputChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPasteAndSearch: () -> Unit,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)?,
    isLoading: Boolean,
    statusMessage: String?,
    isDiscoverMode: Boolean,
    onSelectHome: () -> Unit,
    selectedType: StremioTypeFilter,
    onTypeSelected: (StremioTypeFilter) -> Unit,
    catalogOptions: List<StremioCatalogOption>,
    selectedCatalog: StremioCatalogOption,
    onCatalogSelected: (StremioCatalogOption) -> Unit,
    genreOptions: List<StremioGenreOption>,
    selectedGenre: StremioGenreOption,
    onGenreSelected: (StremioGenreOption) -> Unit,
    isTv: Boolean,
    horizontalPad: Dp,
) {
    var openPicker by remember { mutableStateOf<String?>(null) }
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Row 1: Search bar + actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onBack != null) {
                StremioIconPill(text = "←", onClick = onBack)
            }
            var searchFocused by remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .onFocusChanged { searchFocused = it.isFocused },
                shape = RoundedCornerShape(14.dp),
                color = Palette.InputBg,
                border = BorderStroke(
                    width = if (searchFocused) 2.dp else 1.dp,
                    color = if (searchFocused) Palette.FocusCyan else Palette.GlassBorder,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("🔍", style = MaterialTheme.typography.bodyMedium)
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "ابحث عن فيلم، مسلسل، ممثل، أو رابط...",
                                color = Palette.TextMuted,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = onSurface),
                            cursorBrush = SolidColor(Palette.FocusCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (inputText.isNotEmpty()) {
                        Text(
                            text = "✕",
                            color = Palette.TextMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onInputChange("") }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (!isTv) {
                StremioIconPill(text = "📋", onClick = onPasteAndSearch)
            }
            StremioIconPill(
                text = if (isLoading) "…" else "↻",
                onClick = onRefresh,
            )
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage,
                color = Palette.Gold,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Row 2: Stremio-style Home + 3 Filter Dropdowns (Type / Catalog / Genre)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "pill_home") {
                StremioFilterPill(
                    label = "الرئيسية",
                    selected = !isDiscoverMode,
                    showArrow = false,
                    onClick = onSelectHome,
                )
            }
            item(key = "pill_type") {
                StremioFilterPill(
                    label = selectedType.label,
                    selected = isDiscoverMode,
                    showArrow = true,
                    onClick = { openPicker = "type" },
                )
            }
            item(key = "pill_catalog") {
                StremioFilterPill(
                    label = selectedCatalog.label,
                    selected = isDiscoverMode && selectedCatalog.id != "latest",
                    showArrow = true,
                    onClick = { openPicker = "catalog" },
                )
            }
            if (selectedCatalog.addonRow == null) {
                item(key = "pill_genre") {
                    StremioFilterPill(
                        label = selectedGenre.label,
                        selected = isDiscoverMode && selectedGenre.id != null,
                        showArrow = true,
                        onClick = { openPicker = "genre" },
                    )
                }
            }
        }
    }

    when (openPicker) {
        "type" -> StremioPickerDialog(
            title = "النوع",
            options = StremioTypeFilter.entries.map { it.name to it.label },
            selectedKey = selectedType.name,
            onSelect = { key ->
                StremioTypeFilter.entries.firstOrNull { it.name == key }?.let(onTypeSelected)
                openPicker = null
            },
            onDismiss = { openPicker = null },
        )
        "catalog" -> StremioPickerDialog(
            title = "الكتالوج",
            options = catalogOptions.map { it.id to it.label },
            selectedKey = selectedCatalog.id,
            onSelect = { key ->
                catalogOptions.firstOrNull { it.id == key }?.let(onCatalogSelected)
                openPicker = null
            },
            onDismiss = { openPicker = null },
        )
        "genre" -> StremioPickerDialog(
            title = "التصنيف",
            options = genreOptions.map { (it.id?.toString() ?: "default") to it.label },
            selectedKey = selectedGenre.id?.toString() ?: "default",
            onSelect = { key ->
                genreOptions.firstOrNull { (it.id?.toString() ?: "default") == key }?.let(onGenreSelected)
                openPicker = null
            },
            onDismiss = { openPicker = null },
        )
    }
}

@Composable
private fun StremioIconPill(
    text: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .size(46.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Palette.CardSurfaceElevated else Palette.CardSurface,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Palette.FocusCyan else Palette.CardBorderIdle,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun StremioFilterPill(
    label: String,
    selected: Boolean,
    showArrow: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Palette.CardSurfaceElevated
        selected -> Palette.Royal.copy(alpha = 0.25f)
        else -> Palette.CardSurface
    }
    val borderColor = when {
        focused -> Palette.FocusCyan
        selected -> Palette.Royal
        else -> Palette.CardBorderIdle
    }
    Surface(
        modifier = Modifier
            .height(40.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showArrow) {
                Text(
                    text = "▾",
                    color = Palette.TextMuted,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun StremioPickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp),
            shape = RoundedCornerShape(18.dp),
            color = Palette.CinematicBgSecondary,
            border = BorderStroke(1.dp, Palette.GlassBorder),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(options, key = { it.first }) { (key, label) ->
                        val isSelected = key == selectedKey
                        var focused by remember { mutableStateOf(false) }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focused = it.isFocused }
                                .focusable()
                                .clickable { onSelect(key) },
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                focused -> Palette.CardSurfaceElevated
                                isSelected -> Palette.Royal.copy(alpha = 0.22f)
                                else -> Palette.CardSurface.copy(alpha = 0.45f)
                            },
                            border = if (focused) BorderStroke(1.5.dp, Palette.FocusCyan) else null,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Palette.FocusCyan else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected) {
                                    Text("✓", color = Palette.FocusCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.stremioDiscoverGridItems(
    items: List<StremioGridItem>,
    columns: Int,
    horizontalPad: Dp,
    onSelectTmdb: (InstantMediaItem) -> Unit,
    onSelectAddon: (AddonCatalogItem) -> Unit,
) {
    val safeCols = columns.coerceAtLeast(2)
    val rows = items.chunked(safeCols)
    items(rows.size, key = { idx -> "grid_row_$idx" }) { rowIdx ->
        val rowItems = rows[rowIdx]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rowItems.forEach { entry ->
                StremioPosterGridCard(
                    entry = entry,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        when (entry) {
                            is StremioGridItem.Tmdb -> onSelectTmdb(entry.item)
                            is StremioGridItem.Addon -> onSelectAddon(entry.item)
                        }
                    },
                )
            }
            repeat(safeCols - rowItems.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StremioPosterGridCard(
    entry: StremioGridItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = Palette.CardSurface,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Palette.FocusCyan else Palette.CardBorderIdle,
        ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.67f)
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
                entry.badgeText?.let { badge ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = Palette.CinematicBg.copy(alpha = 0.82f),
                    ) {
                        Text(
                            text = badge,
                            color = Palette.Gold,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.yearText?.takeIf { it.isNotBlank() }?.let { yr ->
                    Text(
                        text = yr,
                        color = Palette.TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
