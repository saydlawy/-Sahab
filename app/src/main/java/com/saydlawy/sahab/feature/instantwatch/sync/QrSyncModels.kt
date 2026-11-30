package com.saydlawy.sahab.feature.instantwatch.sync

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.saydlawy.sahab.feature.instantwatch.local.CustomEmbedServer
import com.saydlawy.sahab.feature.instantwatch.plugins.SahabJsPlugin
import com.saydlawy.sahab.feature.torrent.domain.TorrentAddonConfig
import com.saydlawy.sahab.feature.torrent.domain.TorrentEngineMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val qrSyncJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class InstantWatchTransferPayload(
    val version: Int = 1,
    val includeGeneral: Boolean = false,
    val enabled: Boolean = true,
    val autoArabicSubtitles: Boolean = true,
    val saveProgressLocally: Boolean = true,
    val includeSubtitleKeys: Boolean = false,
    val subdlApiKey: String = "",
    val openSubtitlesApiKey: String = "",
    val includeEmbedServers: Boolean = false,
    val embedServers: List<CustomEmbedServer> = emptyList(),
    val includeJsPlugins: Boolean = false,
    val jsPlugins: List<SahabJsPlugin> = emptyList(),
    val includeTorrent: Boolean = false,
    val torrentEnabled: Boolean = true,
    val torrentEngineMode: String = TorrentEngineMode.AUTO.name,
    val torrServerUrl: String = "",
    val torrServerUser: String = "",
    val torrServerPass: String = "",
    val debridApiKey: String = "",
    val preferArabicSubtitle: Boolean = true,
    val torrentAddons: List<TorrentAddonConfig> = emptyList(),
)

data class QrPairSession(
    val code: String,
    val token: String,
    val lanIp: String?,
    val lanPort: Int?,
) {
    fun toQrUri(): String = Uri.Builder()
        .scheme("sahab").authority("iw-pair")
        .appendQueryParameter("c", code).appendQueryParameter("t", token)
        .apply {
            if (!lanIp.isNullOrBlank() && lanPort != null && lanPort > 0) {
                appendQueryParameter("ip", lanIp).appendQueryParameter("p", lanPort.toString())
            }
        }.build().toString()

    companion object {
        fun parse(raw: String): QrPairSession? {
            val s = raw.trim()
            if (s.startsWith("sahab://iw-pair", ignoreCase = true)) {
                val u = runCatching { Uri.parse(s) }.getOrNull() ?: return null
                val c = u.getQueryParameter("c")?.trim()?.uppercase().orEmpty()
                if (c.length < 4) return null
                return QrPairSession(c, u.getQueryParameter("t")?.trim().orEmpty(), u.getQueryParameter("ip")?.takeIf { it.isNotBlank() }, u.getQueryParameter("p")?.toIntOrNull())
            }
            val code = s.uppercase().filter { it.isLetterOrDigit() }
            return if (code.length in 5..8) QrPairSession(code, "", null, null) else null
        }
    }
}

object QrBitmapGenerator {
    fun generate(content: String, sizePx: Int = 512): Bitmap? = runCatching {
        val m = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, mapOf(EncodeHintType.MARGIN to 1))
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until sizePx) for (y in 0 until sizePx) setPixel(x, y, if (m[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
        }
    }.getOrNull()
}
