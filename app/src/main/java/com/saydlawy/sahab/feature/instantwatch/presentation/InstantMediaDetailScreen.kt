package com.saydlawy.sahab.feature.instantwatch.presentation

import com.saydlawy.sahab.ui.theme.Palette
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.saydlawy.sahab.feature.instantwatch.data.*
import com.saydlawy.sahab.feature.instantwatch.data.DriveStreamCandidate
import com.saydlawy.sahab.feature.torrent.domain.TorrentStreamCandidate
import com.saydlawy.sahab.feature.torrent.presentation.InlineTorrentSourcesSection
import java.util.Locale

@Composable
internal fun InstantMediaDetailScreen(
    initialItem: InstantMediaItem,
    tmdbRepository: TmdbRepository,
    onPlayMovie: (InstantMediaItem) -> Unit,
    onPlayEpisode: (InstantMediaItem, Int, Int) -> Unit,
    onSelectSimilar: (InstantMediaItem) -> Unit,
    onSelectPerson: (Int, String) -> Unit = { _, _ -> },
    onSelectGenre: (Int, String) -> Unit = { _, _ -> },
    onBrowseTorrentSources: ((InstantMediaItem, Int?, Int?) -> Unit)? = null,
    showInlineTorrentSources: Boolean = false,
    torrentHeaderLabel: String = "مصادر 4K / Blu-ray",
    torrentStreams: List<TorrentStreamCandidate> = emptyList(),
    isTorrentLoading: Boolean = false,
    resolvingTorrentId: String? = null,
    torrentError: String? = null,
    onSelectTorrentStream: (TorrentStreamCandidate) -> Unit = {},
    onRetryTorrentSources: () -> Unit = {},
    driveStreams: List<DriveStreamCandidate> = emptyList(),
    onSelectDriveStream: (DriveStreamCandidate) -> Unit = {},
    onOpenDriveLibrary: (() -> Unit)? = null,
    onAddToWatchlistClick: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val clipboard = LocalClipboardManager.current
    val config = LocalConfiguration.current
    val isWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        config.screenWidthDp >= 720
    val horizontalPad = if (isWide) 24.dp else 16.dp

    var details by remember(initialItem.contentKey) { mutableStateOf<InstantMediaDetails?>(null) }
    var isLoading by remember(initialItem.contentKey) { mutableStateOf(true) }
    var selectedSeason by remember(initialItem.contentKey) { mutableStateOf(1) }
    var episodes by remember(initialItem.contentKey) { mutableStateOf<List<InstantEpisodeSummary>>(emptyList()) }
    var isEpisodesLoading by remember(initialItem.contentKey) { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }
    var playFocused by remember { mutableStateOf(false) }
    // Start with D-pad focus on the primary action instead of the navigation rail.
    LaunchedEffect(initialItem.contentKey) {
        delay(350L)
        runCatching { playFocus.requestFocus() }
    }

    LaunchedEffect(initialItem.contentKey) {
        if (initialItem.tmdbId > 0) {
            isLoading = true
            val loaded = tmdbRepository.getFullDetails(initialItem.tmdbId, initialItem.mediaType)
            details = loaded?.copy(
                item = loaded.item.copy(
                    title = if (initialItem.isEpisodeView) initialItem.title else loaded.item.title,
                    overview = if (initialItem.isEpisodeView && initialItem.overview.isNotBlank()) initialItem.overview else loaded.item.overview,
                    addonId = initialItem.addonId,
                    addonType = initialItem.addonType,
                    addonItemId = initialItem.addonItemId,
                    addonEpisodes = initialItem.addonEpisodes,
                    episodeSeason = initialItem.episodeSeason,
                    episodeNumber = initialItem.episodeNumber,
                ),
            )
            isLoading = false
            val firstSeason = loaded?.item?.seasons?.firstOrNull()?.seasonNumber
                ?: initialItem.addonEpisodes.minOfOrNull { it.season }
                ?: 1
            selectedSeason = firstSeason
        } else {
            details = null
            isLoading = false
            selectedSeason = initialItem.addonEpisodes.minOfOrNull { it.season } ?: 1
        }
    }

    val item = details?.item ?: initialItem
    val isTvSeries = !item.isEpisodeView && (item.mediaType == InstantMediaType.TV || item.addonEpisodes.isNotEmpty())

    // Auto-fetch playback sources for movies, YouTube, IPTV, and opened episodes (never for series overview)
    LaunchedEffect(initialItem.contentKey, isTvSeries) {
        if (!isTvSeries) {
            onPlayMovie(item)
        }
    }

    LaunchedEffect(item.tmdbId, item.addonEpisodes, isTvSeries, selectedSeason) {
        if (isTvSeries && selectedSeason > 0) {
            if (item.tmdbId > 0) {
                isEpisodesLoading = true
                episodes = tmdbRepository.getSeasonEpisodes(item.tmdbId, selectedSeason)
                isEpisodesLoading = false
            } else if (item.addonEpisodes.isNotEmpty()) {
                episodes = item.addonEpisodes
                    .filter { it.season == selectedSeason }
                    .map { ep ->
                        InstantEpisodeSummary(
                            episodeNumber = ep.episode,
                            name = ep.title.ifBlank { "الحلقة ${ep.episode}" },
                            overview = "",
                            stillUrl = item.posterUrl,
                            runtimeMinutes = null,
                            rating = null,
                        )
                    }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.CinematicBg),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 1. Backdrop Header + Poster + Main Meta
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isWide) 240.dp else 220.dp)
                    .background(Palette.CinematicBg),
            ) {
                val bgUrl = details?.backdropUrl ?: item.posterUrl
                if (!bgUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = bgUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Palette.CinematicBg.copy(alpha = 0.45f), Palette.CinematicBg.copy(alpha = 0.80f), Palette.CinematicBg),
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    var backFocused by remember { mutableStateOf(false) }
                    Surface(
                        color = if (backFocused) Palette.Royal else Palette.CardSurface.copy(alpha = 0.82f),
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
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = "← رجوع",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                    Surface(
                        color = if (isTvSeries) Palette.Royal.copy(alpha = 0.88f) else Palette.FocusCyan.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = when {
                                item.isEpisodeView -> "م${item.episodeSeason} ح${item.episodeNumber}"
                                item.addonType.equals("tv", ignoreCase = true) || item.addonType.equals("channel", ignoreCase = true) -> "بث / قناة"
                                isTvSeries -> "مسلسل"
                                else -> "فيلم"
                            },
                            color = if (isTvSeries) Color.White else Palette.CinematicBg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(104.dp).height(150.dp),
                        colors = CardDefaults.cardColors(containerColor = Palette.CardSurfaceElevated),
                    ) {
                        if (!item.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.originalTitle.isNotBlank() && !item.originalTitle.equals(item.title, true)) {
                            Text(
                                text = item.originalTitle,
                                color = Palette.TextDim,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item.rating?.let { score ->
                                Text(
                                    text = "★ ${String.format(Locale.US, "%.1f", score)}/10",
                                    color = Palette.Gold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            item.releaseYear?.let {
                                Text("$it", color = Palette.Text, style = MaterialTheme.typography.bodySmall)
                            }
                            details?.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                                Text("$mins دقيقة", color = Palette.Text, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // 2. Primary Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        if (isTvSeries) {
                            val firstEp = episodes.firstOrNull()?.episodeNumber ?: 1
                            onPlayEpisode(item, selectedSeason, firstEp)
                        } else {
                            onPlayMovie(item)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .focusRequester(playFocus)
                        .onFocusChanged { playFocused = it.isFocused }
                        .border(
                            width = if (playFocused) 3.dp else 0.dp,
                            color = if (playFocused) Palette.FocusCyan else Color.Transparent,
                            shape = RoundedCornerShape(12.dp),
                        ),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Royal),
                ) {
                    Text(
                        text = if (isTvSeries) "▶ تشغيل م$selectedSeason ح1" else "▶ تشغيل",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onAddToWatchlistClick != null) {
                    var wlFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onAddToWatchlistClick,
                        modifier = Modifier
                            .height(48.dp)
                            .onFocusChanged { wlFocused = it.isFocused }
                            .border(
                                width = if (wlFocused) 3.dp else 1.dp,
                                color = if (wlFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                                shape = RoundedCornerShape(12.dp),
                            ),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.CardSurfaceElevated),
                    ) {
                        Text(
                            text = "+ للقائمة",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }

            }
        }

        // 2b. Unified Sources: Drive + Stremio Manifest Addons
        if (showInlineTorrentSources) {
            if (driveStreams.isNotEmpty()) {
                item(key = "inline_drive_sources") {
                    InlineDriveSourcesSection(
                        streams = driveStreams,
                        onSelect = onSelectDriveStream,
                        horizontalPad = horizontalPad,
                    )
                }
            }
            if (onOpenDriveLibrary != null) {
                item(key = "inline_drive_manual_picker") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = onOpenDriveLibrary,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "📂 اختيار يدوي من مكتبة Drive",
                                color = Palette.Text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            item(key = "inline_torrent_sources") {
                InlineTorrentSourcesSection(
                    headerLabel = torrentHeaderLabel,
                    streams = torrentStreams,
                    isLoading = isTorrentLoading,
                    resolvingId = resolvingTorrentId,
                    errorMessage = torrentError,
                    onSelect = onSelectTorrentStream,
                    onRetry = onRetryTorrentSources,
                    horizontalPad = horizontalPad,
                )
            }
        }

        // 3. Genres + Overview
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPad),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val genrePairs = remember(item.genreIds, details?.genres) {
                    val names = details?.genres.orEmpty()
                    item.genreIds.mapIndexed { idx, gid ->
                        gid to (names.getOrNull(idx) ?: TmdbCatalog.genreNamesAr[gid].orEmpty())
                    }.filter { it.second.isNotBlank() }
                }
                if (genrePairs.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(genrePairs, key = { it.first }) { (gid, gName) ->
                            var gFocused by remember { mutableStateOf(false) }
                            Surface(
                                color = Palette.CardSurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    if (gFocused) 2.dp else 1.dp,
                                    if (gFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                                ),
                                modifier = Modifier
                                    .onFocusChanged { gFocused = it.isFocused }
                                    .clickable { onSelectGenre(gid, gName) },
                            ) {
                                Text(
                                    text = gName,
                                    color = Palette.Text,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                        color = Palette.FocusCyan,
                        trackColor = Palette.CardSurfaceElevated,
                    )
                }
                if (item.overview.isNotBlank()) {
                    Text(
                        text = item.overview,
                        color = Palette.Text,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp,
                    )
                }
            }
        }

        // 4. Cast Row
        val cast = details?.cast.orEmpty()
        if (cast.isNotEmpty()) {
            item {
                SectionHeader(title = "طاقم العمل", horizontalPad = horizontalPad, accentColor = Palette.FocusCyan)
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(cast, key = { it.id }) { member ->
                        var cFocused by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .width(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (cFocused) 2.dp else 0.dp,
                                    color = if (cFocused) Palette.FocusCyan else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .onFocusChanged { cFocused = it.isFocused }
                                .clickable { onSelectPerson(member.id, member.name) }
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Palette.CardSurfaceElevated)
                                    .border(1.dp, Palette.CardBorderIdle, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!member.profileUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = member.profileUrl,
                                        contentDescription = member.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = member.name.take(1),
                                        color = Palette.TextDim,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = member.name,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (member.character.isNotBlank()) {
                                Text(
                                    text = member.character,
                                    color = Palette.TextDim,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Seasons & Episodes (TV Series only)
        if (isTvSeries && item.seasons.isNotEmpty()) {
            item {
                SectionHeader(title = "المواسم والحلقات", horizontalPad = horizontalPad)
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(item.seasons, key = { it.seasonNumber }) { s ->
                        val active = selectedSeason == s.seasonNumber
                        FilterChip(
                            selected = active,
                            onClick = { selectedSeason = s.seasonNumber },
                            label = {
                                Text(
                                    text = "الموسم ${s.seasonNumber}",
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Palette.Royal,
                                selectedLabelColor = Color.White,
                                containerColor = Palette.CardSurfaceElevated,
                                labelColor = Palette.Text,
                            ),
                        )
                    }
                }
            }
            if (isEpisodesLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Palette.FocusCyan, modifier = Modifier.size(28.dp))
                    }
                }
            } else {
                items(episodes, key = { "s${selectedSeason}_e${it.episodeNumber}" }) { ep ->
                    var epFocused by remember { mutableStateOf(false) }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad)
                            .border(
                                width = if (epFocused) 2.dp else 1.dp,
                                color = if (epFocused) Palette.FocusCyan else Palette.CardSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .onFocusChanged { epFocused = it.isFocused }
                            .clickable { onPlayEpisode(item, selectedSeason, ep.episodeNumber) },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Palette.CardSurface),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(116.dp)
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Palette.CinematicBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!ep.stillUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ep.stillUrl,
                                        contentDescription = ep.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text("▶", color = Palette.FocusCyan, fontSize = 20.sp)
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "${ep.episodeNumber}. ${ep.name}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ep.runtimeMinutes?.takeIf { it > 0 }?.let {
                                        Text("$it دقيقة", color = Palette.TextDim, style = MaterialTheme.typography.labelSmall)
                                    }
                                    ep.rating?.let {
                                        Text(
                                            text = "★ ${String.format(Locale.US, "%.1f", it)}",
                                            color = Palette.Gold,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                if (ep.overview.isNotBlank()) {
                                    Text(
                                        text = ep.overview,
                                        color = Palette.Text,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (onBrowseTorrentSources != null) {
                                var epTorrentFocused by remember { mutableStateOf(false) }
                                Surface(
                                    modifier = Modifier
                                        .onFocusChanged { epTorrentFocused = it.isFocused }
                                        .clickable { onBrowseTorrentSources(item, selectedSeason, ep.episodeNumber) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (epTorrentFocused) Color(0xFF6D28D9) else Color(0xFF4C1D95),
                                    border = BorderStroke(
                                        width = if (epTorrentFocused) 2.dp else 1.dp,
                                        color = if (epTorrentFocused) Palette.FocusCyan else Color(0xFF7C3AED),
                                    ),
                                ) {
                                    Text(
                                        text = "⚡ 4K",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Similar Titles
        val similar = details?.similar.orEmpty()
        if (similar.isNotEmpty()) {
            item {
                MediaCarouselSection(
                    title = "قد يعجبك أيضاً",
                    subtitle = "أعمال مشابهة بنفس الأجواء",
                    items = similar,
                    horizontalPad = horizontalPad,
                    cardWidth = 132.dp,
                    cardImageHeight = 184.dp,
                    onSelect = onSelectSimilar,
                    onFocusItem = {},
                )
            }
        }
    }
}


@Composable
private fun InlineDriveSourcesSection(
    streams: List<DriveStreamCandidate>,
    onSelect: (DriveStreamCandidate) -> Unit,
    horizontalPad: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "☁️ مكتبة Google Drive (${streams.size})",
            color = Palette.Emerald,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(streams, key = { it.fileId }) { drv ->
                var focused by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onSelect(drv) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (focused) Color(0xFF065F46) else Color(0xFF0F2922),
                    border = BorderStroke(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) Palette.FocusCyan else Palette.Emerald,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Google Drive • ${drv.qualityLabel}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = drv.fileName,
                            color = Color(0xFFA7F3D0),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
