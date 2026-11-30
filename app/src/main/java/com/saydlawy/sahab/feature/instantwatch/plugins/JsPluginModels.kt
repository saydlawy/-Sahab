package com.saydlawy.sahab.feature.instantwatch.plugins

import kotlinx.serialization.Serializable

@Serializable
data class SahabJsPlugin(
    val id: String = "",
    val name: String,
    val baseUrl: String = "",
    val scriptCode: String,
    val enabled: Boolean = true,
    val version: String = "1.0",
) {
    fun normalizedBaseUrl(): String = normalizePluginBaseUrl(baseUrl)
}

data class JsPluginSearchRequest(
    val title: String,
    val originalTitle: String = title,
    val arabicTitle: String = "",
    val year: Int? = null,
    val isTv: Boolean = false,
    val season: Int? = null,
    val episode: Int? = null,
    val tmdbId: Int? = null,
    val imdbId: String? = null,
)

@Serializable
data class JsPluginMatchResult(
    val title: String = "",
    val watchUrl: String,
    val year: Int? = null,
    val score: Double = 0.0,
    val note: String = "",
)

data class JsPluginExecutionResult(
    val pluginId: String,
    val pluginName: String,
    val matches: List<JsPluginMatchResult> = emptyList(),
    val error: String? = null,
)

fun normalizePluginBaseUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return ""
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}
