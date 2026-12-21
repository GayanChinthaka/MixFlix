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
import com.pokerlanka.mixflix.core.download.DownloadDao
import com.pokerlanka.mixflix.core.download.DownloadEntity
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pokerlanka.mixflix.core.account.GUEST_PROFILE_ID
import kotlinx.coroutines.flow.Flow

/**
 * The household account on this device, once someone creates it. A household has one account,
 * up to five profiles, and Guest. Without an account the app works in Guest and profiles.
 */
@Entity(tableName = "account")
data class AccountEntity(
    @PrimaryKey val id: Int = ACCOUNT_ROW_ID,
    val name: String,
    /** The 4-digit account PIN: protects account and profile changes, and opens a profile whose PIN is forgotten. */
    val pinHash: String? = null,
    /** The Google account this device syncs with. Kept on this device only, never synced. */
    val googleUid: String? = null,
    val googleEmail: String? = null,
    val lastSyncedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    /** When the synced fields (name, account PIN) last changed. */
    val updatedAt: Long = System.currentTimeMillis()
)

/** One person in the household. Their lists and progress are kept apart from the others'. */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Index into the avatar colours. */
    val avatar: Int = 0,
    /** A 4-digit PIN asked for before the profile opens. Null: no PIN. */
    val pinHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watchlist", primaryKeys = ["profileId", "key"])
data class WatchlistEntity(
    val profileId: String,
    val key: String, // "{mediaType}_{mediaId}"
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
@Entity(tableName = "watched", primaryKeys = ["profileId", "key"])
data class WatchedEntity(
    val profileId: String,
    val key: String, // "{mediaType}_{mediaId}"
    val mediaId: Int,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double,
    val releaseYear: String,
    val watchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history", primaryKeys = ["profileId", "key"])
data class WatchHistoryEntity(
    val profileId: String,
    val key: String, // "{mediaType}_{mediaId}"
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
) {
    /**
     * This entry, with the poster and backdrop of [saved] where it has none. A TV plays a cast
     * from an older phone without the artwork; its saves must not take the poster away.
     */
    fun withArtworkFrom(saved: WatchHistoryEntity?): WatchHistoryEntity =
        if (saved == null || (posterUrl != null && backdropUrl != null)) this
        else copy(posterUrl = posterUrl ?: saved.posterUrl, backdropUrl = backdropUrl ?: saved.backdropUrl)
}

@Entity(tableName = "paired_tvs")
data class PairedTvEntity(
    @PrimaryKey val deviceId: String,
    val name: String,
    val host: String,
    val port: Int,
    val pairedAt: Long = System.currentTimeMillis()
)

const val ACCOUNT_ROW_ID = 0

@Dao
interface AccountDao {
    @Query("SELECT * FROM account WHERE id = $ACCOUNT_ROW_ID")
    fun observe(): Flow<AccountEntity?>

    @Query("SELECT * FROM account WHERE id = $ACCOUNT_ROW_ID")
    suspend fun get(): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt, id")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY createdAt, id")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: String): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun observeAll(profileId: String): Flow<List<WatchlistEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE profileId = :profileId AND `key` = :key)")
    fun observeIsSaved(profileId: String, key: String): Flow<Boolean>

    @Query("SELECT * FROM watchlist WHERE profileId = :profileId AND `key` = :key")
    suspend fun get(profileId: String, key: String): WatchlistEntity?

    @Query("SELECT * FROM watchlist WHERE profileId = :profileId")
    suspend fun getAllFor(profileId: String): List<WatchlistEntity>

    @Query("SELECT * FROM watchlist")
    suspend fun getAll(): List<WatchlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE profileId = :profileId AND `key` = :key")
    suspend fun delete(profileId: String, key: String)

    @Query("DELETE FROM watchlist WHERE profileId = :profileId")
    suspend fun deleteAllFor(profileId: String)
}

@Dao
interface WatchedDao {
    @Query("SELECT * FROM watched WHERE profileId = :profileId ORDER BY watchedAt DESC")
    fun observeAll(profileId: String): Flow<List<WatchedEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watched WHERE profileId = :profileId AND `key` = :key)")
    fun observeIsWatched(profileId: String, key: String): Flow<Boolean>

    @Query("SELECT * FROM watched WHERE profileId = :profileId AND `key` = :key")
    suspend fun get(profileId: String, key: String): WatchedEntity?

    @Query("SELECT * FROM watched WHERE profileId = :profileId")
    suspend fun getAllFor(profileId: String): List<WatchedEntity>

    @Query("SELECT * FROM watched")
    suspend fun getAll(): List<WatchedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchedEntity)

    @Query("DELETE FROM watched WHERE profileId = :profileId AND `key` = :key")
    suspend fun delete(profileId: String, key: String)

    @Query("DELETE FROM watched WHERE profileId = :profileId")
    suspend fun deleteAllFor(profileId: String)
}

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY updatedAt DESC LIMIT 30")
    fun observeRecent(profileId: String): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE profileId = :profileId AND `key` = :key LIMIT 1")
    suspend fun get(profileId: String, key: String): WatchHistoryEntity?

    @Query("SELECT * FROM watch_history WHERE profileId = :profileId")
    suspend fun getAllFor(profileId: String): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history")
    suspend fun getAll(): List<WatchHistoryEntity>

    /** Entries of every profile saved without a poster. */
    @Query("SELECT * FROM watch_history WHERE posterUrl IS NULL")
    fun observeWithoutPoster(): Flow<List<WatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE profileId = :profileId AND `key` = :key")
    suspend fun delete(profileId: String, key: String)

    @Query("DELETE FROM watch_history WHERE profileId = :profileId")
    suspend fun deleteAllFor(profileId: String)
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
    entities = [
        WatchlistEntity::class, WatchHistoryEntity::class, PairedTvEntity::class, WatchedEntity::class,
        AccountEntity::class, ProfileEntity::class, DownloadEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun profileDao(): ProfileDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun watchedDao(): WatchedDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun pairedTvDao(): PairedTvDao
    abstract fun downloadDao(): DownloadDao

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

        private const val ACCOUNT_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS `account` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `pinHash` TEXT, " +
                "`googleUid` TEXT, `googleEmail` TEXT, `lastSyncedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        private const val PROFILES_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`avatar` INTEGER NOT NULL, `pinHash` TEXT, `createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        /**
         * Version 4 (from the released version 2) adds the account and profiles. Everything
         * saved so far moves to Guest, where the app starts, so nothing looks different.
         * The account is created later, by the viewer.
         */
        val MIGRATION_2_4 = object : Migration(2, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(ACCOUNT_TABLE_SQL)
                db.execSQL(PROFILES_TABLE_SQL)

                // The three lists gain a profile column, and their key becomes (profile, title).
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watchlist_new` (`profileId` TEXT NOT NULL, `key` TEXT NOT NULL, " +
                        "`mediaId` INTEGER NOT NULL, `mediaType` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`posterUrl` TEXT, `backdropUrl` TEXT, `rating` REAL NOT NULL, `releaseYear` TEXT NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `key`))"
                )
                db.execSQL(
                    "INSERT INTO `watchlist_new` SELECT ?, `key`, `mediaId`, `mediaType`, `title`, `posterUrl`, " +
                        "`backdropUrl`, `rating`, `releaseYear`, `addedAt` FROM `watchlist`",
                    arrayOf<Any>(GUEST_PROFILE_ID)
                )
                db.execSQL("DROP TABLE `watchlist`")
                db.execSQL("ALTER TABLE `watchlist_new` RENAME TO `watchlist`")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watched_new` (`profileId` TEXT NOT NULL, `key` TEXT NOT NULL, " +
                        "`mediaId` INTEGER NOT NULL, `mediaType` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`posterUrl` TEXT, `backdropUrl` TEXT, `rating` REAL NOT NULL, `releaseYear` TEXT NOT NULL, " +
                        "`watchedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `key`))"
                )
                db.execSQL(
                    "INSERT INTO `watched_new` SELECT ?, `key`, `mediaId`, `mediaType`, `title`, `posterUrl`, " +
                        "`backdropUrl`, `rating`, `releaseYear`, `watchedAt` FROM `watched`",
                    arrayOf<Any>(GUEST_PROFILE_ID)
                )
                db.execSQL("DROP TABLE `watched`")
                db.execSQL("ALTER TABLE `watched_new` RENAME TO `watched`")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_history_new` (`profileId` TEXT NOT NULL, `key` TEXT NOT NULL, " +
                        "`mediaId` INTEGER NOT NULL, `mediaType` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`posterUrl` TEXT, `backdropUrl` TEXT, `seasonNumber` INTEGER NOT NULL, " +
                        "`episodeNumber` INTEGER NOT NULL, `episodeTitle` TEXT, `positionMs` INTEGER NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `key`))"
                )
                db.execSQL(
                    "INSERT INTO `watch_history_new` SELECT ?, `key`, `mediaId`, `mediaType`, `title`, `posterUrl`, " +
                        "`backdropUrl`, `seasonNumber`, `episodeNumber`, `episodeTitle`, `positionMs`, " +
                        "`durationMs`, `updatedAt` FROM `watch_history`",
                    arrayOf<Any>(GUEST_PROFILE_ID)
                )
                db.execSQL("DROP TABLE `watch_history`")
                db.execSQL("ALTER TABLE `watch_history_new` RENAME TO `watch_history`")
            }
        }

        /**
         * Version 3 was a test build only. It asked for an account on start, with a password.
         * If that setup was never finished, its one profile was made by the update: its lists
         * go back to Guest. The account keeps its name and Google sign-in; the password is
         * dropped, because the account now has a 4-digit PIN instead.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val setupNotFinished = "(SELECT `setupComplete` FROM `account` WHERE `id` = $ACCOUNT_ROW_ID) = 0"
                for (table in listOf("watchlist", "watched", "watch_history")) {
                    db.execSQL(
                        "UPDATE `$table` SET `profileId` = ? WHERE $setupNotFinished",
                        arrayOf<Any>(GUEST_PROFILE_ID)
                    )
                }
                db.execSQL("DELETE FROM `profiles` WHERE $setupNotFinished")

                db.execSQL(ACCOUNT_TABLE_SQL.replace("`account`", "`account_new`"))
                db.execSQL(
                    "INSERT INTO `account_new` SELECT `id`, `name`, NULL, `googleUid`, `googleEmail`, " +
                        "`lastSyncedAt`, `createdAt`, `updatedAt` FROM `account` WHERE `setupComplete` = 1"
                )
                db.execSQL("DROP TABLE `account`")
                db.execSQL("ALTER TABLE `account_new` RENAME TO `account`")
            }
        }

        /** Version 5 adds downloads. Nothing else changes. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `downloads` (`key` TEXT NOT NULL, `mediaId` INTEGER NOT NULL, " +
                        "`mediaType` TEXT NOT NULL, `title` TEXT NOT NULL, `season` INTEGER NOT NULL, " +
                        "`episode` INTEGER NOT NULL, `episodeTitle` TEXT, `posterUrl` TEXT, `backdropUrl` TEXT, " +
                        "`totalEpisodesInSeason` INTEGER NOT NULL, `rootPath` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`sourceUrl` TEXT NOT NULL, `headersJson` TEXT NOT NULL, `serverId` TEXT, " +
                        "`qualityHeight` INTEGER NOT NULL, `bandwidth` INTEGER NOT NULL, `subtitlesJson` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, `segmentsDone` INTEGER NOT NULL, `segmentsTotal` INTEGER NOT NULL, " +
                        "`bytesDownloaded` INTEGER NOT NULL, `estimatedBytes` INTEGER NOT NULL, `errorMessage` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, `completedAt` INTEGER, PRIMARY KEY(`key`))"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "moviepire.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_4, MIGRATION_3_4, MIGRATION_4_5).build().also { INSTANCE = it }
            }
    }
}
