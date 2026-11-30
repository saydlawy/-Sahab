package com.saydlawy.sahab.feature.instantwatch.domain

import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaType
import com.saydlawy.sahab.feature.instantwatch.local.CustomEmbedServer
import com.saydlawy.sahab.feature.instantwatch.local.InstantWatchPreferences
import com.saydlawy.sahab.feature.instantwatch.security.RequestCategory
import com.saydlawy.sahab.feature.instantwatch.security.RequestInspector
import com.saydlawy.sahab.feature.instantwatch.security.StreamSecurityPolicy

sealed class ResolvedPlaybackSource {
    data class NativeMedia3(
        val streamUrl: String,
        val subtitle: ResolvedSubtitleTrack? = null,
    ) : ResolvedPlaybackSource()

    data class IsolatedEmbed(
        val embedUrl: String,
        val subtitle: ResolvedSubtitleTrack? = null,
    ) : ResolvedPlaybackSource()

    data class Rejected(val reason: String) : ResolvedPlaybackSource()
}

class StreamResolver(
    private val securityPolicy: StreamSecurityPolicy,
    private val requestInspector: RequestInspector,
    private val preferences: InstantWatchPreferences,
) {
    /**
     * Resolves and validates a playback source through the 5 pipeline stages:
     * 1) Source Acquisition
     * 2) Request Inspection
     * 3) Security Validation
     * 4) Stream Resolution (direct stream only if explicitly provided & allowed)
     * 5) Playback Handoff (Media3 vs Isolated WebView)
     */
    fun resolve(
        item: InstantMediaItem,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        subtitle: ResolvedSubtitleTrack? = null,
        directAuthorizedStreamUrl: String? = null,
    ): ResolvedPlaybackSource {
        // Optional direct stream path ONLY when a source legitimately provides one
        if (!directAuthorizedStreamUrl.isNullOrBlank()) {
            val check = securityPolicy.validateUrl(directAuthorizedStreamUrl, requireTrustedHost = false)
            if (!check.isAllowed) {
                return ResolvedPlaybackSource.Rejected("تم رفض مصدر الفيديو المباشر: ${check.reason}")
            }
            val inspected = requestInspector.inspect(directAuthorizedStreamUrl, isForMainFrame = false)
            if (inspected.allowed && inspected.category == RequestCategory.VIDEO_STREAM) {
                return ResolvedPlaybackSource.NativeMedia3(
                    streamUrl = directAuthorizedStreamUrl,
                    subtitle = subtitle,
                )
            }
        }

        val enabledServers = preferences.embedServers.value.filter { it.enabled }
        if (enabledServers.isEmpty()) {
            return ResolvedPlaybackSource.Rejected(
                "لا توجد سيرفرات Embed مفعّلة. أضف سيرفراً من إعدادات المشاهدة الفورية أو اختر مصدراً من Stremio / التورنت."
            )
        }

        val resolvedPair = enabledServers.firstNotNullOfOrNull { srv ->
            val u = srv.buildUrl(
                tmdbId = item.tmdbId,
                imdbId = item.imdbId,
                isTv = item.mediaType == InstantMediaType.TV,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                title = item.originalTitle.ifBlank { item.title },
            )
            if (u.isNotBlank()) srv to u else null
        } ?: return ResolvedPlaybackSource.Rejected(
            "تعذر بناء رابط تشغيل صالح من السيرفرات المفعّلة (تأكد من وجود قالب مناسب للمسلسل/الفيلم أو معرّف TMDB/IMDb)."
        )
        val builtUrl = resolvedPair.second

        val urlCheck = securityPolicy.validateUrl(builtUrl, requireTrustedHost = false)
        if (!urlCheck.isAllowed) {
            return ResolvedPlaybackSource.Rejected("تم رفض الرابط لعدم توافقه مع سياسة الحماية: ${urlCheck.reason}")
        }

        if (CustomEmbedServer.isDirectStreamUrl(builtUrl)) {
            return ResolvedPlaybackSource.NativeMedia3(
                streamUrl = builtUrl,
                subtitle = subtitle,
            )
        }

        return ResolvedPlaybackSource.IsolatedEmbed(
            embedUrl = builtUrl,
            subtitle = subtitle,
        )
    }
}
