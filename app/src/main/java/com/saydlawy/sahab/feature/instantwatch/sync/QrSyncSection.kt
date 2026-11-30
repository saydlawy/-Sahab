package com.saydlawy.sahab.feature.instantwatch.sync

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.saydlawy.sahab.feature.instantwatch.player.PlayerSessionManager
import com.saydlawy.sahab.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun InstantWatchQrSyncSection(
    sessionManager: PlayerSessionManager,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showReceiveDialog by remember { mutableStateOf(false) }
    var scannedSession by remember { mutableStateOf<QrPairSession?>(null) }
    var showManualCodeDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("نقل إعدادات المشاهدة الفورية (QR)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "اعرض QR على الشاشة المستقبِلة، ثم امسحه من الجهاز الذي عليه الإعدادات لتختار ما تريد نقله (أوفلاين Wi-Fi أو أونلاين).",
            color = Palette.TextDim, fontSize = 12.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showReceiveDialog = true },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(50),
            ) { Text("استقبال (عرض QR)", fontSize = 12.sp) }
            OutlinedButton(
                onClick = {
                    val opts = GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
                    GmsBarcodeScanning.getClient(context, opts).startScan()
                        .addOnSuccessListener { barcode ->
                            val parsed = barcode.rawValue?.let { QrPairSession.parse(it) }
                            if (parsed != null) scannedSession = parsed
                            else onFeedback("الكود الممسوح غير صالح لسحاب")
                        }
                        .addOnFailureListener { showManualCodeDialog = true }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(50),
            ) { Text("إرسال (مسح QR)", color = Color.White, fontSize = 12.sp) }
        }
        TextButton(onClick = { showManualCodeDialog = true }) {
            Text("أو إدخال كود الشاشة يدوياً", color = Palette.TextDim, fontSize = 12.sp)
        }
    }

    if (showReceiveDialog) {
        ReceiveQrDialog(
            sessionManager = sessionManager,
            onDismiss = { showReceiveDialog = false },
            onReceived = { msg -> showReceiveDialog = false; onFeedback(msg) },
        )
    }

    if (showManualCodeDialog) {
        var codeInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualCodeDialog = false },
            title = { Text("إدخال كود الشاشة") },
            text = {
                OutlinedTextField(
                    value = codeInput, onValueChange = { codeInput = it.uppercase() },
                    label = { Text("الكود (مثلاً 7K9P2M)") }, singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = QrPairSession.parse(codeInput)
                    showManualCodeDialog = false
                    if (parsed != null) scannedSession = parsed else onFeedback("الكود غير صحيح")
                }) { Text("متابعة") }
            },
            dismissButton = { TextButton(onClick = { showManualCodeDialog = false }) { Text("إلغاء") } },
        )
    }

    scannedSession?.let { target ->
        SendSelectDialog(
            sessionManager = sessionManager,
            target = target,
            onDismiss = { scannedSession = null },
            onSent = { msg -> scannedSession = null; onFeedback(msg) },
        )
    }
}

@Composable
private fun ReceiveQrDialog(
    sessionManager: PlayerSessionManager,
    onDismiss: () -> Unit,
    onReceived: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pairSession by remember { mutableStateOf<QrPairSession?>(null) }
    val qrBitmap = remember(pairSession) { pairSession?.let { QrBitmapGenerator.generate(it.toQrUri(), 512) } }

    DisposableEffect(Unit) {
        val receiver = QrSyncReceiverSession(scope) { payload, channel ->
            val items = InstantWatchQrSync.applyPayload(
                payload, sessionManager.preferences, sessionManager.torrentController?.preferences,
            )
            onReceived("تم الاستقبال ($channel): ${items.joinToString("، ")}")
        }
        receiver.start { pairSession = it }
        onDispose { receiver.close() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("امسح الكود من جهازك") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (qrBitmap != null) {
                    Box(Modifier.background(Color.White, RoundedCornerShape(12.dp)).padding(10.dp)) {
                        Image(qrBitmap.asImageBitmap(), contentDescription = "QR", modifier = Modifier.size(210.dp))
                    }
                } else {
                    CircularProgressIndicator()
                }
                pairSession?.let { s ->
                    Text("الكود اليدوي: ${s.code}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    val mode = if (s.lanIp != null) "جاهز أوفلاين (Wi-Fi) + أونلاين" else "جاهز أونلاين (السحابة)"
                    Text(mode, color = Palette.TextDim, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
    )
}

@Composable
private fun SendSelectDialog(
    sessionManager: PlayerSessionManager,
    target: QrPairSession,
    onDismiss: () -> Unit,
    onSent: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var incJsPlugins by remember { mutableStateOf(true) }
    var incEmbed by remember { mutableStateOf(true) }
    var incTorrent by remember { mutableStateOf(true) }
    var incGeneral by remember { mutableStateOf(true) }
    var incSubKeys by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text("اختر الإعدادات للنقل (${target.code})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CheckRow("إضافات سحاب (JS Plugins)", incJsPlugins) { incJsPlugins = it }
                CheckRow("سيرفرات Embed المخصصة", incEmbed) { incEmbed = it }
                CheckRow("إضافات Stremio وإعدادات التورنت", incTorrent) { incTorrent = it }
                CheckRow("التفضيلات العامة والترجمة التلقائية", incGeneral) { incGeneral = it }
                CheckRow("مفاتيح API للترجمة (SubDL / OpenSubtitles)", incSubKeys) { incSubKeys = it }
            }
        },
        confirmButton = {
            Button(
                enabled = !sending && (incJsPlugins || incEmbed || incTorrent || incGeneral || incSubKeys),
                onClick = {
                    sending = true
                    scope.launch {
                        val payload = InstantWatchQrSync.buildPayload(
                            sessionManager.preferences, sessionManager.torrentController?.preferences,
                            incGeneral, incSubKeys, incEmbed, incJsPlugins, incTorrent,
                        )
                        val res = InstantWatchQrSync.sendPayload(target, payload)
                        sending = false
                        onSent(res.getOrElse { "فشل الإرسال: ${it.message}" })
                    }
                },
            ) { Text(if (sending) "جارٍ الإرسال..." else "إرسال الآن") }
        },
        dismissButton = { TextButton(enabled = !sending, onClick = onDismiss) { Text("إلغاء") } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 13.sp)
    }
}
