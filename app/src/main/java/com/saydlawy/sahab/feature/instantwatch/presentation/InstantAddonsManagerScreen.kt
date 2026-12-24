package com.saydlawy.sahab.feature.instantwatch.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import com.saydlawy.sahab.feature.torrent.domain.TorrentAddonConfig
import com.saydlawy.sahab.ui.theme.Palette
import kotlinx.coroutines.launch

private enum class AddonCapabilityFilter(val labelAr: String) {
    ALL("الكل"),
    STREAM("بث"),
    CATALOG("كتالوجات"),
    SUBTITLES("ترجمة"),
    META("بيانات"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstantAddonsManagerScreen(
    sessionManager: PlayerSessionManager,
    horizontalPad: Dp,
    onAddonsChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val controller = sessionManager.torrentController
    val settings by sessionManager.torrentBridge.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var manifestInput by remember { mutableStateOf("") }
    var isInstalling by remember { mutableStateOf(false) }
    var showDirectory by remember { mutableStateOf(false) }
    var installingDirUrl by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var selectedFilter by remember { mutableStateOf(AddonCapabilityFilter.ALL) }
    val pingResults = remember { mutableStateMapOf<String, String>() }
    val cachedCounts = remember { mutableStateMapOf<String, Int>() }
    val expandedAddons = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(settings.addons) {
        settings.addons.forEach { addon ->
            cachedCounts[addon.id] = sessionManager.addonCacheRepository.getCachedItemCount(addon.id)
        }
    }

    val filteredAddons = remember(settings.addons, selectedFilter) {
        when (selectedFilter) {
            AddonCapabilityFilter.ALL -> settings.addons
            AddonCapabilityFilter.STREAM -> settings.addons.filter { it.hasStreams }
            AddonCapabilityFilter.CATALOG -> settings.addons.filter { it.hasCatalogs }
            AddonCapabilityFilter.SUBTITLES -> settings.addons.filter { it.hasSubtitles }
            AddonCapabilityFilter.META -> settings.addons.filter { it.hasMeta }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Palette.CinematicBg),
        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "addons_header_install") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Palette.CardSurface,
                border = BorderStroke(1.dp, Palette.CardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "مركز إضافات Stremio و Nuvio",
                                color = Palette.Text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${settings.addons.count { it.enabled }} مفعّلة من أصل ${settings.addons.size} إضافة",
                                color = Palette.TextDim,
                                fontSize = 12.sp,
                            )
                        }
                        if (controller != null) {
                            Switch(
                                checked = settings.enabled,
                                onCheckedChange = {
                                    controller.preferences.setEnabled(it)
                                    onAddonsChanged()
                                },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = manifestInput,
                        onValueChange = { manifestInput = it; statusText = null },
                        placeholder = {
                            Text(
                                "أدخل رابط manifest.json أو stremio://...",
                                color = Palette.TextMuted,
                                fontSize = 13.sp,
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Palette.FocusCyan,
                            unfocusedBorderColor = Palette.CardBorder,
                            focusedTextColor = Palette.Text,
                            unfocusedTextColor = Palette.Text,
                            focusedContainerColor = Palette.InputBg,
                            unfocusedContainerColor = Palette.InputBg,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AddonActionChip(
                            label = if (isInstalling) "جارٍ التثبيت..." else "تثبيت الإضافة",
                            accent = Palette.FocusCyan,
                            filled = true,
                            enabled = !isInstalling && controller != null,
                            onClick = {
                                val raw = manifestInput.trim()
                                if (raw.isBlank() || controller == null) {
                                    statusText = "يرجى لصق رابط الإضافة أولاً."
                                    return@AddonActionChip
                                }
                                isInstalling = true
                                statusText = null
                                scope.launch {
                                    val res = controller.installOrRefreshAddon(raw)
                                    isInstalling = false
                                    res.onSuccess { cfg ->
                                        if (!settings.enabled) controller.preferences.setEnabled(true)
                                        manifestInput = ""
                                        statusText = "تم تثبيت ${cfg.name} (${cfg.resources.joinToString(", ").ifBlank { "stream" }})"
                                        onAddonsChanged()
                                    }.onFailure { err ->
                                        statusText = err.message ?: "تعذّر تثبيت الإضافة"
                                    }
                                }
                            },
                        )

                        AddonActionChip(
                            label = "لصق من الحافظة",
                            accent = Palette.Text,
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) manifestInput = pasted
                            },
                        )

                        AddonActionChip(
                            label = "تحديث الكل",
                            accent = Palette.Emerald,
                            enabled = !isInstalling && controller != null && settings.addons.isNotEmpty(),
                            onClick = {
                                if (controller == null) return@AddonActionChip
                                isInstalling = true
                                statusText = "جارٍ تحديث جميع الإضافات..."
                                scope.launch {
                                    var ok = 0
                                    settings.addons.forEach { addon ->
                                        if (controller.installOrRefreshAddon(addon.manifestUrl, addon.id).isSuccess) ok++
                                    }
                                    isInstalling = false
                                    statusText = "تم تحديث $ok من ${settings.addons.size} إضافة."
                                    onAddonsChanged()
                                }
                            },
                        )

                        AddonActionChip(
                            label = "مسح كاش الإضافات",
                            accent = Palette.Gold,
                            onClick = {
                                scope.launch {
                                    sessionManager.addonCacheRepository.clearAllAddonCache()
                                    cachedCounts.clear()
                                    statusText = "تم مسح الكاش المحلي لجميع الإضافات."
                                    onAddonsChanged()
                                }
                            },
                        )

                        AddonActionChip(
                            label = if (showDirectory) "إخفاء دليل الإضافات" else "دليل الإضافات",
                            accent = Palette.FocusCyan,
                            filled = showDirectory,
                            onClick = { showDirectory = !showDirectory },
                        )

                        AddonActionChip(
                            label = "تصدير الإضافات",
                            accent = Palette.Text,
                            enabled = settings.addons.isNotEmpty(),
                            onClick = {
                                val exported = settings.addons.joinToString("\n") { it.manifestUrl.trim() }
                                clipboard.setText(AnnotatedString(exported))
                                statusText = "تم نسخ ${settings.addons.size} رابط إضافة إلى الحافظة."
                            },
                        )

                        AddonActionChip(
                            label = "استيراد من الحافظة",
                            accent = Palette.Emerald,
                            enabled = !isInstalling && controller != null,
                            onClick = {
                                if (controller == null) return@AddonActionChip
                                val raw = clipboard.getText()?.text.orEmpty()
                                val urls = Regex("(https?://\\S+|stremio://\\S+)")
                                    .findAll(raw)
                                    .map { it.value.trim().trimEnd(',', '"', '\'', ']', '}') }
                                    .distinct()
                                    .toList()
                                if (urls.isEmpty()) {
                                    statusText = "لا توجد روابط إضافات صالحة في الحافظة."
                                    return@AddonActionChip
                                }
                                isInstalling = true
                                statusText = "جارٍ استيراد ${urls.size} إضافة..."
                                scope.launch {
                                    var ok = 0
                                    urls.forEach { u ->
                                        if (controller.installOrRefreshAddon(u).isSuccess) ok++
                                    }
                                    if (ok > 0 && !settings.enabled) controller.preferences.setEnabled(true)
                                    isInstalling = false
                                    statusText = "تم استيراد $ok من ${urls.size} إضافة."
                                    onAddonsChanged()
                                }
                            },
                        )
                    }

                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText!!,
                            color = Palette.FocusCyan,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        item(key = "addons_capability_filters") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AddonCapabilityFilter.entries.forEach { filter ->
                    val active = selectedFilter == filter
                    AddonActionChip(
                        label = filter.labelAr,
                        accent = if (active) Palette.FocusCyan else Palette.TextDim,
                        filled = active,
                        onClick = { selectedFilter = filter },
                    )
                }
            }
        }

        if (showDirectory) {
            item(key = "addon_directory_section") {
                val installedUrls = remember(settings.addons) {
                    settings.addons.map { it.manifestUrl.trim().lowercase() }.toSet()
                }
                Surface(
                    color = Palette.CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Palette.FocusCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "دليل الإضافات الجاهزة (تثبيت بنقرة واحدة)",
                            color = Palette.Text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        SAHAB_ADDON_DIRECTORY.forEach { entry ->
                            val isInstalled = entry.manifestUrl.trim().lowercase() in installedUrls
                            val isBusy = installingDirUrl == entry.manifestUrl
                            Surface(
                                color = Palette.CardSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Palette.CardBorderIdle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = "${entry.name}  •  ${entry.category}",
                                            color = Palette.Text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = entry.description,
                                            color = Palette.TextDim,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    AddonActionChip(
                                        label = when {
                                            isInstalled -> "مثبّتة ✓"
                                            isBusy -> "جارٍ..."
                                            else -> "تثبيت"
                                        },
                                        accent = if (isInstalled) Palette.Emerald else Palette.FocusCyan,
                                        filled = !isInstalled,
                                        enabled = !isInstalled && !isBusy && controller != null,
                                        onClick = {
                                            if (controller == null) return@AddonActionChip
                                            installingDirUrl = entry.manifestUrl
                                            statusText = null
                                            scope.launch {
                                                val res = controller.installOrRefreshAddon(entry.manifestUrl)
                                                installingDirUrl = null
                                                res.onSuccess { cfg ->
                                                    if (!settings.enabled) controller.preferences.setEnabled(true)
                                                    statusText = "تم تثبيت ${cfg.name} من الدليل."
                                                    onAddonsChanged()
                                                }.onFailure { err ->
                                                    statusText = err.message ?: "تعذّر تثبيت ${entry.name}"
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredAddons.isEmpty()) {
            item(key = "addons_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Palette.CardSurface,
                    border = BorderStroke(1.dp, Palette.CardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (settings.addons.isEmpty()) {
                                "لا توجد إضافات مثبتة بعد. ألصق رابط manifest.json بالأعلى للبدء."
                            } else {
                                "لا توجد إضافات مطابقة لهذا الفلتر."
                            },
                            color = Palette.TextDim,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(filteredAddons, key = { _, a -> a.id }) { index, addon ->
                val isExpanded = expandedAddons[addon.id] == true
                AddonManagerCard(
                    addon = addon,
                    priorityRank = index + 1,
                    cachedItemsCount = cachedCounts[addon.id] ?: 0,
                    pingLabel = pingResults[addon.id],
                    isExpanded = isExpanded,
                    onToggleExpanded = { expandedAddons[addon.id] = !isExpanded },
                    onToggleEnabled = { enabled ->
                        controller?.preferences?.toggleAddon(addon.id, enabled)
                        onAddonsChanged()
                    },
                    onMoveUp = {
                        controller?.preferences?.moveAddon(addon.id, -1)
                        onAddonsChanged()
                    },
                    onMoveDown = {
                        controller?.preferences?.moveAddon(addon.id, 1)
                        onAddonsChanged()
                    },
                    onPing = {
                        pingResults[addon.id] = "..."
                        scope.launch {
                            val res = sessionManager.torrentBridge.pingAddon(addon.manifestUrl)
                            pingResults[addon.id] = res.fold(
                                onSuccess = { "${it}ms" },
                                onFailure = { "فشل الاتصال" },
                            )
                        }
                    },
                    onRefresh = {
                        if (controller == null) return@AddonManagerCard
                        pingResults[addon.id] = "جارٍ التحديث..."
                        scope.launch {
                            val res = controller.installOrRefreshAddon(addon.manifestUrl, addon.id)
                            pingResults[addon.id] = if (res.isSuccess) "تم التحديث" else "فشل التحديث"
                            onAddonsChanged()
                        }
                    },
                    onConfigure = {
                        runCatching { uriHandler.openUri(addon.configureUrl) }
                    },
                    onClearCache = {
                        scope.launch {
                            sessionManager.addonCacheRepository.clearAddonCache(addon.id)
                            cachedCounts[addon.id] = 0
                            pingResults[addon.id] = "تم مسح الكاش"
                            onAddonsChanged()
                        }
                    },
                    onRemove = {
                        scope.launch {
                            sessionManager.addonCacheRepository.clearAddonCache(addon.id)
                            controller?.preferences?.removeAddon(addon.id)
                            onAddonsChanged()
                        }
                    },
                    onToggleCatalog = { type, catalogId, enabled ->
                        controller?.preferences?.toggleAddonCatalog(addon.id, type, catalogId, enabled)
                        onAddonsChanged()
                    },
                    onToggleCatalogHome = { type, catalogId, showOnHome ->
                        controller?.preferences?.toggleAddonCatalogHome(addon.id, type, catalogId, showOnHome)
                        onAddonsChanged()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonManagerCard(
    addon: TorrentAddonConfig,
    priorityRank: Int,
    cachedItemsCount: Int,
    pingLabel: String?,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPing: () -> Unit,
    onRefresh: () -> Unit,
    onConfigure: () -> Unit,
    onClearCache: () -> Unit,
    onRemove: () -> Unit,
    onToggleCatalog: (String, String, Boolean) -> Unit,
    onToggleCatalogHome: (String, String, Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Palette.CardSurface,
        border = BorderStroke(1.dp, if (addon.enabled) Palette.CardBorder else Palette.CardBorder.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (addon.logo.startsWith("http")) {
                    AsyncImage(
                        model = addon.logo,
                        contentDescription = addon.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Palette.Glass),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Palette.Glass),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "#$priorityRank",
                            color = Palette.FocusCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = addon.name,
                            color = Palette.Text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (addon.version.isNotBlank()) {
                            Text(
                                text = "v${addon.version}",
                                color = Palette.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    if (addon.description.isNotBlank()) {
                        Text(
                            text = addon.description,
                            color = Palette.TextDim,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val metaLine = buildList {
                        add("الكاش: $cachedItemsCount عنصر")
                        if (!pingLabel.isNullOrBlank()) add(pingLabel)
                        if (addon.idPrefixes.isNotEmpty()) add("بادئات: ${addon.idPrefixes.take(3).joinToString(",")}")
                    }.joinToString(" • ")
                    Text(
                        text = metaLine,
                        color = Palette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Switch(
                    checked = addon.enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }

            // Capability badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (addon.hasStreams) CapabilityBadge("Stream", Palette.FocusCyan)
                if (addon.hasCatalogs) CapabilityBadge("Catalog (${addon.catalogs.size})", Palette.Emerald)
                if (addon.hasMeta) CapabilityBadge("Meta", Palette.NewBadgeBlue)
                if (addon.hasSubtitles) CapabilityBadge("Subtitles", Palette.Gold)
                if (addon.hasAddonCatalog) CapabilityBadge("Directory", Palette.Royal)
                if (addon.configurable) CapabilityBadge("Configurable", Palette.TextDim)
            }

            // Control actions
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AddonActionChip("أعلى", Palette.Text, onClick = onMoveUp)
                AddonActionChip("أسفل", Palette.Text, onClick = onMoveDown)
                AddonActionChip("فحص", Palette.Emerald, onClick = onPing)
                AddonActionChip("تحديث", Palette.FocusCyan, onClick = onRefresh)
                if (addon.configurable) {
                    AddonActionChip("إعداد", Palette.Gold, onClick = onConfigure)
                }
                if (addon.catalogs.isNotEmpty()) {
                    AddonActionChip(
                        label = if (isExpanded) "إخفاء الكتالوجات" else "الكتالوجات (${addon.catalogs.size})",
                        accent = Palette.NewBadgeBlue,
                        onClick = onToggleExpanded,
                    )
                }
                if (cachedItemsCount > 0) {
                    AddonActionChip("مسح الكاش", Palette.TextDim, onClick = onClearCache)
                }
                var confirmRemove by remember(addon.id) { mutableStateOf(false) }
                AddonActionChip(
                    label = if (confirmRemove) "تأكيد الحذف" else "حذف",
                    accent = Palette.LiveBadgeRed,
                    filled = confirmRemove,
                    onClick = {
                        if (confirmRemove) {
                            confirmRemove = false
                            onRemove()
                        } else {
                            confirmRemove = true
                        }
                    },
                )
            }

            AnimatedVisibility(visible = isExpanded && addon.catalogs.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.CardSurfaceElevated)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "التحكم في كتالوجات ${addon.name}",
                        color = Palette.Text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    addon.catalogs.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${cat.name} (${cat.type})",
                                    color = Palette.Text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val extrasInfo = buildList {
                                    if (cat.genres.isNotEmpty()) add("${cat.genres.size} تصنيف")
                                    if (cat.supportsSkip) add("صفحات")
                                    if (cat.supportsSearch) add("بحث")
                                }.joinToString(" • ")
                                if (extrasInfo.isNotBlank()) {
                                    Text(extrasInfo, color = Palette.TextMuted, fontSize = 10.sp)
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AddonActionChip(
                                    label = if (cat.showOnHome) "بالرئيسية ✓" else "مخفي بالرئيسية",
                                    accent = if (cat.showOnHome) Palette.FocusCyan else Palette.TextMuted,
                                    onClick = { onToggleCatalogHome(cat.type, cat.id, !cat.showOnHome) },
                                )
                                Switch(
                                    checked = cat.enabled,
                                    onCheckedChange = { onToggleCatalog(cat.type, cat.id, it) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun AddonActionChip(
    label: String,
    accent: Color,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (filled) accent.copy(alpha = 0.22f) else Palette.Glass,
        border = BorderStroke(1.dp, if (filled) accent else Palette.CardBorder),
    ) {
        Text(
            text = label,
            color = if (enabled) accent else Palette.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}


private data class AddonDirectoryEntry(
    val name: String,
    val category: String,
    val description: String,
    val manifestUrl: String,
)

private val SAHAB_ADDON_DIRECTORY = listOf(
    AddonDirectoryEntry(
        name = "Cinemeta",
        category = "كتالوجات + تفاصيل",
        description = "الكتالوج الرسمي للأفلام والمسلسلات وتفاصيل الحلقات من Stremio.",
        manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
    ),
    AddonDirectoryEntry(
        name = "OpenSubtitles v3",
        category = "ترجمات",
        description = "ترجمات عربية وعالمية مباشرة داخل المشغّل.",
        manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
    ),
    AddonDirectoryEntry(
        name = "Torrentio",
        category = "مصادر تشغيل",
        description = "مصادر تورنت متعددة الجودات للأفلام والمسلسلات (يدعم Debrid و TorrServer).",
        manifestUrl = "https://torrentio.strem.fun/manifest.json",
    ),
    AddonDirectoryEntry(
        name = "MediaFusion",
        category = "كتالوجات + مصادر",
        description = "كتالوجات ومصادر تشغيل متنوعة للأفلام والمسلسلات والرياضة.",
        manifestUrl = "https://mediafusion.elfhosted.com/manifest.json",
    ),
    AddonDirectoryEntry(
        name = "Streaming Catalogs",
        category = "كتالوجات",
        description = "كتالوجات منصات Netflix و Disney+ و HBO و Apple TV+.",
        manifestUrl = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
    ),
    AddonDirectoryEntry(
        name = "USA TV",
        category = "قنوات مباشرة",
        description = "قنوات تلفزيونية مباشرة متنوعة بجودات ثابتة.",
        manifestUrl = "https://848b3516657c-usatv.baby-beamup.club/manifest.json",
    ),
)
