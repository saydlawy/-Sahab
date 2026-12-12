package com.saydlawy.sahab.feature.instantwatch.domain

import com.saydlawy.sahab.feature.instantwatch.data.InstantMediaItem
import com.saydlawy.sahab.feature.instantwatch.security.StreamSecurityPolicy

sealed class ResolvedPlaybackSource {
    data class NativeMedia3(
        val streamUrl: String,
        val subtitle: ResolvedSubtitleTrack? = null,
        val audioUrl: String? = null,
    ) : ResolvedPlaybackSource()

    data class Rejected(val reason: String) : ResolvedPlaybackSource()
}

class StreamResolver(
    private val securityPolicy: StreamSecurityPolicy,
) {
    fun resolve(
        @Suppress("UNUSED_PARAMETER") item: InstantMediaItem,
        @Suppress("UNUSED_PARAMETER") seasonNumber: Int? = null,
        @Suppress("UNUSED_PARAMETER") episodeNumber: Int? = null,
        subtitle: ResolvedSubtitleTrack? = null,
        directAuthorizedStreamUrl: String? = null,
    ): ResolvedPlaybackSource {
        val url = directAuthorizedStreamUrl?.trim().orEmpty()
        if (url.isEmpty()) {
            return ResolvedPlaybackSource.Rejected(
                "اختر مصدراً من إضافات Manifest (Stremio) لتشغيل المحتوى."
            )
        }
        val isLocal = url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost")
        if (!isLocal) {
            val check = securityPolicy.validateUrl(url, requireTrustedHost = false)
            if (!check.isAllowed && check.verdict.name != "BLOCK_INSECURE_SCHEME") {
                return ResolvedPlaybackSource.Rejected("تم رفض مصدر الفيديو: ${check.reason}")
            }
        }
        return ResolvedPlaybackSource.NativeMedia3(
            streamUrl = url,
            subtitle = subtitle,
        )
    }
}
