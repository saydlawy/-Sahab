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
import com.saydlawy.sahab.ui.theme.Palette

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
