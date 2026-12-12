package com.saydlawy.sahab.feature.torrent.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

data class YouTubeExtractedStream(
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val audioUrl: String? = null,
)

internal class YouTubeStreamExtractor(
    private val okHttpClient: OkHttpClient,
) {
    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val osName: String,
        val osVersion: String,
        val deviceMake: String = "",
        val deviceModel: String = "",
    )

    private val profiles = listOf(
        ClientProfile(
            clientName = "IOS",
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
        ),
        ClientProfile(
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
        ),
    )

    @Volatile
    var lastError: String? = null
        private set

    suspend fun extract(urlOrId: String): YouTubeExtractedStream? = withContext(Dispatchers.IO) {
        lastError = null
        val videoId = extractVideoId(urlOrId)
        if (videoId == null) {
            lastError = "رابط يوتيوب غير صالح"
            return@withContext null
        }

        // 1. Primary: Lightweight InnerTube API
        for (profile in profiles) {
            val result = runCatching { fetchWithProfile(videoId, profile) }.getOrNull()
            if (result != null) return@withContext result
        }

        // 2. Fallback: NewPipeExtractor (handles signature/poToken/client changes)
        val npResult = runCatching { extractWithNewPipe(videoId) }
        npResult.onFailure { e ->
            lastError = "NewPipe: ${e.javaClass.simpleName}: ${e.message?.take(120)}"
        }
        val stream = npResult.getOrNull()
        if (stream == null && lastError == null) {
            lastError = "NewPipe: لم يتم العثور على رابط بث مباشر"
        }
        stream
    }

    private fun ensureNewPipeInitialized() {
        if (!newPipeInitialized) {
            synchronized(newPipeInitLock) {
                if (!newPipeInitialized) {
                    NewPipe.init(OkHttpNewPipeDownloader(okHttpClient))
                    newPipeInitialized = true
                }
            }
        }
    }

    private fun extractWithNewPipe(videoId: String): YouTubeExtractedStream? {
        ensureNewPipeInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
        extractor.fetchPage()

        // 1. HLS manifest (best for live channels & adaptive playback in ExoPlayer)
        val hlsUrl = extractor.hlsUrl.orEmpty().trim()
        if (hlsUrl.startsWith("http")) {
            return YouTubeExtractedStream(streamUrl = hlsUrl)
        }

        // 2. High-res adaptive video-only (1080p/4K) + best audio stream for MergingMediaSource
        val bestVideoOnly = extractor.videoOnlyStreams
            .orEmpty()
            .filter { !it.content.isNullOrBlank() && it.content.startsWith("http") }
            .maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.VideoStream> { parseResolution(it.resolution) }
                    .thenBy { if (it.format?.suffix.equals("mp4", ignoreCase = true)) 1 else 0 }
                    .thenBy { it.fps }
            )
        val bestAudio = extractor.audioStreams
            .orEmpty()
            .filter { !it.content.isNullOrBlank() && it.content.startsWith("http") }
            .maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.AudioStream> {
                    if (it.format?.suffix.equals("m4a", ignoreCase = true)) 1 else 0
                }.thenBy { it.averageBitrate }
            )
        if (bestVideoOnly != null && bestAudio != null && parseResolution(bestVideoOnly.resolution) > 720) {
            return YouTubeExtractedStream(
                streamUrl = bestVideoOnly.content,
                audioUrl = bestAudio.content,
            )
        }

        // 3. Progressive muxed video+audio streams (highest resolution)
        val bestProgressive = extractor.videoStreams
            .orEmpty()
            .filter { !it.content.isNullOrBlank() && it.content.startsWith("http") }
            .maxByOrNull { parseResolution(it.resolution) }
        if (bestProgressive != null) {
            return YouTubeExtractedStream(streamUrl = bestProgressive.content)
        }

        // Fallback to any adaptive pair if no progressive stream exists
        if (bestVideoOnly != null && bestAudio != null) {
            return YouTubeExtractedStream(
                streamUrl = bestVideoOnly.content,
                audioUrl = bestAudio.content,
            )
        }

        // 3. DASH MPD fallback
        val dashUrl = extractor.dashMpdUrl.orEmpty().trim()
        if (dashUrl.startsWith("http")) {
            return YouTubeExtractedStream(streamUrl = dashUrl)
        }

        return null
    }

    private fun parseResolution(res: String?): Int {
        if (res.isNullOrBlank()) return 0
        return Regex("""(\d+)""").find(res)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun fetchWithProfile(videoId: String, profile: ClientProfile): YouTubeExtractedStream? {
        val clientJson = JSONObject().apply {
            put("clientName", profile.clientName)
            put("clientVersion", profile.clientVersion)
            put("hl", "ar")
            put("gl", "US")
            put("osName", profile.osName)
            put("osVersion", profile.osVersion)
            if (profile.deviceMake.isNotEmpty()) put("deviceMake", profile.deviceMake)
            if (profile.deviceModel.isNotEmpty()) put("deviceModel", profile.deviceModel)
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("context", JSONObject().put("client", clientJson))
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", profile.userAgent)
            .header("Content-Type", "application/json")
            .header("Origin", "https://www.youtube.com")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null

            val root = JSONObject(body)
            val streamingData = root.optJSONObject("streamingData") ?: return null
            val headers = mapOf("User-Agent" to profile.userAgent)

            val hlsUrl = streamingData.optString("hlsManifestUrl").trim()
            if (hlsUrl.startsWith("http")) {
                return YouTubeExtractedStream(streamUrl = hlsUrl, headers = headers)
            }

            val formats = streamingData.optJSONArray("formats")
            if (formats != null) {
                var bestUrl: String? = null
                var bestHeight = -1
                for (i in 0 until formats.length()) {
                    val fmt = formats.optJSONObject(i) ?: continue
                    val directUrl = fmt.optString("url").trim()
                    if (!directUrl.startsWith("http")) continue
                    val height = fmt.optInt("height", 0)
                    if (height >= bestHeight) {
                        bestHeight = height
                        bestUrl = directUrl
                    }
                }
                if (bestUrl != null) {
                    return YouTubeExtractedStream(streamUrl = bestUrl, headers = headers)
                }
            }
        }
        return null
    }

    private class OkHttpNewPipeDownloader(
        private val client: OkHttpClient,
    ) : Downloader() {
        override fun execute(request: NpRequest): NpResponse {
            val httpMethod = request.httpMethod()
            val url = request.url()
            val dataToSend = request.dataToSend()

            val requestBody = when {
                dataToSend != null -> dataToSend.toRequestBody(null)
                httpMethod.equals("POST", ignoreCase = true) || httpMethod.equals("PUT", ignoreCase = true) ->
                    ByteArray(0).toRequestBody(null)
                else -> null
            }

            val builder = Request.Builder()
                .method(httpMethod, requestBody)
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)

            request.headers().forEach { (key, values) ->
                builder.removeHeader(key)
                values.forEach { value -> builder.addHeader(key, value) }
            }

            client.newCall(builder.build()).execute().use { resp ->
                if (resp.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val body = resp.body?.string().orEmpty()
                val latestUrl = resp.request.url.toString()
                return NpResponse(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    body,
                    latestUrl,
                )
            }
        }
    }

    companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

        @Volatile
        private var newPipeInitialized = false
        private val newPipeInitLock = Any()

        private val YT_URL_REGEX = Regex(
            """(?:youtube\.com/(?:watch\?.*v=|live/|shorts/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})""",
            RegexOption.IGNORE_CASE,
        )
        private val BARE_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")

        fun isYouTubeUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            return YT_URL_REGEX.containsMatchIn(url)
        }

        fun extractVideoId(input: String?): String? {
            val trimmed = input?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            YT_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            if (BARE_ID_REGEX.matches(trimmed)) return trimmed
            return null
        }
    }
}
