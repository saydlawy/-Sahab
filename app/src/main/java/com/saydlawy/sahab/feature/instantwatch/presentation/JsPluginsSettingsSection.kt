package com.saydlawy.sahab.feature.instantwatch.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import com.saydlawy.sahab.feature.instantwatch.plugins.JsPluginRuntime
import com.saydlawy.sahab.feature.instantwatch.plugins.SahabJsPlugin
import com.saydlawy.sahab.ui.theme.Palette

@Composable
internal fun JsPluginsSettingsSection(
    sessionManager: PlayerSessionManager,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val plugins by sessionManager.preferences.jsPlugins.collectAsState()

    var pluginName by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var scriptCode by remember { mutableStateOf("") }
    var pluginVersion by remember { mutableStateOf("1.0") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var showCodeField by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        }.onSuccess { content ->
            if (content.isBlank()) {
                onFeedback("الملف المختار فارغ.")
                return@onSuccess
            }
            scriptCode = content
            val (metaName, metaVer) = JsPluginRuntime.extractPluginMeta(content)
            if (!metaName.isNullOrBlank()) pluginName = metaName
            if (!metaVer.isNullOrBlank()) pluginVersion = metaVer
            onFeedback("تم تحميل ملف الإضافة. أدخل Base URL ثم اضغط حفظ.")
        }.onFailure {
            onFeedback("تعذّر قراءة ملف الإضافة: ${it.message}")
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) {
            Text("📂 رفع ملف .js")
        }
        TextButton(onClick = { showCodeField = !showCodeField }) {
            Text(if (showCodeField) "إخفاء الكود" else "لصق/عرض الكود", fontSize = 12.sp)
        }
    }

    OutlinedTextField(
        value = pluginName,
        onValueChange = { pluginName = it },
        label = { Text("اسم الإضافة") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = baseUrl,
        onValueChange = { baseUrl = it },
        label = { Text("الدومين الرئيسي (Base URL) مثل https://example.com") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    if (showCodeField || scriptCode.isNotBlank()) {
        OutlinedTextField(
            value = scriptCode,
            onValueChange = { scriptCode = it },
            label = { Text("كود الإضافة (.js) — ${scriptCode.length} حرف") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            if (scriptCode.isBlank()) {
                onFeedback("ارفع ملف .js أو الصق كود الإضافة أولاً.")
                return@Button
            }
            if (baseUrl.isBlank()) {
                onFeedback("أدخل الدومين الرئيسي (Base URL) للموقع.")
                return@Button
            }
            sessionManager.preferences.addOrUpdateJsPlugin(
                SahabJsPlugin(
                    id = editingId.orEmpty(),
                    name = pluginName.trim().ifBlank { "إضافة ${plugins.size + 1}" },
                    baseUrl = baseUrl.trim(),
                    scriptCode = scriptCode,
                    version = pluginVersion,
                ),
            )
            pluginName = ""; baseUrl = ""; scriptCode = ""; pluginVersion = "1.0"
            editingId = null; showCodeField = false
            onFeedback("تم حفظ الإضافة بنجاح.")
        }) {
            Text(if (editingId != null) "حفظ التعديل" else "+ حفظ الإضافة")
        }
        if (editingId != null) {
            TextButton(onClick = {
                pluginName = ""; baseUrl = ""; scriptCode = ""; pluginVersion = "1.0"
                editingId = null; showCodeField = false
            }) { Text("إلغاء") }
        }
    }

    plugins.forEach { pl ->
        CompactGearItemRow(
            title = "${pl.name} (v${pl.version})",
            subtitle = pl.baseUrl.ifBlank { "لم يتم ضبط Base URL" },
            checked = pl.enabled,
            onCheckedChange = { sessionManager.preferences.toggleJsPlugin(pl.id, it) },
            expanded = expandedId == pl.id,
            onToggleGear = { expandedId = if (expandedId == pl.id) null else pl.id },
        ) {
            TextButton(onClick = {
                editingId = pl.id
                pluginName = pl.name
                baseUrl = pl.baseUrl
                scriptCode = pl.scriptCode
                pluginVersion = pl.version
                showCodeField = false
            }) { Text("تعديل", fontSize = 12.sp) }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    sessionManager.preferences.removeJsPlugin(pl.id)
                    if (expandedId == pl.id) expandedId = null
                    onFeedback("تم حذف الإضافة.")
                },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Danger),
            ) { Text("حذف", fontSize = 12.sp) }
        }
    }
}
