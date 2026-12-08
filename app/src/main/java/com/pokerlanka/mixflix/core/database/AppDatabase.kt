package com.pokerlanka.mixflix.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val key: String, // "{mediaType}_{mediaId}"
    val mediaId: Int,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double,
    val releaseYear: String,
    val addedAt: Long = System.currentTimeMillis()
)

/**
 * A title the viewer marked as watched. Set and cleared by hand only, never by playback.
 * A title is in the watchlist or here, not in both.
 */
@Entity(tableName = "watched")
data class WatchedEntity(
    @PrimaryKey val key: String, // "{mediaType}_{mediaId}"
    val mediaId: Int,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double,
    val releaseYear: String,
    val watchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val key: String, // "{mediaType}_{mediaId}"
    val mediaId: Int,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    val episodeTitle: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "paired_tvs")
data class PairedTvEntity(
    @PrimaryKey val deviceId: String,
    val name: String,
    val host: String,
    val port: Int,
    val pairedAt: Long = System.currentTimeMillis()
)

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE `key` = :key)")
    fun observeIsSaved(key: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE `key` = :key)")
    suspend fun exists(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE `key` = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface WatchedDao {
    @Query("SELECT * FROM watched ORDER BY watchedAt DESC")
    fun observeAll(): Flow<List<WatchedEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watched WHERE `key` = :key)")
    fun observeIsWatched(key: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM watched WHERE `key` = :key)")
    suspend fun exists(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchedEntity)

    @Query("DELETE FROM watched WHERE `key` = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC LIMIT 30")
    fun observeRecent(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE `key` = :key LIMIT 1")
    suspend fun getByKey(key: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE `key` = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}

@Dao
interface PairedTvDao {
    @Query("SELECT * FROM paired_tvs ORDER BY pairedAt DESC")
    fun observeAll(): Flow<List<PairedTvEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: PairedTvEntity)

    @Query("DELETE FROM paired_tvs WHERE deviceId = :deviceId")
    suspend fun delete(deviceId: String)
}

@Database(
    entities = [WatchlistEntity::class, WatchHistoryEntity::class, PairedTvEntity::class, WatchedEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun watchedDao(): WatchedDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun pairedTvDao(): PairedTvDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Version 2 adds the Watched list. Nothing else changes, so no data is lost. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watched` (`key` TEXT NOT NULL, `mediaId` INTEGER NOT NULL, " +
                        "`mediaType` TEXT NOT NULL, `title` TEXT NOT NULL, `posterUrl` TEXT, `backdropUrl` TEXT, " +
                        "`rating` REAL NOT NULL, `releaseYear` TEXT NOT NULL, `watchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`key`))"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "moviepire.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
    }
}
