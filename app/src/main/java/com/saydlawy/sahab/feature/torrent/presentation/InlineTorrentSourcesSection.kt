package com.saydlawy.sahab.feature.torrent.presentation

import com.saydlawy.sahab.ui.theme.Palette
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.feature.torrent.domain.StreamKind
import com.saydlawy.sahab.feature.torrent.domain.TorrentStreamCandidate
import java.util.Locale

private enum class InlineQualityFilter(val labelAr: String) {
    ALL("الكل"),
    DIRECT("مباشر ⚡"),
    YOUTUBE("يوتيوب"),
    DEBRID("Debrid ⚡"),
    TORRENT("تورنت"),
    UHD_4K("4K"),
    FHD_1080("1080p"),
}

private fun InlineQualityFilter.matches(c: TorrentStreamCandidate): Boolean = when (this) {
    InlineQualityFilter.ALL -> true
    InlineQualityFilter.DIRECT -> c.streamKind == StreamKind.DIRECT_HLS ||
        c.streamKind == StreamKind.DIRECT_DASH ||
        c.streamKind == StreamKind.DIRECT_HTTP
    InlineQualityFilter.YOUTUBE -> c.streamKind == StreamKind.YOUTUBE
    InlineQualityFilter.DEBRID -> c.streamKind == StreamKind.DEBRID_CACHED
    InlineQualityFilter.TORRENT -> c.streamKind == StreamKind.TORRENT_P2P
    InlineQualityFilter.UHD_4K -> c.resolutionRank >= 4
    InlineQualityFilter.FHD_1080 -> c.resolutionRank == 3
}

@Composable
fun InlineTorrentSourcesSection(
    headerLabel: String,
    streams: List<TorrentStreamCandidate>,
    isLoading: Boolean,
    resolvingId: String?,
    errorMessage: String?,
    onSelect: (TorrentStreamCandidate) -> Unit,
    onRetry: () -> Unit,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    var selectedAddon by remember(streams) { mutableStateOf<String?>(null) }
    var selectedFilter by remember(streams) { mutableStateOf(InlineQualityFilter.ALL) }

    val addonNames = remember(streams) {
        streams.map { it.addonName.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val addonScoped = remember(streams, selectedAddon) {
        if (selectedAddon == null) streams
        else streams.filter { it.addonName.trim() == selectedAddon }
    }
    val visibleFilters = remember(addonScoped) {
        InlineQualityFilter.entries.filter { f ->
            f == InlineQualityFilter.ALL || addonScoped.any { f.matches(it) }
        }
    }
    val activeFilter = if (selectedFilter in visibleFilters) selectedFilter else InlineQualityFilter.ALL
    val filtered = remember(addonScoped, activeFilter) {
        addonScoped.filter { activeFilter.matches(it) }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad),
        shape = RoundedCornerShape(16.dp),
        color = Palette.CinematicBg,
        border = BorderStroke(1.dp, Palette.CardSurfaceElevated),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = headerLabel,
                    color = Palette.FocusCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!isLoading) {
                    InlineChip(
                        label = "تحديث ↻",
                        selected = false,
                        onClick = onRetry,
                    )
                }
            }

            if (addonNames.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "addon_all") {
                        InlineChip(
                            label = "الكل (${streams.size})",
                            selected = selectedAddon == null,
                            onClick = { selectedAddon = null; selectedFilter = InlineQualityFilter.ALL },
                        )
                    }
                    items(addonNames, key = { it }) { addon ->
                        val count = streams.count { it.addonName.trim() == addon }
                        InlineChip(
                            label = "$addon ($count)",
                            selected = selectedAddon == addon,
                            onClick = { selectedAddon = addon; selectedFilter = InlineQualityFilter.ALL },
                        )
                    }
                }
            }

            if (streams.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visibleFilters, key = { "filter_${it.name}" }) { filter ->
                        val count = addonScoped.count { filter.matches(it) }
                        InlineChip(
                            label = "${filter.labelAr} ($count)",
                            selected = activeFilter == filter,
                            onClick = { selectedFilter = filter },
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26EF4444))
                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = errorMessage,
                        color = Palette.Danger,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    InlineChip(
                        label = "إعادة المحاولة",
                        selected = false,
                        onClick = onRetry,
                    )
                }
            }

            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Palette.FocusCyan,
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = "جاري جلب المصادر من الإضافات...",
                            color = Palette.Text,
                            fontSize = 13.sp,
                        )
                    }
                }
                filtered.isEmpty() -> {
                    Text(
                        text = "لا توجد مصادر مطابقة لهذا الفلتر.",
                        color = Palette.TextDim,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                else -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(filtered, key = { idx, c -> "${c.id}#$idx" }) { _, candidate ->
                            InlineStreamCard(
                                candidate = candidate,
                                isResolving = resolvingId == candidate.id,
                                onClick = { onSelect(candidate) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineStreamCard(
    candidate: TorrentStreamCandidate,
    isResolving: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) Palette.FocusCyan else Palette.CardSurfaceElevated
    val bgColor = if (focused) Color(0xFF151C2C) else Color(0xFF101420)

    Surface(
        modifier = Modifier
            .width(256.dp)
            .height(118.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = !isResolving, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val (kindLabel, kindBg, kindFg) = when (candidate.streamKind) {
                    StreamKind.DIRECT_HLS,
                    StreamKind.DIRECT_DASH,
                    StreamKind.DIRECT_HTTP -> Triple("⚡ ${candidate.streamKind.labelAr}", Color(0xFF064E3B), Palette.Emerald)
                    StreamKind.DEBRID_CACHED -> Triple("⚡ Debrid", Color(0xFF78350F), Palette.Gold)
                    StreamKind.YOUTUBE -> Triple("▶ يوتيوب", Color(0xFF7F1D1D), Color(0xFFFCA5A5))
                    StreamKind.TORRENT_P2P -> Triple("تورنت", Color(0xFF1E293B), Color(0xFFCBD5E1))
                    StreamKind.EXTERNAL -> Triple("خارجي", Color(0xFF334155), Palette.TextDim)
                }
                SourceBadge(text = kindLabel, bg = kindBg, fg = kindFg)
                if (candidate.resolution.isNotBlank()) {
                    SourceBadge(text = candidate.resolution, bg = Color(0xFF1E3A8A), fg = Palette.Glow)
                }
                if (candidate.hdrTag.isNotBlank()) {
                    SourceBadge(text = candidate.hdrTag, bg = Color(0xFF4C1D95), fg = Color(0xFFD8B4FE))
                }
                candidate.sizeGb?.let { gb ->
                    SourceBadge(
                        text = String.format(Locale.US, "%.1f GB", gb),
                        bg = Palette.CardSurfaceElevated,
                        fg = Palette.Text,
                    )
                }
            }

            Text(
                text = candidate.rawTitle.ifBlank { candidate.addonName },
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = candidate.addonName,
                    color = Palette.FocusCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isResolving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = Palette.FocusCyan,
                        strokeWidth = 2.dp,
                    )
                } else {
                    candidate.seeders?.let { seeds ->
                        Text(
                            text = "🌱 $seeds",
                            color = Palette.TextDim,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceBadge(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun InlineChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> Palette.Royal
        focused -> Palette.CardSurfaceElevated
        else -> Color(0xFF121622)
    }
    val border = when {
        focused -> Palette.FocusCyan
        selected -> Palette.Glow
        else -> Palette.CardSurfaceElevated
    }
    Surface(
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(if (focused) 2.dp else 1.dp, border),
    ) {
        Text(
            text = label,
            color = if (selected || focused) Color.White else Palette.Text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
