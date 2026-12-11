package com.saydlawy.sahab.feature.torrent.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class YouTubeExtractedStream(
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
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

    suspend fun extract(urlOrId: String): YouTubeExtractedStream? = withContext(Dispatchers.IO) {
        val videoId = extractVideoId(urlOrId) ?: return@withContext null
        for (profile in profiles) {
            val result = runCatching { fetchWithProfile(videoId, profile) }.getOrNull()
            if (result != null) return@withContext result
        }
        null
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

            // 1. Live streams & HLS manifests (best for ExoPlayer / Media3)
            val hlsUrl = streamingData.optString("hlsManifestUrl").trim()
            if (hlsUrl.startsWith("http")) {
                return YouTubeExtractedStream(streamUrl = hlsUrl, headers = headers)
            }

            // 2. Direct progressive MP4 (video + audio muxed)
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

    companion object {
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
