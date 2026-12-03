package com.saydlawy.sahab.feature.instantwatch.data

import com.saydlawy.sahab.feature.instantwatch.local.InstantDriveDao
import com.saydlawy.sahab.feature.instantwatch.local.InstantDriveFileEntity
import com.saydlawy.sahab.feature.instantwatch.local.InstantWatchPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale

data class DriveStreamCandidate(
    val fileId: String,
    val fileName: String,
    val qualityLabel: String,
    val streamUrl: String,
    val subtitleUrl: String? = null,
    val sizeBytes: Long = 0L,
)

data class DriveSyncResult(
    val totalFiles: Int = 0,
    val moviesCount: Int = 0,
    val seriesCount: Int = 0,
    val error: String? = null,
)

@Serializable
private data class DriveListResponse(
    val nextPageToken: String? = null,
    val files: List<DriveFileDto> = emptyList(),
)

@Serializable
private data class DriveFileDto(
    val id: String = "",
    val name: String = "",
    val mimeType: String = "",
    val size: String? = null,
)

class GoogleDriveRepository(
    private val okHttpClient: OkHttpClient,
    private val driveDao: InstantDriveDao,
    private val preferences: InstantWatchPreferences,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getIndexedCount(): Int = withContext(Dispatchers.IO) {
        driveDao.count()
    }

    suspend fun syncIndex(): DriveSyncResult = withContext(Dispatchers.IO) {
        val cfg = preferences.settings.value
        val apiKey = cfg.driveApiKey.trim()
        if (!cfg.driveEnabled || apiKey.isBlank()) {
            return@withContext DriveSyncResult(error = "فعّل مصدر Google Drive وأدخل API Key أولاً.")
        }
        val moviesRoot = cfg.driveMoviesFolderId.trim()
        val seriesRoot = cfg.driveSeriesFolderId.trim()
        if (moviesRoot.isBlank() && seriesRoot.isBlank()) {
            return@withContext DriveSyncResult(error = "أدخل معرّف مجلد الأفلام أو المسلسلات.")
        }

        val collected = mutableListOf<InstantDriveFileEntity>()
        var moviesCount = 0
        var seriesCount = 0

        if (moviesRoot.isNotBlank()) {
            val found = scanFolderRecursive(moviesRoot, apiKey, "movie", "", depth = 0, maxDepth = 2)
            moviesCount = found.size
            collected.addAll(found)
        }
        if (seriesRoot.isNotBlank()) {
            val found = scanFolderRecursive(seriesRoot, apiKey, "tv", "", depth = 0, maxDepth = 3)
            seriesCount = found.size
            collected.addAll(found)
        }

        driveDao.clearAll()
        if (collected.isNotEmpty()) {
            driveDao.upsertAll(collected)
        }
        DriveSyncResult(
            totalFiles = collected.size,
            moviesCount = moviesCount,
            seriesCount = seriesCount,
        )
    }

    suspend fun findStreamsFor(
        item: InstantMediaItem,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        extraTitles: List<String> = emptyList(),
    ): List<DriveStreamCandidate> = withContext(Dispatchers.IO) {
        val cfg = preferences.settings.value
        val apiKey = cfg.driveApiKey.trim()
        if (!cfg.driveEnabled || apiKey.isBlank()) return@withContext emptyList()

        val typeKey = if (item.mediaType == InstantMediaType.TV) "tv" else "movie"
        val candidates = driveDao.getByType(typeKey)
        if (candidates.isEmpty()) return@withContext emptyList()

        val targets = (listOfNotNull(item.originalTitle, item.title) + extraTitles)
            .map { normalizeTitle(it) }
            .filter { it.length >= 2 }
            .distinct()
        if (targets.isEmpty()) return@withContext emptyList()

        val matched = candidates.filter { file ->
            val fileNorm = file.normalizedTitle
            val folderNorm = normalizeTitle(file.folderName)
            val titleMatch = targets.any { t ->
                fileNorm == t || folderNorm == t ||
                    fileNorm.contains(t) || t.contains(fileNorm) ||
                    (folderNorm.length >= 3 && (folderNorm.contains(t) || t.contains(folderNorm)))
            }
            if (!titleMatch) return@filter false

            if (typeKey == "tv") {
                val sOk = seasonNumber == null || file.seasonNumber == null || file.seasonNumber == seasonNumber
                val eOk = episodeNumber == null || file.episodeNumber == episodeNumber
                sOk && eOk
            } else {
                val y = item.releaseYear
                y == null || file.releaseYear == null || kotlin.math.abs(file.releaseYear - y) <= 1
            }
        }

        matched.map { file ->
            DriveStreamCandidate(
                fileId = file.fileId,
                fileName = file.fileName,
                qualityLabel = extractQualityLabel(file.fileName),
                streamUrl = buildMediaUrl(file.fileId, apiKey),
                subtitleUrl = file.subtitleFileId?.let { buildMediaUrl(it, apiKey) },
                sizeBytes = file.sizeBytes,
            )
        }
    }

    private fun scanFolderRecursive(
        folderId: String,
        apiKey: String,
        mediaType: String,
        parentFolderName: String,
        depth: Int,
        maxDepth: Int,
    ): List<InstantDriveFileEntity> {
        val children = listChildren(folderId, apiKey)
        if (children.isEmpty()) return emptyList()

        val subFolders = children.filter { it.mimeType == FOLDER_MIME }
        val videoFiles = children.filter { isVideoFile(it) }
        val subtitleFiles = children.filter { isSubtitleFile(it) }

        val results = mutableListOf<InstantDriveFileEntity>()
        val defaultSubId = subtitleFiles.firstOrNull {
            it.name.contains("ar", ignoreCase = true) || it.name.contains("عرب", ignoreCase = true)
        }?.id ?: subtitleFiles.firstOrNull()?.id

        for (video in videoFiles) {
            val stem = video.name.substringBeforeLast('.').lowercase(Locale.US)
            val matchedSub = subtitleFiles.firstOrNull {
                it.name.substringBeforeLast('.').lowercase(Locale.US).startsWith(stem)
            }?.id ?: defaultSubId

            val sourceName = parentFolderName.ifBlank { video.name }
            val (season, episode) = parseSeasonEpisode(video.name)
            results.add(
                InstantDriveFileEntity(
                    fileId = video.id,
                    fileName = video.name,
                    folderName = parentFolderName,
                    mediaType = mediaType,
                    normalizedTitle = normalizeTitle(sourceName),
                    releaseYear = parseYear(sourceName) ?: parseYear(video.name),
                    seasonNumber = season,
                    episodeNumber = episode,
                    subtitleFileId = matchedSub,
                    sizeBytes = video.size?.toLongOrNull() ?: 0L,
                )
            )
        }

        if (depth < maxDepth) {
            for (folder in subFolders) {
                val nextFolderLabel = if (parentFolderName.isBlank()) folder.name else parentFolderName
                results.addAll(
                    scanFolderRecursive(
                        folderId = folder.id,
                        apiKey = apiKey,
                        mediaType = mediaType,
                        parentFolderName = nextFolderLabel,
                        depth = depth + 1,
                        maxDepth = maxDepth,
                    )
                )
            }
        }
        return results
    }

    private fun listChildren(folderId: String, apiKey: String): List<DriveFileDto> {
        val all = mutableListOf<DriveFileDto>()
        var pageToken: String? = null
        do {
            val q = URLEncoder.encode("'$folderId' in parents and trashed = false", "UTF-8")
            val fields = URLEncoder.encode("nextPageToken,files(id,name,mimeType,size)", "UTF-8")
            val tokenPart = pageToken?.let { "&pageToken=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
            val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=$fields&pageSize=1000&key=$apiKey$tokenPart"
            val req = Request.Builder().url(url).get().build()
            val body = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }.getOrNull() ?: break
            val parsed = runCatching { json.decodeFromString<DriveListResponse>(body) }.getOrNull() ?: break
            all.addAll(parsed.files)
            pageToken = parsed.nextPageToken
        } while (!pageToken.isNullOrBlank())
        return all
    }

    suspend fun searchIndexedFiles(query: String): List<DriveStreamCandidate> = withContext(Dispatchers.IO) {
        val cfg = preferences.settings.value
        val apiKey = cfg.driveApiKey.trim()
        if (apiKey.isBlank()) return@withContext emptyList()
        val all = driveDao.getAll()
        val q = query.trim().lowercase(Locale.US)
        val filtered = if (q.isBlank()) {
            all
        } else {
            val qNorm = normalizeTitle(q)
            all.filter { f ->
                f.fileName.lowercase(Locale.US).contains(q) ||
                    f.folderName.lowercase(Locale.US).contains(q) ||
                    (qNorm.isNotBlank() && f.normalizedTitle.contains(qNorm))
            }
        }
        filtered.take(60).map { f ->
            DriveStreamCandidate(
                fileId = f.fileId,
                fileName = f.fileName,
                folderName = f.folderName,
                streamUrl = buildMediaUrl(f.fileId, apiKey),
                sizeBytes = f.sizeBytes,
                subtitleFileId = f.subtitleFileId,
                subtitleUrl = f.subtitleFileId?.let { buildMediaUrl(it, apiKey) },
            )
        }
    }

    companion object {
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private val VIDEO_EXTS = setOf("mkv", "mp4", "avi", "mov", "m4v", "webm", "ts", "m2ts")
        private val SUB_EXTS = setOf("srt", "vtt", "ass")
        private val YEAR_REGEX = Regex("""(?:^|[^0-9])((?:19|20)\d{2})(?:[^0-9]|$)""")
        private val SE_REGEX = Regex("""[Ss](\d{1,2})[.\s_-]*[Ee](\d{1,2})|(\d{1,2})x(\d{1,2})""")

        fun buildMediaUrl(fileId: String, apiKey: String): String =
            "https://www.googleapis.com/drive/v3/files/$fileId?alt=media&key=$apiKey"

        private fun isVideoFile(file: DriveFileDto): Boolean {
            if (file.mimeType.startsWith("video/", ignoreCase = true)) return true
            val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in VIDEO_EXTS
        }

        private fun isSubtitleFile(file: DriveFileDto): Boolean {
            val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in SUB_EXTS
        }

        private fun parseYear(text: String): Int? =
            YEAR_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

        private fun parseSeasonEpisode(text: String): Pair<Int?, Int?> {
            val m = SE_REGEX.find(text) ?: return null to null
            val s = m.groupValues[1].ifBlank { m.groupValues[3] }.toIntOrNull()
            val e = m.groupValues[2].ifBlank { m.groupValues[4] }.toIntOrNull()
            return s to e
        }

        private fun extractQualityLabel(name: String): String {
            val lower = name.lowercase(Locale.US)
            val res = when {
                "2160p" in lower || "4k" in lower -> "4K"
                "1080p" in lower -> "1080p"
                "720p" in lower -> "720p"
                else -> "HD"
            }
            val ext = name.substringAfterLast('.', "MKV").uppercase(Locale.US)
            return "$res • $ext"
        }

        internal fun normalizeTitle(raw: String): String {
            val noExt = raw.substringBeforeLast('.')
            val cleaned = noExt
                .replace(Regex("""[._\-]+"""), " ")
                .replace(Regex("""\b(2160p|1080p|720p|480p|4k|bluray|webrip|web-dl|webdl|hdtv|x264|x265|hevc|aac|ac3|dts|hdr|10bit)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(SE_REGEX, " ")
                .replace(YEAR_REGEX, " ")
                .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .lowercase(Locale.US)
            return cleaned
        }
    }
}
