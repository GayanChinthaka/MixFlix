package com.pokerlanka.mixflix.core.network

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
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

private data class OpenSubRestDto(
    @SerializedName("SubFileName") val subFileName: String? = null,
    @SerializedName("SubDownloadLink") val subDownloadLink: String? = null,
    @SerializedName("LanguageName") val languageName: String? = null,
    @SerializedName("SubFormat") val subFormat: String? = null
)

class SubtitleRepository(private val context: Context) {
    private val gson = Gson()

    suspend fun fetchSubtitles(
        imdbId: String?,
        title: String,
        mediaType: MediaType,
        season: Int = 1,
        episode: Int = 1
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val sinhalaTracks = fetchSinhalaFromOpenSubRest(imdbId, title, mediaType, season, episode)
        val stremioTracks = fetchFromStremio(imdbId, mediaType, season, episode)
        (sinhalaTracks + stremioTracks).distinctBy { it.url }
    }

    private fun fetchSinhalaFromOpenSubRest(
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

            if (list.isNotEmpty()) {
                return list.take(8).mapNotNull { dto ->
                    val dlUrl = dto.subDownloadLink ?: return@mapNotNull null
                    val fileName = dto.subFileName?.take(30)?.let { " • $it" }.orEmpty()
                    // Download & gunzip top Sinhala subtitles to local cache so ExoPlayer reads UTF-8 .srt directly
                    val localUri = downloadAndGunzip(dlUrl, dto.subFileName ?: "sinhala.srt") ?: return@mapNotNull null
                    SubtitleTrack(
                        url = localUri,
                        label = "සිංහල (Sinhala)$fileName",
                        language = "si"
                    )
                }
            }
        }
        return emptyList()
    }

    private fun downloadAndGunzip(url: String, hintName: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TemporaryUserAgent")
            .build()
        NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bytes = resp.body?.bytes() ?: return null
            val safeName = hintName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(context.cacheDir, "sub_${url.hashCode()}_$safeName.srt")
            if (url.endsWith(".gz", ignoreCase = true) || (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())) {
                GZIPInputStream(bytes.inputStream()).use { gis ->
                    outFile.outputStream().use { fos -> gis.copyTo(fos) }
                }
            } else {
                outFile.writeBytes(bytes)
            }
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
