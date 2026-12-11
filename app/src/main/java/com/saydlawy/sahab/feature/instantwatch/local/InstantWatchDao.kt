package com.saydlawy.sahab.feature.instantwatch.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface InstantWatchDao {
    @Query("SELECT * FROM instant_watch_history ORDER BY updatedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<InstantWatchHistoryEntity>>

    @Query("SELECT * FROM instant_watch_history WHERE contentKey = :contentKey LIMIT 1")
    suspend fun getByKey(contentKey: String): InstantWatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: InstantWatchHistoryEntity)

    @Query("DELETE FROM instant_watch_history WHERE contentKey = :contentKey")
    suspend fun deleteByKey(contentKey: String)

    @Query("DELETE FROM instant_watch_history")
    suspend fun clearAll()
}

@Dao
interface InstantTmdbDao {
    @Query("SELECT * FROM instant_tmdb_items WHERE sectionKey = :sectionKey ORDER BY sortOrder ASC")
    suspend fun getBySection(sectionKey: String): List<InstantTmdbItemEntity>

    @Query("SELECT * FROM instant_tmdb_items ORDER BY sectionKey ASC, sortOrder ASC")
    suspend fun getAll(): List<InstantTmdbItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<InstantTmdbItemEntity>)

    @Query("DELETE FROM instant_tmdb_items WHERE sectionKey = :sectionKey")
    suspend fun clearSection(sectionKey: String)

    @Query("SELECT * FROM instant_tmdb_details WHERE contentKey = :contentKey LIMIT 1")
    suspend fun getDetail(contentKey: String): InstantTmdbDetailCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDetail(detail: InstantTmdbDetailCacheEntity)

    @Query("DELETE FROM instant_tmdb_details")
    suspend fun clearDetails()
}

@Dao
interface InstantAddonCatalogDao {
    @Query("SELECT * FROM instant_addon_catalogs ORDER BY addonName ASC, catalogName ASC")
    suspend fun getAllCatalogs(): List<InstantAddonCatalogEntity>

    @Query("SELECT * FROM instant_addon_catalogs WHERE addonId = :addonId ORDER BY catalogName ASC")
    suspend fun getCatalogsByAddon(addonId: String): List<InstantAddonCatalogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogs(catalogs: List<InstantAddonCatalogEntity>)

    @Query("DELETE FROM instant_addon_catalogs WHERE addonId = :addonId")
    suspend fun deleteCatalogsForAddon(addonId: String)

    @Query("DELETE FROM instant_addon_catalogs")
    suspend fun clearCatalogs()

    @Query("SELECT * FROM instant_addon_items WHERE catalogKey = :catalogKey AND filterKey = :filterKey ORDER BY sortOrder ASC")
    suspend fun getItems(catalogKey: String, filterKey: String = "default"): List<InstantAddonItemEntity>

    @Query("SELECT * FROM instant_addon_items WHERE title LIKE '%' || :query || '%' ORDER BY updatedAtMs DESC LIMIT :limit")
    suspend fun searchItems(query: String, limit: Int = 40): List<InstantAddonItemEntity>

    @Query("SELECT COUNT(*) FROM instant_addon_items WHERE addonId = :addonId")
    suspend fun countItemsForAddon(addonId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<InstantAddonItemEntity>)

    @Query("DELETE FROM instant_addon_items WHERE catalogKey = :catalogKey AND filterKey = :filterKey")
    suspend fun clearItems(catalogKey: String, filterKey: String = "default")

    @Query("DELETE FROM instant_addon_items WHERE addonId = :addonId")
    suspend fun deleteItemsForAddon(addonId: String)

    @Query("DELETE FROM instant_addon_items")
    suspend fun clearAllItems()

    @Query("SELECT * FROM instant_addon_meta WHERE metaKey = :metaKey LIMIT 1")
    suspend fun getMeta(metaKey: String): InstantAddonMetaCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: InstantAddonMetaCacheEntity)

    @Query("DELETE FROM instant_addon_meta WHERE addonId = :addonId")
    suspend fun deleteMetaForAddon(addonId: String)
}

@Dao
interface InstantDriveDao {
    @Query("SELECT * FROM instant_drive_files ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<InstantDriveFileEntity>

    @Query("SELECT COUNT(*) FROM instant_drive_files")
    suspend fun count(): Int

    @Query("SELECT * FROM instant_drive_files WHERE mediaType = :mediaType")
    suspend fun getByType(mediaType: String): List<InstantDriveFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(files: List<InstantDriveFileEntity>)

    @Query("DELETE FROM instant_drive_files")
    suspend fun clearAll()
}

@Database(
    entities = [
        InstantWatchHistoryEntity::class,
        InstantTmdbItemEntity::class,
        InstantTmdbDetailCacheEntity::class,
        InstantAddonCatalogEntity::class,
        InstantAddonItemEntity::class,
        InstantAddonMetaCacheEntity::class,
        InstantDriveFileEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class InstantWatchDatabase : RoomDatabase() {
    abstract fun instantWatchDao(): InstantWatchDao
    abstract fun tmdbDao(): InstantTmdbDao
    abstract fun addonCatalogDao(): InstantAddonCatalogDao
    abstract fun driveDao(): InstantDriveDao

    companion object {
        @Volatile
        private var instance: InstantWatchDatabase? = null

        fun getInstance(context: Context): InstantWatchDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    InstantWatchDatabase::class.java,
                    "instant_watch.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
