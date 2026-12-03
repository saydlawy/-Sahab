package com.saydlawy.sahab.feature.instantwatch.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "instant_watch_history")
data class InstantWatchHistoryEntity(
    @PrimaryKey val contentKey: String,
    val tmdbId: Int,
    val imdbId: String? = null,
    val mediaType: String, // "movie" or "tv"
    val title: String,
    val originalTitle: String? = null,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "instant_tmdb_items")
data class InstantTmdbItemEntity(
    @PrimaryKey val entryKey: String,
    val sectionKey: String,
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val originalTitle: String = "",
    val overview: String = "",
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Double? = null,
    val genreIdsCsv: String = "",
    val sortOrder: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "instant_addon_catalogs")
data class InstantAddonCatalogEntity(
    @PrimaryKey val catalogKey: String,
    val addonId: String,
    val addonName: String,
    val addonBaseUrl: String,
    val addonLogoUrl: String? = null,
    val catalogId: String,
    val catalogType: String,
    val catalogName: String,
    val extrasJson: String = "[]",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "instant_addon_items")
data class InstantAddonItemEntity(
    @PrimaryKey val itemKey: String,
    val catalogKey: String,
    val filterKey: String = "default",
    val addonId: String,
    val addonName: String,
    val itemId: String,
    val mediaType: String,
    val title: String,
    val posterUrl: String? = null,
    val releaseYear: String? = null,
    val rating: Double? = null,
    val description: String? = null,
    val sortOrder: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "instant_drive_files")
data class InstantDriveFileEntity(
    @PrimaryKey val fileId: String,
    val fileName: String,
    val folderName: String = "",
    val mediaType: String,
    val normalizedTitle: String,
    val releaseYear: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val subtitleFileId: String? = null,
    val sizeBytes: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)
