package com.saydlawy.sahab.feature.instantwatch.sync

import com.google.firebase.firestore.FirebaseFirestore
import com.saydlawy.sahab.feature.instantwatch.local.InstantWatchPreferences
import com.saydlawy.sahab.feature.torrent.domain.TorrentEngineMode
import com.saydlawy.sahab.feature.torrent.local.TorrentPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.security.SecureRandom

object InstantWatchQrSync {
    internal const val COLLECTION = "iw_qr_pairing"
    private val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val rng = SecureRandom()

    fun randomCode(len: Int = 6): String =
        (1..len).map { CODE_CHARS[rng.nextInt(CODE_CHARS.length)] }.joinToString("")

    fun findLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()

    fun buildPayload(
        iwPrefs: InstantWatchPreferences,
        torrentPrefs: TorrentPreferences?,
        includeGeneral: Boolean,
        includeSubtitleKeys: Boolean,
        includeEmbedServers: Boolean,
        includeJsPlugins: Boolean = false,
        includeTorrent: Boolean,
    ): InstantWatchTransferPayload {
        val iw = iwPrefs.settings.value
        val ts = torrentPrefs?.settings?.value
        return InstantWatchTransferPayload(
            includeGeneral = includeGeneral,
            enabled = iw.enabled,
            autoArabicSubtitles = iw.autoArabicSubtitles,
            saveProgressLocally = iw.saveProgressLocally,
            includeSubtitleKeys = includeSubtitleKeys,
            subdlApiKey = if (includeSubtitleKeys) iw.subdlApiKey else "",
            openSubtitlesApiKey = if (includeSubtitleKeys) iw.openSubtitlesApiKey else "",
            includeEmbedServers = includeEmbedServers,
            embedServers = if (includeEmbedServers) iwPrefs.embedServers.value else emptyList(),
            includeJsPlugins = includeJsPlugins,
            jsPlugins = if (includeJsPlugins) iwPrefs.jsPlugins.value else emptyList(),
            includeTorrent = includeTorrent && ts != null,
            torrentEnabled = ts?.enabled ?: true,
            torrentEngineMode = ts?.engineMode?.name ?: TorrentEngineMode.AUTO.name,
            torrServerUrl = ts?.torrServerUrl.orEmpty(),
            torrServerUser = ts?.torrServerUser.orEmpty(),
            torrServerPass = ts?.torrServerPass.orEmpty(),
            debridApiKey = ts?.debridApiKey.orEmpty(),
            preferArabicSubtitle = ts?.preferArabicSubtitle ?: true,
            torrentAddons = if (includeTorrent && ts != null) ts.addons else emptyList(),
        )
    }

    fun applyPayload(
        payload: InstantWatchTransferPayload,
        iwPrefs: InstantWatchPreferences,
        torrentPrefs: TorrentPreferences?,
    ): List<String> {
        val applied = mutableListOf<String>()
        if (payload.includeGeneral) {
            iwPrefs.setEnabled(payload.enabled)
            iwPrefs.setAutoArabicSubtitles(payload.autoArabicSubtitles)
            iwPrefs.setSaveProgressLocally(payload.saveProgressLocally)
            applied += "التفضيلات العامة"
        }
        if (payload.includeSubtitleKeys) {
            iwPrefs.setSubtitleApiKeys(payload.subdlApiKey, payload.openSubtitlesApiKey)
            applied += "مفاتيح الترجمة"
        }
        if (payload.includeEmbedServers) {
            payload.embedServers.forEach { iwPrefs.addOrUpdateEmbedServer(it) }
            applied += "${payload.embedServers.size} سيرفر Embed"
        }
        if (payload.includeJsPlugins) {
            payload.jsPlugins.forEach { iwPrefs.addOrUpdateJsPlugin(it) }
            applied += "${payload.jsPlugins.size} إضافة JS"
        }
        if (payload.includeTorrent && torrentPrefs != null) {
            torrentPrefs.setEnabled(payload.torrentEnabled)
            runCatching { TorrentEngineMode.valueOf(payload.torrentEngineMode) }
                .getOrNull()?.let { torrentPrefs.setEngineMode(it) }
            if (payload.torrServerUrl.isNotBlank()) {
                torrentPrefs.setTorrServer(payload.torrServerUrl, payload.torrServerUser, payload.torrServerPass)
            }
            if (payload.debridApiKey.isNotBlank()) torrentPrefs.setDebridApiKey(payload.debridApiKey)
            torrentPrefs.setPreferArabicSubtitle(payload.preferArabicSubtitle)
            payload.torrentAddons.forEach { torrentPrefs.addOrUpdateAddon(it) }
            applied += "${payload.torrentAddons.size} إضافة Stremio"
        }
        return applied
    }

    suspend fun sendPayload(
        session: QrPairSession,
        payload: InstantWatchTransferPayload,
    ): Result<String> = withContext(Dispatchers.IO) {
        val jsonBody = qrSyncJson.encodeToString(payload)
        if (!session.lanIp.isNullOrBlank() && session.lanPort != null && session.lanPort > 0) {
            val lanOk = runCatching {
                val conn = (URL("http://${session.lanIp}:${session.lanPort}/push?t=${session.token}").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 2500; readTimeout = 3000; doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
                val ok = conn.responseCode in 200..299
                conn.disconnect()
                ok
            }.getOrDefault(false)
            if (lanOk) return@withContext Result.success("تم الإرسال عبر الشبكة المحلية (أوفلاين)")
        }
        runCatching {
            FirebaseFirestore.getInstance().collection(COLLECTION).document(session.code)
                .update(mapOf("payload" to jsonBody, "status" to "sent")).await()
            "تم الإرسال عبر السحابة (أونلاين)"
        }
    }
}
