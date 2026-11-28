package com.saydlawy.sahab.feature.instantwatch.presentation

import com.saydlawy.sahab.ui.theme.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import com.saydlawy.sahab.feature.torrent.presentation.TorrentSettingsPanel
import kotlinx.coroutines.launch

@Composable
fun InstantWatchSettingsPanel(
    sessionManager: PlayerSessionManager,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val settings by sessionManager.preferences.settings.collectAsState()
    var feedback by remember { mutableStateOf<String?>(null) }

    var subdlKey by remember(settings.subdlApiKey) { mutableStateOf(settings.subdlApiKey) }
    var openSubKey by remember(settings.openSubtitlesApiKey) { mutableStateOf(settings.openSubtitlesApiKey) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Palette.CardSurface, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "إعدادات المشاهدة الفورية",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "وحدة مشاهدة معزولة بالكامل تعتمد على TMDB والمشغل المحمي دون التأثير على IPTV.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextDim,
        )

        SettingToggleRow(
            title = "تفعيل المشاهدة الفورية",
            subtitle = "إظهار وإتاحة ميزة المشاهدة الفورية للمستخدم المسجل",
            checked = settings.enabled,
            onCheckedChange = { enabled ->
                sessionManager.preferences.setEnabled(enabled)
                if (!enabled) sessionManager.onServiceDisabledOrSignedOut()
            },
        )

        SettingToggleRow(
            title = "الترجمة العربية التلقائية",
            subtitle = "البحث التلقائي عن الترجمة العربية عبر المحرك المستقل",
            checked = settings.autoArabicSubtitles,
            onCheckedChange = { sessionManager.preferences.setAutoArabicSubtitles(it) },
        )

        SettingToggleRow(
            title = "حفظ تقدم المشاهدة محلياً",
            subtitle = "الاحتفاظ بآخر المشاهدات وموضع التوقف على الجهاز فقط",
            checked = settings.saveProgressLocally,
            onCheckedChange = { sessionManager.preferences.setSaveProgressLocally(it) },
        )

        HorizontalDivider(color = Palette.CardSurfaceElevated)

        Text(
            text = "مفاتيح محركات الترجمة (اختياري)",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "أضف مفتاح SubDL أو OpenSubtitles الرسمي للحصول على ترجمات عربية بشرية أدق. بدون مفاتيح يعمل المصدر المجاني تلقائياً.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextDim,
        )

        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFF3B82F6),
            unfocusedBorderColor = Palette.CardBorderIdle,
            focusedLabelColor = Palette.Glow,
            unfocusedLabelColor = Palette.TextDim,
            cursorColor = Palette.Glow,
        )

        OutlinedTextField(
            value = subdlKey,
            onValueChange = { subdlKey = it },
            label = { Text("مفتاح SubDL API") },
            placeholder = { Text("اختياري — الأفضل للترجمات العربية", color = Palette.TextMuted) },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().tvFieldEscape(),
        )

        OutlinedTextField(
            value = openSubKey,
            onValueChange = { openSubKey = it },
            label = { Text("مفتاح OpenSubtitles API") },
            placeholder = { Text("اختياري — لاستبعاد الترجمة الآلية", color = Palette.TextMuted) },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().tvFieldEscape(),
        )

        Button(
            onClick = {
                sessionManager.preferences.setSubtitleApiKeys(subdlKey, openSubKey)
                feedback = "تم حفظ مفاتيح الترجمة بنجاح."
            },
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Royal),
        ) {
            Text("حفظ مفاتيح الترجمة", color = Color.White)
        }

        HorizontalDivider(color = Palette.CardSurfaceElevated)

        sessionManager.torrentController?.let { torrentCtrl ->
            TorrentSettingsPanel(controller = torrentCtrl)
            HorizontalDivider(color = Palette.CardSurfaceElevated)
        }

        Spacer(Modifier.height(2.dp))

        OutlinedButton(
            onClick = {
                scope.launch {
                    sessionManager.orchestrator.clearHistory()
                    feedback = "تم مسح سجل المشاهدة الفورية بنجاح."
                }
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Danger),
        ) {
            Text("مسح سجل المشاهدة الفورية")
        }

        if (!feedback.isNullOrBlank()) {
            Text(
                text = feedback.orEmpty(),
                color = Palette.Emerald,
                style = MaterialTheme.typography.bodySmall,
            )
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
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    // The whole row is the single D-pad focus target (OK toggles the switch) and shows a clear focus ring.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Palette.FocusCyan else Color.Transparent,
                shape = shape,
            )
            .background(Palette.CardSurfaceElevated, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = Palette.TextDim,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
