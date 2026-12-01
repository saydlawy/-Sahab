package com.saydlawy.sahab.feature.instantwatch.player

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.saydlawy.sahab.feature.instantwatch.local.CustomEmbedServer
import com.saydlawy.sahab.feature.instantwatch.security.NavigationGuard
import com.saydlawy.sahab.feature.instantwatch.security.SecurityMonitor
import com.saydlawy.sahab.feature.instantwatch.security.WebViewSecurityPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.net.URI
import kotlin.coroutines.resume

data class SniffedSubtitleTrack(
    val label: String,
    val language: String? = null,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

data class SniffedQualityOption(
    val id: String,
    val label: String,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
)

data class EmbedServerProbeResult(
    val serverId: String,
    val serverName: String,
    val embedUrl: String,
    val pageTitle: String? = null,
    val qualities: List<SniffedQualityOption> = emptyList(),
    val subtitles: List<SniffedSubtitleTrack> = emptyList(),
    val isProbing: Boolean = false,
    val statusNote: String? = null,
)

class BackgroundEmbedSniffer(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val navigationGuard: NavigationGuard,
    private val securityPolicy: WebViewSecurityPolicy,
    private val securityMonitor: SecurityMonitor,
) {
    suspend fun probeServer(
        server: CustomEmbedServer,
        embedUrl: String,
        timeoutMs: Long = 10_000L,
    ): EmbedServerProbeResult {
        if (CustomEmbedServer.isDirectStreamUrl(embedUrl)) {
            val qualities = expandM3u8OrSingle(
                serverId = server.id,
                streamUrl = embedUrl,
                headers = emptyMap(),
            )
            return EmbedServerProbeResult(
                serverId = server.id,
                serverName = server.name,
                embedUrl = embedUrl,
                pageTitle = null,
                qualities = qualities,
                isProbing = false,
                statusNote = "رابط مباشر جاهز لـ ExoPlayer",
            )
        }

        val raw = withTimeoutOrNull(timeoutMs) {
            sniffInHiddenWebView(embedUrl)
        }

        if (raw == null || raw.streams.isEmpty()) {
            return EmbedServerProbeResult(
                serverId = server.id,
                serverName = server.name,
                embedUrl = embedUrl,
                pageTitle = raw?.pageTitle,
                qualities = emptyList(),
                isProbing = false,
                statusNote = "لم يتم اصطياد رابط مباشر — يمكنك الفتح في WebView",
            )
        }

        val allQualities = mutableListOf<SniffedQualityOption>()
        val extractedHlsSubtitles = mutableListOf<SniffedSubtitleTrack>()
        val seenUrls = mutableSetOf<String>()
        for (stream in raw.streams.take(3)) {
            val expanded = expandM3u8OrSingle(
                serverId = server.id,
                streamUrl = stream.url,
                headers = stream.headers,
                outSubtitles = extractedHlsSubtitles,
            )
            for (q in expanded) {
                if (seenUrls.add(q.streamUrl)) {
                    allQualities += q
                }
            }
        }

        val mergedSubtitles = (raw.subtitles + extractedHlsSubtitles)
            .distinctBy { it.url }
        return EmbedServerProbeResult(
            serverId = server.id,
            serverName = server.name,
            embedUrl = embedUrl,
            pageTitle = raw.pageTitle,
            qualities = allQualities,
            subtitles = mergedSubtitles,
            isProbing = false,
            statusNote = if (allQualities.isNotEmpty()) {
                val subPart = if (mergedSubtitles.isNotEmpty()) " + ${mergedSubtitles.size} ترجمة" else ""
                "تم الاصطياد (${allQualities.size} جودة$subPart)"
            } else null,
        )
    }

    private data class RawSniffResult(
        val pageTitle: String?,
        val streams: List<SniffedStream>,
        val subtitles: List<SniffedSubtitleTrack> = emptyList(),
    )

    private fun unwrapEncodedMediaUrl(rawUrl: String): String {
        var current = rawUrl.trim()
        repeat(3) {
            val encodedParam = when {
                "/vid.php?url=" in current ->
                    current.substringAfter("/vid.php?url=").substringBefore("&").substringBefore("#")
                "/vid/?id=" in current ->
                    current.substringAfter("/vid/?id=").substringBefore("&").substringBefore("#")
                else -> return current
            }
            if (encodedParam.isBlank()) return current
            val normalized = encodedParam
                .replace('-', '+')
                .replace('_', '/')
            val padded = when (normalized.length % 4) {
                2 -> "$normalized=="
                3 -> "$normalized="
                else -> normalized
            }
            val decoded = runCatching {
                String(android.util.Base64.decode(padded, android.util.Base64.DEFAULT), Charsets.UTF_8).trim()
            }.getOrNull()
            if (decoded.isNullOrBlank() || decoded == current) return current
            current = if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                decoded
            } else {
                val uri = android.net.Uri.parse(current)
                val origin = "${uri.scheme ?: "https"}://${uri.host ?: ""}"
                if (decoded.startsWith("/")) "$origin$decoded" else "$origin/$decoded"
            }
        }
        return current
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffInHiddenWebView(embedUrl: String): RawSniffResult =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val mainHandler = Handler(Looper.getMainLooper())
                val captured = mutableListOf<SniffedStream>()
                val capturedSubtitles = mutableListOf<SniffedSubtitleTrack>()
                var capturedTitle: String? = null
                var finished = false
                var webView: WebView? = null

                fun finishNow() {
                    if (finished) return
                    finished = true
                    mainHandler.post {
                        runCatching {
                            webView?.stopLoading()
                            webView?.loadUrl("about:blank")
                            webView?.destroy()
                        }
                        webView = null
                    }
                    if (cont.isActive) {
                        cont.resume(RawSniffResult(capturedTitle, captured.toList(), capturedSubtitles.toList()))
                    }
                }

                try {
                    val wv = WebView(context.applicationContext)
                    webView = wv
                    securityPolicy.applyIsolatedSettings(wv)
                    val targetEmbedUrl = unwrapEncodedMediaUrl(embedUrl)
                    val initialHost = Uri.parse(targetEmbedUrl).host?.lowercase().orEmpty()
                    wv.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        allowFileAccess = false
                        allowContentAccess = false
                        setGeolocationEnabled(false)
                    }
                    val ua = wv.settings.userAgentString.orEmpty()

                    wv.webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message?,
                        ): Boolean = false

                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            val clean = title?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("http") }
                            if (clean != null) capturedTitle = clean
                        }
                    }

                    wv.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val target = request?.url ?: return true
                            val urlStr = target.toString()
                            if (navigationGuard.shouldBlockNavigation(urlStr, isForMainFrame = true)) {
                                return true
                            }
                            val targetHost = target.host?.lowercase().orEmpty()
                            if (initialHost.isNotBlank() && targetHost != initialHost && !targetHost.endsWith(".$initialHost")) {
                                navigationGuard.onPopupAttempt(urlStr)
                                return true
                            }
                            return false
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            val isMain = request.isForMainFrame
                            if (!isMain && isSubtitleCandidate(reqUrl)) {
                                val subHeaders = buildMap {
                                    request.requestHeaders?.forEach { (k, v) ->
                                        if (k.equals("Referer", true) ||
                                            k.equals("Origin", true) ||
                                            k.equals("User-Agent", true) ||
                                            k.equals("Cookie", true)
                                        ) {
                                            put(k, v)
                                        }
                                    }
                                    if (keys.none { it.equals("Referer", true) }) put("Referer", targetEmbedUrl)
                                    if (keys.none { it.equals("User-Agent", true) } && ua.isNotBlank()) {
                                        put("User-Agent", ua)
                                    }
                                }
                                synchronized(capturedSubtitles) {
                                    if (capturedSubtitles.none { it.url == reqUrl }) {
                                        capturedSubtitles += SniffedSubtitleTrack(
                                            label = inferSubtitleLabel(reqUrl),
                                            language = inferSubtitleLanguage(reqUrl),
                                            url = reqUrl,
                                            headers = subHeaders,
                                        )
                                    }
                                }
                            }
                            if (!isMain && isMediaStreamCandidate(reqUrl)) {
                                val headers = buildMap {
                                    request.requestHeaders?.forEach { (k, v) ->
                                        if (k.equals("Referer", true) ||
                                            k.equals("Origin", true) ||
                                            k.equals("User-Agent", true) ||
                                            k.equals("Cookie", true)
                                        ) {
                                            put(k, v)
                                        }
                                    }
                                    if (keys.none { it.equals("Referer", true) }) put("Referer", targetEmbedUrl)
                                    if (keys.none { it.equals("User-Agent", true) } && ua.isNotBlank()) {
                                        put("User-Agent", ua)
                                    }
                                }
                                synchronized(captured) {
                                    if (captured.none { it.url == reqUrl }) {
                                        captured += SniffedStream(url = reqUrl, headers = headers)
                                    }
                                }
                                mainHandler.postDelayed({ finishNow() }, 2_200L)
                            }

                            val blocked = navigationGuard.interceptRequest(request)
                            if (blocked != null) return blocked
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            val t = view?.title?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("http") }
                            if (t != null) capturedTitle = t
                            val probeJs = "(function(){function clickPlays(doc){if(!doc)return;try{doc.querySelectorAll('video,audio').forEach(function(m){m.muted=true;m.volume=0;if(m.play){m.play().catch(function(){});}});var els=doc.querySelectorAll('.aseed-btn,.play__ico,.vjs-big-play-button,.jw-icon-playback,button,[role=button],a');var clicked=0;for(var i=0;i<els.length&&clicked<4;i++){var el=els[i];var lbl=((el.getAttribute('aria-label')||'')+' '+(el.getAttribute('title')||'')+' '+(el.className||'')).toLowerCase();if(el.matches('.aseed-btn,.play__ico,.vjs-big-play-button,.jw-icon-playback')||lbl.indexOf('play')!==-1){if(typeof el.click==='function'){el.click();clicked++;}}}var fs=doc.querySelectorAll('iframe');for(var j=0;j<fs.length;j++){try{if(fs[j].contentDocument)clickPlays(fs[j].contentDocument);}catch(_){}}}catch(_){}}try{window.open=function(){return null;};docRemove(document);clickPlays(document);}catch(_){}function docRemove(d){try{d.querySelectorAll('.xmspog,.art-notice-inner,[class*=ad-overlay],[class*=popunder]').forEach(function(n){n.remove();});}catch(_){}}})();"
                            view?.evaluateJavascript(probeJs, null)
                            mainHandler.postDelayed({
                                if (!finished) webView?.evaluateJavascript(probeJs, null)
                            }, 1_500L)
                            mainHandler.postDelayed({
                                if (!finished) webView?.evaluateJavascript(probeJs, null)
                            }, 3_500L)
                        }
                    }

                    cont.invokeOnCancellation { finishNow() }
                    wv.loadUrl(targetEmbedUrl)
                } catch (_: Throwable) {
                    finishNow()
                }
            }
        }

    private suspend fun expandM3u8OrSingle(
        serverId: String,
        streamUrl: String,
        headers: Map<String, String>,
        outSubtitles: MutableList<SniffedSubtitleTrack> = mutableListOf(),
    ): List<SniffedQualityOption> = withContext(Dispatchers.IO) {
        val lower = streamUrl.lowercase().substringBefore('?').substringBefore('#')
        if (lower.endsWith(".m3u8") || ".m3u8" in streamUrl.lowercase()) {
            outSubtitles += parseHlsSubtitleTracks(streamUrl, headers)
            val variants = parseHlsMasterVariants(serverId, streamUrl, headers)
            if (variants.isNotEmpty()) {
                if (isLikelyShortAdM3u8(variants.first().streamUrl, headers)) {
                    return@withContext emptyList()
                }
                return@withContext variants
            }
            if (isLikelyShortAdM3u8(streamUrl, headers)) {
                return@withContext emptyList()
            }
        } else if (lower.endsWith(".mp4")) {
            if (isLikelyShortAdMp4(streamUrl, headers)) {
                return@withContext emptyList()
            }
        }
        listOf(
            SniffedQualityOption(
                id = "${serverId}_${streamUrl.hashCode()}",
                label = inferQualityLabel(streamUrl),
                streamUrl = streamUrl,
                headers = headers,
            )
        )
    }

    private fun isLikelyShortAdM3u8(
        playlistUrl: String,
        headers: Map<String, String>,
    ): Boolean = runCatching {
        val reqBuilder = Request.Builder().url(playlistUrl)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        val body = okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return false
            resp.body?.string().orEmpty()
        }
        if (!body.contains("#EXTINF:")) return false
        var totalSeconds = 0.0
        for (line in body.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("#EXTINF:")) {
                val sec = trimmed.removePrefix("#EXTINF:").substringBefore(',').trim().toDoubleOrNull()
                if (sec != null && sec > 0.0) totalSeconds += sec
            }
        }
        totalSeconds in 0.1..179.9
    }.getOrDefault(false)

    private fun isLikelyShortAdMp4(
        mp4Url: String,
        headers: Map<String, String>,
    ): Boolean = runCatching {
        val reqBuilder = Request.Builder().url(mp4Url).head()
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val len = resp.header("Content-Length")?.toLongOrNull() ?: return false
            len in 1L until (15L * 1024L * 1024L)
        }
    }.getOrDefault(false)

    private fun parseHlsMasterVariants(
        serverId: String,
        masterUrl: String,
        headers: Map<String, String>,
    ): List<SniffedQualityOption> {
        return runCatching {
            val reqBuilder = Request.Builder().url(masterUrl)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            val body = okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (!body.contains("#EXT-X-STREAM-INF")) return emptyList()

            val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val results = mutableListOf<Pair<Int, SniffedQualityOption>>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val nextUrlLine = lines.getOrNull(i + 1)
                    if (nextUrlLine != null && !nextUrlLine.startsWith("#")) {
                        val resolvedUrl = resolveRelativeUrl(masterUrl, nextUrlLine)
                        val height = Regex("""RESOLUTION=\d+x(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        val label = when {
                            height >= 2160 -> "4K (2160p)"
                            height > 0 -> "${height}p"
                            bw > 0 -> "${bw / 1000} kbps"
                            else -> "HLS"
                        }
                        results += (height * 10_000 + bw / 1000) to SniffedQualityOption(
                            id = "${serverId}_${resolvedUrl.hashCode()}",
                            label = label,
                            streamUrl = resolvedUrl,
                            headers = headers,
                        )
                    }
                }
                i++
            }
            results.sortedByDescending { it.first }
                .distinctBy { it.second.label }
                .map { it.second }
        }.getOrDefault(emptyList())
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
        return runCatching { URI(baseUrl).resolve(relative).toString() }.getOrElse {
            Uri.parse(baseUrl).buildUpon().appendEncodedPath(relative).build().toString()
        }
    }

    private fun isAdOrTrackerUrl(lowerUrl: String): Boolean {
        val adKeywords = listOf(
            "doubleclick", "googlesyndication", "adservice", "adsystem",
            "preroll", "vast", "vpaid", "popads", "exoclick", "trafficjunky",
            "llvpn.com", "propellerads", "monetag", "adsterra", "hilltopads", "clickadu",
            "/ads/", "/ad/", "advert", "banner", "bonus", "promo", "commercial", "sponsor",
        )
        return adKeywords.any { it in lowerUrl }
    }

    private fun isSubtitleCandidate(url: String): Boolean {
        val lower = url.lowercase()
        if (isAdOrTrackerUrl(lower)) return false
        val clean = lower.substringBefore('?').substringBefore('#')
        return clean.endsWith(".vtt") ||
            clean.endsWith(".srt") ||
            clean.endsWith(".ass") ||
            clean.endsWith(".ssa") ||
            clean.endsWith(".ttml") ||
            "/subtitles/" in lower ||
            "/subtitle/" in lower ||
            "subtitle=" in lower ||
            "caption=" in lower
    }

    private fun inferSubtitleLabel(url: String): String {
        val lower = url.lowercase()
        val lang = inferSubtitleLanguage(lower)
        val ext = lower.substringBefore('?').substringAfterLast('.', "").uppercase()
        val extTag = if (ext in setOf("VTT", "SRT", "ASS", "SSA", "TTML")) " ($ext)" else ""
        return (lang ?: "ترجمة") + extTag
    }

    private fun inferSubtitleLanguage(lowerUrl: String): String? = when {
        Regex("(?:^|[^a-z])(ar|ara|arabic)(?:[^a-z]|$)").containsMatchIn(lowerUrl) || "عربي" in lowerUrl -> "العربية"
        Regex("(?:^|[^a-z])(en|eng|english)(?:[^a-z]|$)").containsMatchIn(lowerUrl) -> "English"
        else -> null
    }

    private fun parseHlsSubtitleTracks(
        masterUrl: String,
        headers: Map<String, String>,
    ): List<SniffedSubtitleTrack> = runCatching {
        val reqBuilder = Request.Builder().url(masterUrl)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        val body = okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (!body.contains("#EXT-X-MEDIA") || "TYPE=SUBTITLES" !in body) return emptyList()
        body.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("#EXT-X-MEDIA") && "TYPE=SUBTITLES" in it }
            .mapNotNull { line ->
                val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1) ?: return@mapNotNull null
                val name = Regex("""NAME="([^"]+)"""").find(line)?.groupValues?.getOrNull(1) ?: "ترجمة"
                val lang = Regex("""LANGUAGE="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                SniffedSubtitleTrack(
                    label = name,
                    language = lang,
                    url = resolveRelativeUrl(masterUrl, uri),
                    headers = headers,
                )
            }
            .toList()
    }.getOrDefault(emptyList())

    private fun isMediaStreamCandidate(url: String): Boolean {
        val lower = url.lowercase()
        if (isAdOrTrackerUrl(lower) || isSubtitleCandidate(url)) return false
        val clean = lower.substringBefore('?').substringBefore('#')
        if (clean.endsWith(".ts") || clean.endsWith(".m4s") || clean.endsWith(".js") || clean.endsWith(".css")) {
            return false
        }
        val directExt = clean.endsWith(".m3u8") ||
            clean.endsWith(".mp4") ||
            clean.endsWith(".mkv") ||
            clean.endsWith(".mpd") ||
            clean.endsWith(".webm")
        val dynamicStream = ".m3u8" in lower ||
            ".mp4" in lower ||
            ".mkv" in lower ||
            ".mpd" in lower ||
            "/hls/" in lower ||
            "/dash/" in lower ||
            "master.txt" in lower ||
            "playlist.m3u8" in lower
        return directExt || dynamicStream
    }

    private fun inferQualityLabel(url: String): String {
        val lower = url.lowercase()
        return when {
            "2160" in lower || "4k" in lower -> "4K"
            "1080" in lower -> "1080p"
            "720" in lower -> "720p"
            "480" in lower -> "480p"
            "360" in lower -> "360p"
            ".m3u8" in lower || "/hls/" in lower -> "HLS مباشر"
            ".mp4" in lower -> "MP4 مباشر"
            ".mkv" in lower -> "MKV مباشر"
            ".mpd" in lower || "/dash/" in lower -> "DASH مباشر"
            ".webm" in lower -> "WebM مباشر"
            else -> "فيديو مباشر"
        }
    }
}
