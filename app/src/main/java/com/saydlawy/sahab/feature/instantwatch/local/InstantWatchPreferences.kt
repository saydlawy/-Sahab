package com.saydlawy.sahab.feature.instantwatch.local

import com.saydlawy.sahab.feature.instantwatch.plugins.SahabJsPlugin
import com.saydlawy.sahab.feature.instantwatch.plugins.normalizePluginBaseUrl

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.util.UUID

data class InstantWatchSettings(
    val enabled: Boolean = true,
    val securityProtectionAlwaysOn: Boolean = true,
    val autoArabicSubtitles: Boolean = true,
    val saveProgressLocally: Boolean = true,
    val externalSource: String = SOURCE_VIDLINK,
    val subdlApiKey: String = "",
    val openSubtitlesApiKey: String = "",
    val driveEnabled: Boolean = false,
    val driveApiKey: String = "",
    val driveMoviesFolderId: String = "",
    val driveSeriesFolderId: String = "",
) {
    companion object {
        const val SOURCE_VIDLINK = "VidLink"
    }
}

@Serializable
data class InstantWatchlistEntry(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val originalTitle: String = title,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val rating: Double? = null,
)

@Serializable
data class CustomEmbedServer(
    val id: String = "",
    val name: String,
    val movieUrlTemplate: String,
    val tvUrlTemplate: String = "",
    val enabled: Boolean = true,
) {
    fun buildUrl(
        tmdbId: Int,
        imdbId: String?,
        isTv: Boolean,
        seasonNumber: Int?,
        episodeNumber: Int?,
        title: String = "",
    ): String {
        val rawTemplate = if (isTv) {
            tvUrlTemplate.trim()
        } else {
            movieUrlTemplate.trim()
        }
        if (rawTemplate.isBlank()) return ""
        val s = (seasonNumber ?: 1).toString()
        val e = (episodeNumber ?: 1).toString()
        val cleanImdb = imdbId?.trim().orEmpty()
        if (rawTemplate.contains("{tmdb}", ignoreCase = true) && tmdbId <= 0) return ""
        if (rawTemplate.contains("{imdb}", ignoreCase = true) && cleanImdb.isBlank()) return ""
        val encodedTitle = runCatching { URLEncoder.encode(title.trim(), "UTF-8") }.getOrDefault("")
        return rawTemplate
            .replace("{tmdb}", tmdbId.toString(), ignoreCase = true)
            .replace("{imdb}", cleanImdb, ignoreCase = true)
            .replace("{season}", s, ignoreCase = true)
            .replace("{episode}", e, ignoreCase = true)
            .replace("{title}", encodedTitle, ignoreCase = true)
    }

    companion object {
        fun isDirectStreamUrl(url: String): Boolean {
            val lower = url.trim().lowercase().substringBefore('?')
            return lower.endsWith(".m3u8") ||
                lower.endsWith(".mp4") ||
                lower.endsWith(".mkv") ||
                lower.endsWith(".mpd") ||
                lower.endsWith(".webm")
        }
    }
}

@Serializable
data class InstantCustomWatchlist(
    val id: String,
    val name: String,
    val kind: String = KIND_CUSTOM,
    val personId: Int? = null,
    val items: List<InstantWatchlistEntry> = emptyList(),
) {
    companion object {
        const val KIND_CUSTOM = "CUSTOM"
        const val KIND_ACTOR = "ACTOR"
    }
}

class InstantWatchPreferences(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<InstantWatchSettings> = _settings.asStateFlow()

    private val _customWatchlists = MutableStateFlow(readCustomWatchlists())
    val customWatchlists: StateFlow<List<InstantCustomWatchlist>> = _customWatchlists.asStateFlow()

    private val _embedServers = MutableStateFlow(readEmbedServers())
    val embedServers: StateFlow<List<CustomEmbedServer>> = _embedServers.asStateFlow()

    private val _jsPlugins = MutableStateFlow(readJsPlugins())
    val jsPlugins: StateFlow<List<SahabJsPlugin>> = _jsPlugins.asStateFlow()

    val isEnabled: Boolean
        get() = _settings.value.enabled

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _settings.value = readSettings()
    }

    fun setAutoArabicSubtitles(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_AR_SUBS, enabled).apply()
        _settings.value = readSettings()
    }

    fun setSaveProgressLocally(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_PROGRESS, enabled).apply()
        _settings.value = readSettings()
    }

    fun setExternalSource(source: String) {
        val sanitized = source.ifBlank { InstantWatchSettings.SOURCE_VIDLINK }
        prefs.edit().putString(KEY_EXTERNAL_SOURCE, sanitized).apply()
        _settings.value = readSettings()
    }

    fun setSubtitleApiKeys(subdlKey: String, openSubtitlesKey: String) {
        prefs.edit()
            .putString(KEY_SUBDL_API, subdlKey.trim())
            .putString(KEY_OPENSUB_API, openSubtitlesKey.trim())
            .apply()
        _settings.value = readSettings()
    }

    fun setDriveConfig(
        enabled: Boolean,
        apiKey: String,
        moviesFolder: String,
        seriesFolder: String,
    ) {
        prefs.edit()
            .putBoolean(KEY_DRIVE_ENABLED, enabled)
            .putString(KEY_DRIVE_API_KEY, apiKey.trim())
            .putString(KEY_DRIVE_MOVIES_FOLDER, extractDriveFolderId(moviesFolder))
            .putString(KEY_DRIVE_SERIES_FOLDER, extractDriveFolderId(seriesFolder))
            .apply()
        _settings.value = readSettings()
    }

    private fun readSettings(): InstantWatchSettings = InstantWatchSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        securityProtectionAlwaysOn = true,
        autoArabicSubtitles = prefs.getBoolean(KEY_AUTO_AR_SUBS, true),
        saveProgressLocally = prefs.getBoolean(KEY_SAVE_PROGRESS, true),
        externalSource = prefs.getString(KEY_EXTERNAL_SOURCE, InstantWatchSettings.SOURCE_VIDLINK)
            ?: InstantWatchSettings.SOURCE_VIDLINK,
        subdlApiKey = prefs.getString(KEY_SUBDL_API, "") ?: "",
        openSubtitlesApiKey = prefs.getString(KEY_OPENSUB_API, "") ?: "",
        driveEnabled = prefs.getBoolean(KEY_DRIVE_ENABLED, false),
        driveApiKey = prefs.getString(KEY_DRIVE_API_KEY, "") ?: "",
        driveMoviesFolderId = prefs.getString(KEY_DRIVE_MOVIES_FOLDER, "") ?: "",
        driveSeriesFolderId = prefs.getString(KEY_DRIVE_SERIES_FOLDER, "") ?: "",
    )

    fun saveCustomWatchlist(list: InstantCustomWatchlist) {
        val current = _customWatchlists.value.toMutableList()
        val idx = current.indexOfFirst { it.id == list.id }
        if (idx >= 0) current[idx] = list else current.add(0, list)
        persistWatchlists(current)
    }

    fun deleteCustomWatchlist(id: String) {
        val updated = _customWatchlists.value.filterNot { it.id == id }
        persistWatchlists(updated)
    }

    private fun persistWatchlists(lists: List<InstantCustomWatchlist>) {
        val raw = runCatching { json.encodeToString(lists) }.getOrDefault("[]")
        prefs.edit().putString(KEY_CUSTOM_WATCHLISTS, raw).apply()
        _customWatchlists.value = lists
    }

    private fun readCustomWatchlists(): List<InstantCustomWatchlist> {
        val raw = prefs.getString(KEY_CUSTOM_WATCHLISTS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<InstantCustomWatchlist>>(raw) }
            .getOrDefault(emptyList())
    }

    fun addOrUpdateEmbedServer(server: CustomEmbedServer) {
        val cleanMovie = server.movieUrlTemplate.trim()
        val cleanTv = server.tvUrlTemplate.trim()
        if (cleanMovie.isBlank() && cleanTv.isBlank()) return
        val cleanName = server.name.trim().ifBlank {
            (cleanMovie.ifBlank { cleanTv })
                .removePrefix("https://").removePrefix("http://").substringBefore("/")
        }
        val current = _embedServers.value.toMutableList()
        val idx = if (server.id.isNotBlank()) current.indexOfFirst { it.id == server.id } else -1
        val normalized = server.copy(
            id = if (idx >= 0) current[idx].id else UUID.randomUUID().toString(),
            name = cleanName,
            movieUrlTemplate = cleanMovie,
            tvUrlTemplate = cleanTv,
        )
        if (idx >= 0) current[idx] = normalized else current.add(normalized)
        persistEmbedServers(current)
    }

    fun toggleEmbedServer(id: String, enabled: Boolean) {
        persistEmbedServers(_embedServers.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun moveEmbedServer(id: String, delta: Int) {
        val list = _embedServers.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        val item = list.removeAt(idx)
        list.add(target, item)
        persistEmbedServers(list)
    }

    fun removeEmbedServer(id: String) {
        persistEmbedServers(_embedServers.value.filterNot { it.id == id })
    }

    private fun persistEmbedServers(list: List<CustomEmbedServer>) {
        val raw = runCatching { json.encodeToString(list) }.getOrDefault("[]")
        prefs.edit().putString(KEY_EMBED_SERVERS, raw).apply()
        _embedServers.value = list
    }

    private fun readEmbedServers(): List<CustomEmbedServer> {
        val raw = prefs.getString(KEY_EMBED_SERVERS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CustomEmbedServer>>(raw) }
            .getOrDefault(emptyList())
    }

    fun addOrUpdateJsPlugin(plugin: SahabJsPlugin) {
        val cleanCode = plugin.scriptCode.trim()
        if (cleanCode.isBlank()) return
        val cleanName = plugin.name.trim().ifBlank { "إضافة ${_jsPlugins.value.size + 1}" }
        val current = _jsPlugins.value.toMutableList()
        val idx = if (plugin.id.isNotBlank()) current.indexOfFirst { it.id == plugin.id } else -1
        val normalized = plugin.copy(
            id = if (idx >= 0) current[idx].id else "jsp_${System.currentTimeMillis()}",
            name = cleanName,
            baseUrl = normalizePluginBaseUrl(plugin.baseUrl),
            scriptCode = cleanCode,
        )
        if (idx >= 0) current[idx] = normalized else current.add(normalized)
        persistJsPlugins(current)
    }

    fun toggleJsPlugin(id: String, enabled: Boolean) {
        persistJsPlugins(_jsPlugins.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun updateJsPluginBaseUrl(id: String, baseUrl: String) {
        val clean = normalizePluginBaseUrl(baseUrl)
        persistJsPlugins(_jsPlugins.value.map { if (it.id == id) it.copy(baseUrl = clean) else it })
    }

    fun removeJsPlugin(id: String) {
        persistJsPlugins(_jsPlugins.value.filterNot { it.id == id })
    }

    fun replaceAllJsPlugins(plugins: List<SahabJsPlugin>) {
        persistJsPlugins(plugins.map { it.copy(baseUrl = normalizePluginBaseUrl(it.baseUrl)) })
    }

    private fun persistJsPlugins(list: List<SahabJsPlugin>) {
        val raw = runCatching { json.encodeToString(list) }.getOrDefault("[]")
        prefs.edit().putString(KEY_JS_PLUGINS, raw).apply()
        _jsPlugins.value = list
    }

    private fun readJsPlugins(): List<SahabJsPlugin> {
        val raw = prefs.getString(KEY_JS_PLUGINS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SahabJsPlugin>>(raw) }
            .getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "instant_watch_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_AUTO_AR_SUBS = "auto_arabic_subtitles"
        private const val KEY_SAVE_PROGRESS = "save_progress_locally"
        private const val KEY_EXTERNAL_SOURCE = "external_source"
        private const val KEY_SUBDL_API = "subdl_api_key"
        private const val KEY_OPENSUB_API = "opensubtitles_api_key"
        private const val KEY_DRIVE_ENABLED = "drive_enabled"
        private const val KEY_DRIVE_API_KEY = "drive_api_key"
        private const val KEY_DRIVE_MOVIES_FOLDER = "drive_movies_folder_id"
        private const val KEY_DRIVE_SERIES_FOLDER = "drive_series_folder_id"

        fun extractDriveFolderId(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val match = Regex("/folders/([a-zA-Z0-9_-]+)").find(trimmed)
                ?: Regex("[?&]id=([a-zA-Z0-9_-]+)").find(trimmed)
            return match?.groupValues?.getOrNull(1) ?: trimmed
        }
        private const val KEY_CUSTOM_WATCHLISTS = "custom_watchlists_json"
        private const val KEY_EMBED_SERVERS = "custom_embed_servers_json"
        private const val KEY_JS_PLUGINS = "custom_js_plugins_json"
    }
}
