package com.saydlawy.sahab.feature.instantwatch.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.feature.instantwatch.local.CustomEmbedServer
import com.saydlawy.sahab.data.auth.CloudInstantWatchConfig
import com.saydlawy.sahab.data.auth.UserSyncService
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import androidx.compose.runtime.LaunchedEffect
import com.saydlawy.sahab.feature.instantwatch.sync.InstantWatchQrSyncSection
import com.saydlawy.sahab.feature.torrent.presentation.TorrentSettingsPanel
import com.saydlawy.sahab.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun InstantWatchSettingsPanel(
    sessionManager: PlayerSessionManager,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val settings by sessionManager.preferences.settings.collectAsState()
    val embedServers by sessionManager.preferences.embedServers.collectAsState()
    val jsPlugins by sessionManager.preferences.jsPlugins.collectAsState()
    var feedback by remember { mutableStateOf<String?>(null) }

    var subdlKey by remember(settings.subdlApiKey) { mutableStateOf(settings.subdlApiKey) }
    var openSubKey by remember(settings.openSubtitlesApiKey) { mutableStateOf(settings.openSubtitlesApiKey) }
    var driveEnabled by remember(settings.driveEnabled) { mutableStateOf(settings.driveEnabled) }
    var driveApiKey by remember(settings.driveApiKey) { mutableStateOf(settings.driveApiKey) }
    var driveMoviesFolder by remember(settings.driveMoviesFolderId) { mutableStateOf(settings.driveMoviesFolderId) }
    var driveSeriesFolder by remember(settings.driveSeriesFolderId) { mutableStateOf(settings.driveSeriesFolderId) }
    var driveSyncing by remember { mutableStateOf(false) }
    var driveCount by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { driveCount = sessionManager.googleDriveRepository.getIndexedCount() }
    var embedName by remember { mutableStateOf("") }
    var embedMovieUrl by remember { mutableStateOf("") }
    var embedTvUrl by remember { mutableStateOf("") }
    var editingEmbedId by remember { mutableStateOf<String?>(null) }
    var expandedEmbedId by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("إعدادات المشاهدة الفورية", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)

        if (!feedback.isNullOrBlank()) {
            Text(feedback.orEmpty(), color = Palette.Emerald, style = MaterialTheme.typography.bodySmall)
        }

        SettingsAccordionCard(
            title = "نقل الإعدادات بين الأجهزة (QR)",
            subtitle = "مزامنة فورية أوفلاين (Wi-Fi) أو أونلاين",
            initiallyExpanded = true,
        ) {
            InstantWatchQrSyncSection(sessionManager = sessionManager, onFeedback = { feedback = it })
        }

        SettingsAccordionCard(
            title = "التفضيلات العامة",
            subtitle = "تفعيل الخدمة والترجمة التلقائية وسجل المشاهدة",
        ) {
            SettingToggleRow("تفعيل المشاهدة الفورية", "إظهار وإتاحة ميزة المشاهدة الفورية", settings.enabled) { enabled ->
                sessionManager.preferences.setEnabled(enabled)
                if (!enabled) sessionManager.onServiceDisabledOrSignedOut()
            }
            SettingToggleRow("الترجمة العربية التلقائية", "البحث التلقائي عن الترجمة العربية", settings.autoArabicSubtitles) {
                sessionManager.preferences.setAutoArabicSubtitles(it)
            }
            SettingToggleRow("حفظ تقدم المشاهدة محلياً", "الاحتفاظ بموضع التوقف على الجهاز فقط", settings.saveProgressLocally) {
                sessionManager.preferences.setSaveProgressLocally(it)
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        sessionManager.orchestrator.clearHistory()
                        feedback = "تم مسح سجل المشاهدة الفورية بنجاح."
                    }
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Danger),
            ) { Text("مسح سجل المشاهدة الفورية") }
        }

        SettingsAccordionCard(
            title = "إضافات سحاب (JS Plugins)",
            subtitle = "إضافات مستقلة بملفات .js للبحث والمشاهدة",
            badge = "${jsPlugins.size}",
        ) {
            JsPluginsSettingsSection(
                sessionManager = sessionManager,
                onFeedback = { feedback = it },
            )
        }

        SettingsAccordionCard(
            title = "سيرفرات Embed المخصصة",
            subtitle = "إدارة وترتيب روابط المشاهدة المباشرة",
            badge = "${embedServers.size}",
        ) {
            OutlinedTextField(value = embedName, onValueChange = { embedName = it }, label = { Text("اسم السيرفر (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = embedMovieUrl, onValueChange = { embedMovieUrl = it }, label = { Text("رابط الأفلام (أو رابط مباشر)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = embedTvUrl, onValueChange = { embedTvUrl = it }, label = { Text("رابط المسلسلات (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val mUrl = embedMovieUrl.trim()
                    if (mUrl.isBlank()) { feedback = "أدخل رابط الأفلام أولاً"; return@Button }
                    val name = embedName.trim().ifBlank { "سيرفر ${embedServers.size + 1}" }
                    sessionManager.preferences.addOrUpdateEmbedServer(
                        CustomEmbedServer(id = editingEmbedId.orEmpty(), name = name, movieUrlTemplate = mUrl, tvUrlTemplate = embedTvUrl.trim()),
                    )
                    embedName = ""; embedMovieUrl = ""; embedTvUrl = ""; editingEmbedId = null
                    feedback = "تم حفظ السيرفر بنجاح."
                }) { Text(if (editingEmbedId != null) "حفظ التعديل" else "+ إضافة سيرفر") }
                if (editingEmbedId != null) {
                    TextButton(onClick = { embedName = ""; embedMovieUrl = ""; embedTvUrl = ""; editingEmbedId = null }) { Text("إلغاء") }
                }
            }

            embedServers.forEach { srv ->
                CompactGearItemRow(
                    title = srv.name,
                    subtitle = srv.movieUrlTemplate,
                    checked = srv.enabled,
                    onCheckedChange = { sessionManager.preferences.toggleEmbedServer(srv.id, it) },
                    expanded = expandedEmbedId == srv.id,
                    onToggleGear = { expandedEmbedId = if (expandedEmbedId == srv.id) null else srv.id },
                ) {
                    TextButton(onClick = {
                        editingEmbedId = srv.id; embedName = srv.name; embedMovieUrl = srv.movieUrlTemplate; embedTvUrl = srv.tvUrlTemplate
                    }) { Text("تعديل", fontSize = 12.sp) }
                    TextButton(onClick = { sessionManager.preferences.moveEmbedServer(srv.id, -1) }) { Text("↑", fontSize = 14.sp) }
                    TextButton(onClick = { sessionManager.preferences.moveEmbedServer(srv.id, 1) }) { Text("↓", fontSize = 14.sp) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        sessionManager.preferences.removeEmbedServer(srv.id)
                        if (expandedEmbedId == srv.id) expandedEmbedId = null
                    }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Danger)) { Text("حذف", fontSize = 12.sp) }
                }
            }
        }

        SettingsAccordionCard(
            title = "مكتبة Google Drive (عائلية)",
            subtitle = "تشغيل مباشر لملفات MKV ومزامنة المفتاح مع Firebase",
            badge = if (driveCount > 0) "$driveCount" else null,
        ) {
            SettingToggleRow("تفعيل مصدر Google Drive", "تشغيل مباشر من مجلدات Google Drive", driveEnabled) { driveEnabled = it }
            OutlinedTextField(value = driveApiKey, onValueChange = { driveApiKey = it }, label = { Text("Google Drive API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = driveMoviesFolder, onValueChange = { driveMoviesFolder = it }, label = { Text("معرّف أو رابط مجلد الأفلام") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = driveSeriesFolder, onValueChange = { driveSeriesFolder = it }, label = { Text("معرّف أو رابط مجلد المسلسلات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    sessionManager.preferences.setDriveConfig(driveEnabled, driveApiKey, driveMoviesFolder, driveSeriesFolder)
                    val saved = sessionManager.preferences.settings.value
                    scope.launch {
                        runCatching {
                            UserSyncService().saveInstantWatchConfig(
                                CloudInstantWatchConfig(
                                    driveEnabled = saved.driveEnabled,
                                    driveApiKey = saved.driveApiKey,
                                    driveMoviesFolderId = saved.driveMoviesFolderId,
                                    driveSeriesFolderId = saved.driveSeriesFolderId,
                                    subdlApiKey = saved.subdlApiKey,
                                    openSubtitlesApiKey = saved.openSubtitlesApiKey,
                                )
                            )
                        }
                    }
                    feedback = "تم حفظ إعدادات Google Drive ورفعها إلى Firebase."
                }) { Text("حفظ ومزامنة") }
                Button(
                    enabled = !driveSyncing,
                    onClick = {
                        sessionManager.preferences.setDriveConfig(driveEnabled, driveApiKey, driveMoviesFolder, driveSeriesFolder)
                        driveSyncing = true
                        feedback = "جارٍ فهرسة مجلدات Google Drive..."
                        scope.launch {
                            val res = sessionManager.googleDriveRepository.syncIndex()
                            driveSyncing = false
                            driveCount = res.totalFiles
                            feedback = res.error ?: "تمت الفهرسة: ${res.moviesCount} فيلم و ${res.seriesCount} حلقة."
                        }
                    },
                ) { Text(if (driveSyncing) "جارٍ الفهرسة..." else "تحديث الفهرس الآن") }
            }
        }

        SettingsAccordionCard(
            title = "مفاتيح الترجمة (API)",
            subtitle = "SubDL و OpenSubtitles (اختياري)",
        ) {
            OutlinedTextField(value = subdlKey, onValueChange = { subdlKey = it }, label = { Text("مفتاح SubDL API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = openSubKey, onValueChange = { openSubKey = it }, label = { Text("مفتاح OpenSubtitles API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                sessionManager.preferences.setSubtitleApiKeys(subdlKey.trim(), openSubKey.trim())
                feedback = "تم حفظ مفاتيح الترجمة."
            }) { Text("حفظ مفاتيح الترجمة") }
        }

        sessionManager.torrentController?.let { torrentCtrl ->
            val addonsCount by torrentCtrl.preferences.settings.collectAsState()
            SettingsAccordionCard(
                title = "إضافات Stremio والتورنت",
                subtitle = "إدارة الإضافات ومحرك التشغيل",
                badge = "${addonsCount.addons.size}",
            ) {
                TorrentSettingsPanel(controller = torrentCtrl)
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = Palette.TextDim, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
