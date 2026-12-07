package com.pokerlanka.mixflix.core.network

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

private data class StremioSubResponse(
    val subtitles: List<StremioSubDto> = emptyList()
)

private data class StremioSubDto(
    val id: String? = null,
    val url: String? = null,
    val lang: String? = null,
    val subtitleFileName: String? = null
)

internal data class OpenSubRestDto(
    @SerializedName("SubFileName") val subFileName: String? = null,
    @SerializedName("SubDownloadLink") val subDownloadLink: String? = null,
    @SerializedName("LanguageName") val languageName: String? = null,
    @SerializedName("SubFormat") val subFormat: String? = null,
    /** IMDb id of the film or episode, digits only. */
    @SerializedName("IDMovieImdb") val imdbId: String? = null,
    /** IMDb id of the series an episode belongs to, digits only. */
    @SerializedName("SeriesIMDBParent") val seriesImdbId: String? = null,
    @SerializedName("SeriesSeason") val season: String? = null,
    @SerializedName("SeriesEpisode") val episode: String? = null,
    /** "movie", "episode" or "tv". */
    @SerializedName("MovieKind") val kind: String? = null,
    /** For an episode: "\"Series name\" Episode name". */
    @SerializedName("MovieName") val movieName: String? = null
)

/**
 * True when a subtitle from a title search belongs to the title being watched. A title search
 * also finds other titles with similar words: "Avatar Aang: The Last Airbender" (2026) finds
 * "The Last Airbender" (2010). Showing no subtitle is better than showing one for another film.
 */
internal fun OpenSubRestDto.isFor(
    numericImdb: String,
    title: String,
    mediaType: MediaType,
    season: Int,
    episode: Int
): Boolean {
    fun digits(id: String?) = id?.trimStart('0').orEmpty()
    return when (mediaType) {
        MediaType.MOVIE -> if (numericImdb.isNotBlank()) {
            digits(imdbId) == numericImdb
        } else {
            kind.equals("movie", ignoreCase = true) && normalizeTitle(movieName) == normalizeTitle(title)
        }
        MediaType.TV -> {
            val sameEpisode = season.toString() == this.season?.trim() && episode.toString() == this.episode?.trim()
            val sameSeries = if (numericImdb.isNotBlank()) {
                digits(seriesImdbId) == numericImdb
            } else {
                // The series name is the quoted part: "\"Series name\" Episode name".
                val series = movieName?.trim()?.removePrefix("\"")?.substringBefore('"')
                kind.equals("episode", ignoreCase = true) && normalizeTitle(series) == normalizeTitle(title)
            }
            sameEpisode && sameSeries
        }
    }
}

private fun normalizeTitle(text: String?): String =
    text.orEmpty().lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private const val SUBTITLE_FILE_PREFIX = "sub_"
private const val SUBTITLE_FILE_MAX_AGE_MS = 24L * 60 * 60 * 1000
private const val MAX_SINHALA_TRACKS = 8
private const val MAX_PARALLEL_DOWNLOADS = 3

class SubtitleRepository(private val context: Context) {
    private val gson = Gson()

    suspend fun fetchSubtitles(
        imdbId: String?,
        title: String,
        mediaType: MediaType,
        season: Int = 1,
        episode: Int = 1
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        deleteOldSubtitleFiles()
        coroutineScope {
            // Both sources are independent, so ask them at the same time.
            val sinhala = async { fetchSinhalaFromOpenSubRest(imdbId, title, mediaType, season, episode) }
            val stremio = async { fetchFromStremio(imdbId, mediaType, season, episode) }
            (sinhala.await() + stremio.await()).distinctBy { it.url }
        }
    }

    /** Downloaded subtitles are only needed while watching; drop ones older than a day. */
    private fun deleteOldSubtitleFiles() {
        val cutoff = System.currentTimeMillis() - SUBTITLE_FILE_MAX_AGE_MS
        context.cacheDir.listFiles { f -> f.name.startsWith(SUBTITLE_FILE_PREFIX) }
            ?.filter { it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    private suspend fun fetchSinhalaFromOpenSubRest(
        imdbId: String?,
        title: String,
        mediaType: MediaType,
        season: Int,
        episode: Int
    ): List<SubtitleTrack> {
        val numericImdb = imdbId?.removePrefix("tt")?.trimStart('0').orEmpty()
        val urls = buildList {
            if (numericImdb.isNotBlank()) {
                if (mediaType == MediaType.TV) {
                    add("https://rest.opensubtitles.org/search/episode-$episode/imdbid-$numericImdb/season-$season/sublanguageid-sin")
                } else {
                    add("https://rest.opensubtitles.org/search/imdbid-$numericImdb/sublanguageid-sin")
                }
            }
            val encodedTitle = URLEncoder.encode(title.trim(), "UTF-8")
            add("https://rest.opensubtitles.org/search/query-$encodedTitle/sublanguageid-sin")
        }

        for (endpoint in urls) {
            val body = runCatching {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", "TemporaryUserAgent")
                    .build()
                NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.string()
                }
            }.getOrNull() ?: continue

            val list = runCatching {
                gson.fromJson(body, Array<OpenSubRestDto>::class.java)?.toList().orEmpty()
            }.getOrDefault(emptyList())
                .filter { it.isFor(numericImdb, title, mediaType, season, episode) }

            if (list.isNotEmpty()) {
                // Download & gunzip top Sinhala subtitles to local cache so ExoPlayer reads UTF-8 .srt
                // directly. Several at once, but not so many that they slow the video itself.
                val downloadSlots = Semaphore(MAX_PARALLEL_DOWNLOADS)
                return coroutineScope {
                    list.take(MAX_SINHALA_TRACKS).map { dto ->
                        async {
                            val dlUrl = dto.subDownloadLink ?: return@async null
                            val fileName = dto.subFileName?.take(30)?.let { " • $it" }.orEmpty()
                            val localUri = downloadSlots.withPermit {
                                downloadAndGunzip(
                                    url = dlUrl,
                                    hintName = dto.subFileName ?: "sinhala.srt",
                                    requireSinhala = true
                                )
                            } ?: return@async null
                            SubtitleTrack(
                                url = localUri,
                                label = "සිංහල (Sinhala)$fileName",
                                language = "si"
                            )
                        }
                    }.awaitAll().filterNotNull()
                }
            }
        }
        return emptyList()
    }

    private fun downloadAndGunzip(url: String, hintName: String, requireSinhala: Boolean = false): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TemporaryUserAgent")
            .build()
        NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bytes = resp.body?.bytes() ?: return null
            val rawBytes = if (url.endsWith(".gz", ignoreCase = true) ||
                (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())
            ) {
                GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
            } else {
                bytes
            }
            if (requireSinhala) {
                // Skip mislabeled OpenSubtitles entries (e.g., Romanian/English files tagged as "sin"
                // that only contain a short Sinhala credit/ad line).
                val text = rawBytes.toString(Charsets.UTF_8)
                val sinhalaCount = text.count { it in '\u0D80'..'\u0DFF' }
                val latinCount = text.count { it in 'a'..'z' || it in 'A'..'Z' }
                if (sinhalaCount == 0 || sinhalaCount * 2 < latinCount) return null
            }
            val safeName = hintName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(context.cacheDir, "$SUBTITLE_FILE_PREFIX${url.hashCode()}_$safeName.srt")
            outFile.writeBytes(rawBytes)
            Uri.fromFile(outFile).toString()
        }
    }.getOrNull()

    private fun fetchFromStremio(
        imdbId: String?,
        mediaType: MediaType,
        season: Int,
        episode: Int
    ): List<SubtitleTrack> {
        if (imdbId.isNullOrBlank()) return emptyList()
        val endpoint = when (mediaType) {
            MediaType.MOVIE -> "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
            MediaType.TV -> "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:$season:$episode.json"
        }

        val body = runCatching {
            val req = Request.Builder().url(endpoint).build()
            NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull() ?: return emptyList()

        val parsed = runCatching {
            gson.fromJson(body, StremioSubResponse::class.java)?.subtitles.orEmpty()
        }.getOrDefault(emptyList())

        val mapped = parsed.mapNotNull { dto ->
            val subUrl = dto.url ?: return@mapNotNull null
            val lang = dto.lang?.lowercase() ?: return@mapNotNull null
            val langName = when (lang) {
                "sin", "si" -> "සිංහල (Sinhala)"
                "eng", "en" -> "English"
                else -> return@mapNotNull null
            }
            val fileName = dto.subtitleFileName?.take(28)?.let { " • $it" }.orEmpty()
            SubtitleTrack(
                url = subUrl,
                label = "$langName$fileName",
                language = lang
            )
        }

        val sinhala = mapped.filter { it.language == "sin" || it.language == "si" }
        val english = mapped.filter { it.language == "eng" || it.language == "en" }.take(8)

        return sinhala + english
    }
}
