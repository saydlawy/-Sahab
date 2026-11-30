package com.saydlawy.sahab.feature.torrent.presentation

import com.saydlawy.sahab.ui.theme.Palette
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import com.saydlawy.sahab.feature.torrent.data.TorrentFeatureController
import com.saydlawy.sahab.feature.torrent.domain.TorrentAddonConfig
import com.saydlawy.sahab.feature.torrent.domain.TorrentEngineMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TorrentSettingsPanel(
    controller: TorrentFeatureController,
    modifier: Modifier = Modifier,
) {
    val settings by controller.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var torrUrl by remember(settings.torrServerUrl) { mutableStateOf(settings.torrServerUrl) }
    var torrUser by remember(settings.torrServerUser) { mutableStateOf(settings.torrServerUser) }
    var torrPass by remember(settings.torrServerPass) { mutableStateOf(settings.torrServerPass) }
    var debridKey by remember(settings.debridApiKey) { mutableStateOf(settings.debridApiKey) }
    var showDebridKey by remember { mutableStateOf(false) }

    val uriHandler = LocalUriHandler.current
    var newAddonUrl by remember { mutableStateOf("") }
    var newAddonName by remember { mutableStateOf("") }
    var editingAddonId by remember { mutableStateOf<String?>(null) }
    var editAddonName by remember { mutableStateOf("") }
    var editAddonUrl by remember { mutableStateOf("") }
    var expandedCatalogsAddonId by remember { mutableStateOf<String?>(null) }
    var expandedActionsAddonId by remember { mutableStateOf<String?>(null) }
    var busyAddonId by remember { mutableStateOf<String?>(null) }
    var isTestingServer by remember { mutableStateOf(false) }
    var isAddingAddon by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Palette.CinematicBgSecondary,
        border = BorderStroke(1.dp, Palette.CardBorderIdle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "مصادر 4K / Blu-ray (تورنت)",
                    color = Palette.FocusCyan,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "تشغيل مباشر بدون إعلانات عبر إضافات Stremio مع TorrServer أو Debrid.",
                    color = Palette.TextDim,
                    fontSize = 12.sp,
                )
            }

            SettingsToggleRow(
                title = "تفعيل مصادر 4K / Blu-ray",
                subtitle = "إظهار زر المصادر في صفحة تفاصيل الأفلام والمسلسلات",
                checked = settings.enabled,
                onCheckedChange = { controller.preferences.setEnabled(it) },
            )

            if (settings.enabled) {
                SettingsToggleRow(
                    title = "تفضيل الترجمة العربية المدمجة",
                    subtitle = "اختيار المسار العربي تلقائياً داخل ملفات MKV / Blu-ray",
                    checked = settings.preferArabicSubtitle,
                    onCheckedChange = { controller.preferences.setPreferArabicSubtitle(it) },
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "محرك التشغيل",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TorrentEngineMode.entries.forEach { mode ->
                            SettingsActionChip(
                                label = mode.labelAr,
                                selected = settings.engineMode == mode,
                                onClick = { controller.preferences.setEngineMode(mode) },
                            )
                        }
                    }
                }

                if (settings.engineMode == TorrentEngineMode.AUTO || settings.engineMode == TorrentEngineMode.TORRSERVER) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Palette.CardSurface, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "إعدادات TorrServer (مجاني)",
                            color = Palette.Text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        DarkTextField(
                            value = torrUrl,
                            onValueChange = { torrUrl = it },
                            label = "عنوان السيرفر (مثال: http://127.0.0.1:8090 أو IP اللابتوب)",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DarkTextField(
                                value = torrUser,
                                onValueChange = { torrUser = it },
                                label = "اسم المستخدم (اختياري)",
                                modifier = Modifier.weight(1f),
                            )
                            DarkTextField(
                                value = torrPass,
                                onValueChange = { torrPass = it },
                                label = "كلمة المرور (اختياري)",
                                isSecret = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingsActionChip(
                                label = "حفظ إعدادات السيرفر",
                                selected = true,
                                onClick = {
                                    controller.preferences.setTorrServer(torrUrl, torrUser, torrPass)
                                    statusIsError = false
                                    statusMessage = "تم حفظ عنوان TorrServer."
                                },
                            )
                            SettingsActionChip(
                                label = if (isTestingServer) "جارٍ الاختبار..." else "اختبار الاتصال",
                                selected = false,
                                enabled = !isTestingServer,
                                onClick = {
                                    controller.preferences.setTorrServer(torrUrl, torrUser, torrPass)
                                    isTestingServer = true
                                    statusMessage = null
                                    scope.launch {
                                        val res = controller.testTorrServerConnection()
                                        isTestingServer = false
                                        res.onSuccess { msg ->
                                            statusIsError = false
                                            statusMessage = "TorrServer: $msg"
                                        }.onFailure { err ->
                                            statusIsError = true
                                            statusMessage = "فشل الاتصال بـ TorrServer: ${err.message ?: "تحقق من العنوان"}"
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                if (settings.engineMode != TorrentEngineMode.TORRSERVER) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Palette.CardSurface, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "مفتاح Debrid (Real-Debrid / TorBox)",
                            color = Palette.Text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        DarkTextField(
                            value = debridKey,
                            onValueChange = { debridKey = it },
                            label = "مفتاح API",
                            isSecret = !showDebridKey,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingsActionChip(
                                label = "حفظ المفتاح",
                                selected = true,
                                onClick = {
                                    controller.preferences.setDebridApiKey(debridKey)
                                    statusIsError = false
                                    statusMessage = "تم حفظ مفتاح Debrid محلياً."
                                },
                            )
                            SettingsActionChip(
                                label = if (showDebridKey) "إخفاء المفتاح" else "إظهار المفتاح",
                                selected = false,
                                onClick = { showDebridKey = !showDebridKey },
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Palette.CardSurface, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "إضافات Stremio (لجلب روابط 4K / Blu-ray)",
                        color = Palette.Text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    DarkTextField(
                        value = newAddonUrl,
                        onValueChange = { newAddonUrl = it },
                        label = "رابط Manifest (https://... أو stremio://...)",
                    )
                    DarkTextField(
                        value = newAddonName,
                        onValueChange = { newAddonName = it },
                        label = "اسم الإضافة (اختياري - يُجلب تلقائياً)",
                    )
                    SettingsActionChip(
                        label = if (isAddingAddon) "جارٍ فحص Manifest والإضافة..." else "+ تثبيت إضافة Stremio",
                        selected = true,
                        enabled = !isAddingAddon,
                        onClick = {
                            val normalized = TorrentAddonConfig.normalizeManifestUrl(newAddonUrl)
                            if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
                                statusIsError = true
                                statusMessage = "يجب أن يبدأ رابط الإضافة بـ https:// أو http:// أو stremio://"
                                return@SettingsActionChip
                            }
                            isAddingAddon = true
                            statusMessage = null
                            scope.launch {
                                val res = controller.installOrRefreshAddon(
                                    manifestUrl = normalized,
                                    customName = newAddonName,
                                )
                                res.onSuccess { installed ->
                                    newAddonUrl = ""
                                    newAddonName = ""
                                    statusIsError = false
                                    statusMessage = "تم تثبيت «${installed.name}» بنجاح (${installed.catalogs.size} كتالوج)."
                                }.onFailure { err ->
                                    statusIsError = true
                                    statusMessage = "تعذّر قراءة Manifest: ${err.message ?: "تحقق من الرابط"}"
                                }
                                isAddingAddon = false
                            }
                        },
                    )

                    if (settings.addons.isEmpty()) {
                        Text(
                            text = "لا توجد إضافات مضافة بعد. أضف رابط manifest.json أو stremio:// لبدء التثبيت.",
                            color = Palette.TextDim,
                            fontSize = 12.sp,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            settings.addons.forEachIndexed { index, addon ->
                                val isEditing = editingAddonId == addon.id
                                val isCatalogsOpen = expandedCatalogsAddonId == addon.id
                                val isBusy = busyAddonId == addon.id
                                val badges = buildList {
                                    if (addon.version.isNotBlank()) add("v${addon.version}")
                                    if (addon.hasStreams) add("بث")
                                    if (addon.hasCatalogs) add("كتالوجات (${addon.catalogs.size})")
                                    if (addon.hasMeta) add("تفاصيل")
                                    if (addon.hasSubtitles) add("ترجمة")
                                    if (addon.configurable) add("قابل للإعداد")
                                }.joinToString(" • ")

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Palette.CardSurfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (addon.enabled) Palette.CardBorderIdle else Palette.CardBorderIdle.copy(alpha = 0.4f),
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val isGearOpen = expandedActionsAddonId == addon.id
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = addon.name,
                                                    color = if (addon.enabled) Color.White else Palette.TextDim,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (badges.isNotBlank()) {
                                                    Text(
                                                        text = badges,
                                                        color = Palette.FocusCyan,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Switch(
                                                checked = addon.enabled,
                                                onCheckedChange = { controller.preferences.toggleAddon(addon.id, it) },
                                            )
                                            IconButton(
                                                onClick = { expandedActionsAddonId = if (isGearOpen) null else addon.id },
                                                modifier = Modifier.size(36.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Settings,
                                                    contentDescription = "إعدادات الإضافة",
                                                    tint = if (isGearOpen) Color.White else Palette.TextDim,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }

                                        AnimatedVisibility(visible = isGearOpen) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (addon.description.isNotBlank()) {
                                                    Text(
                                                        text = addon.description,
                                                        color = Palette.TextDim,
                                                        fontSize = 11.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Text(
                                                    text = addon.manifestUrl,
                                                    color = Palette.TextDim.copy(alpha = 0.75f),
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                            SettingsActionChip(
                                                label = if (isEditing) "إغلاق التعديل" else "تعديل",
                                                selected = isEditing,
                                                onClick = {
                                                    if (isEditing) {
                                                        editingAddonId = null
                                                    } else {
                                                        editingAddonId = addon.id
                                                        editAddonName = addon.name
                                                        editAddonUrl = addon.manifestUrl
                                                    }
                                                },
                                            )
                                            if (addon.configurable) {
                                                SettingsActionChip(
                                                    label = "إعدادات الإضافة",
                                                    selected = false,
                                                    onClick = {
                                                        runCatching { uriHandler.openUri(addon.configureUrl) }
                                                            .onFailure {
                                                                statusIsError = true
                                                                statusMessage = "تعذّر فتح صفحة الإعدادات: ${addon.configureUrl}"
                                                            }
                                                    },
                                                )
                                            }
                                            SettingsActionChip(
                                                label = if (isBusy) "جارٍ التحديث..." else "تحديث",
                                                selected = false,
                                                enabled = !isBusy,
                                                onClick = {
                                                    busyAddonId = addon.id
                                                    scope.launch {
                                                        controller.installOrRefreshAddon(
                                                            manifestUrl = addon.manifestUrl,
                                                            existingId = addon.id,
                                                        ).onSuccess { refreshed ->
                                                            statusIsError = false
                                                            statusMessage = "تم تحديث «${refreshed.name}» (${refreshed.catalogs.size} كتالوج)."
                                                        }.onFailure { err ->
                                                            statusIsError = true
                                                            statusMessage = "فشل تحديث الإضافة: ${err.message}"
                                                        }
                                                        busyAddonId = null
                                                    }
                                                },
                                            )
                                            if (addon.catalogs.isNotEmpty()) {
                                                SettingsActionChip(
                                                    label = if (isCatalogsOpen) "إخفاء الكتالوجات" else "الكتالوجات (${addon.catalogs.count { it.enabled }}/${addon.catalogs.size})",
                                                    selected = isCatalogsOpen,
                                                    onClick = {
                                                        expandedCatalogsAddonId = if (isCatalogsOpen) null else addon.id
                                                    },
                                                )
                                            }
                                            if (index > 0) {
                                                SettingsActionChip(
                                                    label = "↑",
                                                    selected = false,
                                                    onClick = { controller.preferences.moveAddon(addon.id, -1) },
                                                )
                                            }
                                            if (index < settings.addons.lastIndex) {
                                                SettingsActionChip(
                                                    label = "↓",
                                                    selected = false,
                                                    onClick = { controller.preferences.moveAddon(addon.id, 1) },
                                                )
                                            }
                                            SettingsActionChip(
                                                label = "حذف",
                                                selected = false,
                                                isDanger = true,
                                                onClick = {
                                                    if (editingAddonId == addon.id) editingAddonId = null
                                                    if (expandedCatalogsAddonId == addon.id) expandedCatalogsAddonId = null
                                                    if (expandedActionsAddonId == addon.id) expandedActionsAddonId = null
                                                    controller.preferences.removeAddon(addon.id)
                                                },
                                            )
                                                }
                                            }
                                        }

                                        if (isEditing) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                DarkTextField(
                                                    value = editAddonName,
                                                    onValueChange = { editAddonName = it },
                                                    label = "اسم الإضافة",
                                                )
                                                DarkTextField(
                                                    value = editAddonUrl,
                                                    onValueChange = { editAddonUrl = it },
                                                    label = "رابط Manifest (أو الرابط الجديد بعد الإعداد)",
                                                )
                                                SettingsActionChip(
                                                    label = if (isBusy) "جارٍ الحفظ..." else "حفظ وإعادة فحص Manifest",
                                                    selected = true,
                                                    enabled = !isBusy,
                                                    onClick = {
                                                        val normalized = TorrentAddonConfig.normalizeManifestUrl(editAddonUrl)
                                                        if (!normalized.startsWith("http")) {
                                                            statusIsError = true
                                                            statusMessage = "الرابط غير صالح"
                                                            return@SettingsActionChip
                                                        }
                                                        busyAddonId = addon.id
                                                        scope.launch {
                                                            controller.installOrRefreshAddon(
                                                                manifestUrl = normalized,
                                                                existingId = addon.id,
                                                                customName = editAddonName,
                                                            ).onSuccess { saved ->
                                                                editingAddonId = null
                                                                statusIsError = false
                                                                statusMessage = "تم حفظ وتحديث «${saved.name}» بنجاح."
                                                            }.onFailure { err ->
                                                                controller.preferences.updateAddon(addon.id) {
                                                                    it.copy(
                                                                        name = editAddonName.trim().ifBlank { it.name },
                                                                        manifestUrl = normalized,
                                                                    )
                                                                }
                                                                editingAddonId = null
                                                                statusIsError = false
                                                                statusMessage = "تم حفظ التعديل محلياً (تعذّر الاتصال بـ Manifest: ${err.message})."
                                                            }
                                                            busyAddonId = null
                                                        }
                                                    },
                                                )
                                            }
                                        }

                                        if (isCatalogsOpen && addon.catalogs.isNotEmpty()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "تحكم بالكتالوجات المعروضة في الشاشة الرئيسية:",
                                                    color = Palette.TextDim,
                                                    fontSize = 11.sp,
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    addon.catalogs.forEach { cat ->
                                                        val typeLabel = when (cat.type.lowercase()) {
                                                            "movie" -> "أفلام"
                                                            "series" -> "مسلسلات"
                                                            "anime" -> "أنمي"
                                                            else -> cat.type
                                                        }
                                                        SettingsActionChip(
                                                            label = "${if (cat.enabled) "✓ " else ""}${cat.name.ifBlank { cat.id }} ($typeLabel)",
                                                            selected = cat.enabled,
                                                            onClick = {
                                                                controller.preferences.toggleAddonCatalog(
                                                                    addonId = addon.id,
                                                                    type = cat.type,
                                                                    catalogId = cat.id,
                                                                    enabled = !cat.enabled,
                                                                )
                                                            },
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

                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage!!,
                        color = if (statusIsError) Palette.Danger else Color(0xFF6EE7B7),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onCheckedChange(!checked) },
        shape = RoundedCornerShape(12.dp),
        color = if (focused) Palette.CardSurfaceElevated else Palette.CardSurface,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Palette.FocusCyan else Palette.CardBorderIdle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(text = subtitle, color = Palette.TextDim, fontSize = 11.sp)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun DarkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isSecret: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Palette.Text,
            focusedBorderColor = Palette.FocusCyan,
            unfocusedBorderColor = Palette.CardBorderIdle,
            focusedLabelColor = Palette.FocusCyan,
            unfocusedLabelColor = Palette.TextDim,
            cursorColor = Palette.FocusCyan,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SettingsActionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    isDanger: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val bg = when {
        isDanger && focused -> Color(0xFF4C1D24)
        isDanger -> Color(0xFF2A161B)
        selected -> primary
        focused -> Palette.CardBorderIdle
        else -> Color.Transparent
    }
    val border = when {
        focused -> primary
        isDanger -> Color(0xFF7F1D1D)
        selected -> primary
        else -> Palette.CardBorderIdle
    }
    val textColor = when {
        isDanger -> Color(0xFFFCA5A5)
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> Color.White
    }
    Surface(
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(if (focused) 2.dp else 1.dp, border),
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
