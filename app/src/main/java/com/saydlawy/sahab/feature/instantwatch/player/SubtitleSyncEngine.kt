package com.saydlawy.sahab.feature.instantwatch.player

import kotlin.math.abs
import kotlin.math.roundToLong

data class DurationSyncResult(
    val cues: List<SubtitleCue>,
    val factor: Double,
    val label: String,
    val applied: Boolean,
)

/**
 * Multi-layer subtitle synchronization engine:
 * - Layer 1 (Release/Name matching): handled in OnlineSubtitleFetcher.
 * - Layer 2 (Duration / FPS scaling): detects PAL/NTSC 23.976 <-> 25 fps drift or duration mismatch.
 * - Layer 3 (Speech-start anchor): snaps first real dialogue cue to current playback position.
 */
object SubtitleSyncEngine {

    private val creditKeywords = listOf(
        "opensubtitles", "subscene", "subdl", "yify", "ترجمة", "تعديل", "مزامنة",
        "http://", "https://", "www.", "sync", "corrected by", "translated by",
    )

    private val knownFpsPresets = listOf(
        23.976 / 25.0 to "25 → 23.976 FPS",
        25.0 / 23.976 to "23.976 → 25 FPS",
        24.0 / 25.0 to "25 → 24 FPS",
        25.0 / 24.0 to "24 → 25 FPS",
    )

    /**
     * Layer 2: Compare subtitle end timestamp against video duration.
     * Applies scaling only when drift is meaningful (> 4s) and ratio is plausible (0.92..1.08).
     */
    fun syncByDuration(
        cues: List<SubtitleCue>,
        videoDurationMs: Long,
    ): DurationSyncResult {
        if (cues.isEmpty() || videoDurationMs < 120_000L) {
            return DurationSyncResult(cues, 1.0, "مدة الفيديو غير متاحة بعد", false)
        }
        val subSpanMs = cues.last().endMs
        if (subSpanMs < 60_000L) {
            return DurationSyncResult(cues, 1.0, "ملف الترجمة قصير جداً", false)
        }

        val rawRatio = videoDurationMs.toDouble() / subSpanMs.toDouble()
        val driftMs = abs(videoDurationMs - subSpanMs)
        if (driftMs < 4_000L || rawRatio !in 0.92..1.08) {
            return DurationSyncResult(cues, 1.0, "المدة متطابقة بالفعل", false)
        }

        val matchedPreset = knownFpsPresets.minByOrNull { abs(it.first - rawRatio) }
        val (factor, label) = if (matchedPreset != null && abs(matchedPreset.first - rawRatio) < 0.012) {
            matchedPreset.first to "مزامنة ${matchedPreset.second}"
        } else {
            rawRatio to String.format("تحجيم المدة (×%.3f)", rawRatio)
        }

        return DurationSyncResult(
            cues = scaleCues(cues, factor),
            factor = factor,
            label = label,
            applied = true,
        )
    }

    fun scaleCues(cues: List<SubtitleCue>, factor: Double): List<SubtitleCue> {
        if (cues.isEmpty() || abs(factor - 1.0) < 0.0001) return cues
        return cues.map { cue ->
            val newStart = (cue.startMs * factor).roundToLong().coerceAtLeast(0L)
            val newEnd = (cue.endMs * factor).roundToLong().coerceAtLeast(newStart + 250L)
            cue.copy(startMs = newStart, endMs = newEnd)
        }
    }

    /**
     * Layer 3: Find the first real dialogue cue (skipping early watermark/credit lines)
     * and compute the exact offsetMs to align it with the current playback position.
     */
    fun computeSpeechStartOffsetMs(
        cues: List<SubtitleCue>,
        currentPlaybackPosMs: Long,
    ): Long? {
        if (cues.isEmpty() || currentPlaybackPosMs < 0L) return null
        val firstDialogue = cues.take(8).firstOrNull { cue ->
            val lower = cue.text.lowercase()
            cue.text.length >= 2 && creditKeywords.none { kw -> lower.contains(kw) }
        } ?: cues.first()
        return currentPlaybackPosMs - firstDialogue.startMs
    }
}
