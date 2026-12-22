package com.pokerlanka.mixflix.core.download

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.pokerlanka.mixflix.core.model.MediaType
import kotlinx.coroutines.flow.Flow

enum class DownloadStatus {
    /**
     * An episode of a season download whose video is not found yet. While the app is open
     * it looks for the video in the background, then the episode joins the queue.
     */
    FINDING,

    /** Waiting for its turn, or for the network the settings allow. */
    QUEUED,
    DOWNLOADING,
    PAUSED,

    /** The video's address stopped working. The app must find the video again to go on. */
    NEEDS_STREAM,
    COMPLETED,
    FAILED,

    /** Deleted while downloading: the download stops, then its files and row are removed. */
    REMOVING,

    /** Stopped by the viewer. Kept in the list, with what it saved, until it is retried or deleted. */
    CANCELLED;

    /** Downloading, waiting for its turn, or waiting for its video to be found. */
    val isActive: Boolean get() = this == FINDING || this == QUEUED || this == DOWNLOADING
}

/** HLS: a playlist and many small pieces. MP4: one file. */
enum class DownloadKind { HLS, MP4 }

object DownloadKeys {
    /** "movie_603", the same key the watch history uses, or "tv_1399_s1e2" for one episode. */
    fun of(type: MediaType, mediaId: Int, season: Int = 1, episode: Int = 1): String =
        if (type == MediaType.MOVIE) "movie_$mediaId" else "tv_${mediaId}_s${season}e$episode"
}

/** A subtitle file saved with a download, stored as JSON in [DownloadEntity.subtitlesJson]. */
data class SavedSubtitle(
    /** Path inside the download's folder, such as "subs/si_1.srt". */
    val file: String,
    val label: String,
    val language: String
)

/**
 * One movie or episode saved on this device. Downloads belong to the device, not to a
 * profile: whoever watches one saves progress to their own Continue Watching.
 */
@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val key: String,
    val mediaId: Int,
    /** "movie" or "tv", as [MediaType.apiPath]. */
    val mediaType: String,
    val title: String,
    val season: Int = 1,
    val episode: Int = 1,
    /** For an episode: "S1 • E2 Name", as the player shows it. */
    val episodeTitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val totalEpisodesInSeason: Int = 1,
    /** The download's own folder. Kept per download, so a later storage change does not lose it. */
    val rootPath: String,
    /** [DownloadKind] name. */
    val kind: String,
    /** The address the video was found at: an HLS playlist or an MP4 file. */
    val sourceUrl: String,
    /** Headers the video server needs (Referer, Origin, User-Agent), as a JSON object. */
    val headersJson: String = "{}",
    /** The server that gave [sourceUrl], tried first when the video must be found again. */
    val serverId: String? = null,
    /** The chosen quality; 0 when the stream offers only one. */
    val qualityHeight: Int = 0,
    val bandwidth: Long = 0,
    /** [SavedSubtitle] list as JSON. */
    val subtitlesJson: String = "[]",
    /** [DownloadStatus] name. */
    val status: String,
    val segmentsDone: Int = 0,
    val segmentsTotal: Int = 0,
    val bytesDownloaded: Long = 0,
    val estimatedBytes: Long = 0,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val statusValue: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)

    val kindValue: DownloadKind
        get() = runCatching { DownloadKind.valueOf(kind) }.getOrDefault(DownloadKind.HLS)

    val mediaTypeValue: MediaType
        get() = if (mediaType == MediaType.TV.apiPath) MediaType.TV else MediaType.MOVIE

    /** 0..1, or null while the size is not known yet. */
    val progress: Float?
        get() = when {
            statusValue == DownloadStatus.COMPLETED -> 1f
            segmentsTotal > 0 -> segmentsDone.toFloat() / segmentsTotal
            estimatedBytes > 0 -> (bytesDownloaded.toFloat() / estimatedBytes).coerceAtMost(0.99f)
            else -> null
        }
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE `key` = :key")
    suspend fun get(key: String): DownloadEntity?

    @Query("SELECT * FROM downloads")
    suspend fun getAll(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY createdAt LIMIT 1")
    suspend fun nextQueued(): DownloadEntity?

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'QUEUED' OR status = 'DOWNLOADING'")
    suspend fun countActive(): Int

    @Query("SELECT status FROM downloads WHERE `key` = :key")
    suspend fun statusOf(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    /** Changes the status only when it is still [expected]. Returns the number of rows changed. */
    @Query("UPDATE downloads SET status = :status, errorMessage = :error WHERE `key` = :key AND status = :expected")
    suspend fun changeStatus(key: String, expected: String, status: String, error: String? = null): Int

    @Query("UPDATE downloads SET status = :status, errorMessage = :error WHERE `key` = :key")
    suspend fun setStatus(key: String, status: String, error: String? = null)

    @Query("UPDATE downloads SET segmentsDone = :done, segmentsTotal = :total, bytesDownloaded = :bytes WHERE `key` = :key")
    suspend fun setProgress(key: String, done: Int, total: Int, bytes: Long)

    @Query(
        "UPDATE downloads SET status = 'COMPLETED', errorMessage = NULL, completedAt = :at, " +
            "bytesDownloaded = :bytes WHERE `key` = :key AND status = 'DOWNLOADING'"
    )
    suspend fun complete(key: String, bytes: Long, at: Long): Int

    @Query("UPDATE downloads SET subtitlesJson = :json WHERE `key` = :key")
    suspend fun setSubtitles(key: String, json: String)

    @Query(
        "UPDATE downloads SET sourceUrl = :url, headersJson = :headers, serverId = :serverId, " +
            "status = 'QUEUED', errorMessage = NULL WHERE `key` = :key"
    )
    suspend fun replaceSource(key: String, url: String, headers: String, serverId: String?)

    /** A download the app was stopped in the middle of goes back in the queue. */
    @Query("UPDATE downloads SET status = 'QUEUED' WHERE status = 'DOWNLOADING'")
    suspend fun requeueInterrupted()

    @Query("UPDATE downloads SET status = 'PAUSED' WHERE status IN ('FINDING', 'QUEUED', 'DOWNLOADING')")
    suspend fun pauseAll(): Int

    /** Paused ones go on: back in the queue, or back to being found when they have no video yet. */
    @Query("UPDATE downloads SET status = CASE WHEN sourceUrl = '' THEN 'FINDING' ELSE 'QUEUED' END WHERE status = 'PAUSED'")
    suspend fun resumeAll(): Int

    @Query("DELETE FROM downloads WHERE `key` = :key")
    suspend fun delete(key: String)
}
