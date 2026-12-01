package com.saydlawy.sahab.feature.instantwatch.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.window.Dialog
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.instantwatch.local.InstantCustomWatchlist
import com.saydlawy.sahab.feature.instantwatch.player.EmbedServerProbeResult
import com.saydlawy.sahab.feature.instantwatch.player.SniffedQualityOption
import com.saydlawy.sahab.ui.theme.Palette

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InlineEmbedSourcesSection(
    headerLabel: String,
    results: List<EmbedServerProbeResult>,
    isProbing: Boolean,
    hasConfiguredServers: Boolean,
    onSelectQuality: (SniffedQualityOption) -> Unit,
    onOpenInWebView: (EmbedServerProbeResult) -> Unit,
    onRetry: () -> Unit,
    horizontalPad: Dp,
) {
    val sortedResults = remember(results) {
        results.sortedWith(
            compareByDescending<EmbedServerProbeResult> { it.qualities.isNotEmpty() }
                .thenByDescending { it.isProbing },
        )
    }
    val readyCount = remember(results) { results.count { it.qualities.isNotEmpty() } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad)
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.CardSurface)
            .border(1.dp, Palette.CardBorderIdle, RoundedCornerShape(14.dp))
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (readyCount > 0) "⚡ سيرفرات Embed ($readyCount/${results.size})" else "⚡ سيرفرات Embed (${results.size})",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (isProbing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Palette.FocusCyan,
                    )
                }
            }
            if (hasConfiguredServers && !isProbing) {
                var retryFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Palette.CardSurfaceElevated)
                        .border(
                            width = if (retryFocused) 2.dp else 1.dp,
                            color = if (retryFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                            shape = RoundedCornerShape(50),
                        )
                        .onFocusChanged { retryFocused = it.isFocused }
                        .clickable { onRetry() }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "تحديث ↻",
                        color = Palette.Text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (!hasConfiguredServers) {
            Text(
                text = "لا توجد سيرفرات Embed مفعّلة. أضف سيرفراتك من إعدادات المشاهدة الفورية.",
                color = Palette.TextDim,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            return@Column
        }

        if (sortedResults.isEmpty() && isProbing) {
            Text(
                text = "جاري فحص السيرفرات في الخلفية...",
                color = Palette.TextDim,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            return@Column
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(sortedResults, key = { it.serverId }) { res ->
                val hasDirect = res.qualities.isNotEmpty()
                var cardFocused by remember(res.serverId) { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.CardSurfaceElevated)
                        .border(
                            width = if (cardFocused) 2.dp else 1.dp,
                            color = when {
                                cardFocused -> Palette.FocusCyan
                                hasDirect -> Palette.Royal.copy(alpha = 0.75f)
                                else -> Palette.CardBorderIdle
                            },
                            shape = RoundedCornerShape(12.dp),
                        )
                        .onFocusChanged { cardFocused = it.isFocused }
                        .clickable {
                            val best = res.qualities.firstOrNull()
                            if (best != null) {
                                onSelectQuality(best)
                            } else if (res.embedUrl.isNotBlank()) {
                                onOpenInWebView(res)
                            }
                        }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = res.serverName,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        when {
                            hasDirect -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Palette.Royal)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "⚡ جاهز",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            res.isProbing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = Palette.FocusCyan,
                                )
                            }
                            else -> {
                                Text(
                                    text = "WebView",
                                    color = Palette.TextDim,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    val subtitleText = when {
                        !res.pageTitle.isNullOrBlank() -> res.pageTitle
                        !res.statusNote.isNullOrBlank() -> res.statusNote
                        else -> "اضغط للتشغيل"
                    }
                    Text(
                        text = subtitleText,
                        color = if (hasDirect) Palette.FocusCyan else Palette.TextDim,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (hasDirect) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            res.qualities.take(2).forEach { q ->
                                var qFocused by remember(q.id) { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Palette.Royal)
                                        .border(
                                            width = if (qFocused) 1.5.dp else 0.dp,
                                            color = if (qFocused) Palette.FocusCyan else Color.Transparent,
                                            shape = RoundedCornerShape(6.dp),
                                        )
                                        .onFocusChanged { qFocused = it.isFocused }
                                        .clickable { onSelectQuality(q) }
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = "▶ ${q.label}",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (res.embedUrl.isNotBlank()) {
                                var wFocused by remember(res.serverId) { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Palette.CardSurface)
                                        .border(
                                            width = if (wFocused) 1.5.dp else 1.dp,
                                            color = if (wFocused) Palette.FocusCyan else Palette.CardBorderIdle,
                                            shape = RoundedCornerShape(6.dp),
                                        )
                                        .onFocusChanged { wFocused = it.isFocused }
                                        .clickable { onOpenInWebView(res) }
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = "Web",
                                        color = Palette.Text,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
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
internal fun AddToWatchlistDialog(
    item: InstantMediaItem,
    watchlists: List<InstantCustomWatchlist>,
    onToggleItemInWatchlist: (InstantCustomWatchlist, InstantMediaItem) -> Unit,
    onCreateWatchlistWithItem: (String, InstantMediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val customLists = remember(watchlists) {
        watchlists.filter { it.kind == InstantCustomWatchlist.KIND_CUSTOM }
    }
    var newListName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.CardSurface)
                .border(1.dp, Palette.CardBorderIdle, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "إضافة «${item.title}» إلى قائمة",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (customLists.isEmpty()) {
                Text(
                    text = "لا توجد قوائم مخصصة بعد. أنشئ قائمة جديدة بالأسفل.",
                    color = Palette.TextDim,
                    fontSize = 12.sp,
                )
            } else {
                customLists.forEach { wl ->
                    val alreadyIn = wl.items.any {
                        it.tmdbId == item.tmdbId && it.mediaType == item.mediaType.name
                    }
                    var focused by remember(wl.id) { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (alreadyIn) Palette.Royal.copy(alpha = 0.35f) else Palette.CardSurfaceElevated)
                            .border(
                                width = if (focused) 2.dp else 1.dp,
                                color = if (focused) Palette.FocusCyan else Palette.CardBorderIdle,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onToggleItemInWatchlist(wl, item) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = wl.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (alreadyIn) "✓ مضاف" else "+ إضافة",
                            color = if (alreadyIn) Palette.FocusCyan else Palette.TextDim,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "أو إنشاء قائمة جديدة:",
                color = Palette.Text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
                value = newListName,
                onValueChange = { newListName = it },
                singleLine = true,
                placeholder = { Text("اسم القائمة الجديدة (مثلاً: أفلام السهرة)") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        val trimmed = newListName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateWatchlistWithItem(trimmed, item)
                            newListName = ""
                        }
                    },
                    enabled = newListName.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Royal),
                ) {
                    Text("إنشاء وإضافة", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.CardSurfaceElevated),
                ) {
                    Text("إغلاق", color = Color.White)
                }
            }
        }
    }
}
