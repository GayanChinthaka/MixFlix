package com.pokerlanka.mixflix.core.updater

import androidx.annotation.StringRes
import com.pokerlanka.mixflix.BuildConfig
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.ErrorMessages
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val downloadUrl: String?
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class Error(@StringRes val messageRes: Int) : UpdateCheckState
}

/**
 * GitHub Releases updater modeled after Mixora's Updater.
 */
object MixFlixUpdater {
    const val GITHUB_REPO = "GayanChinthaka/MixFlix"
    const val GITHUB_RELEASES_URL = "https://github.com/$GITHUB_REPO/releases"
    const val GITHUB_REPO_URL = "https://github.com/$GITHUB_REPO"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val semVerRegex = Regex("""(?i)\bv?(\d+)\.(\d+)\.(\d+)""")

    suspend fun checkForUpdates(): UpdateCheckState = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        suspendRunCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext UpdateCheckState.UpToDate(currentVersion)
                }
                if (!resp.isSuccessful) {
                    AppLog.w("Update check: GitHub returned HTTP ${resp.code}")
                    return@withContext UpdateCheckState.Error(ErrorMessages.fromHttpStatus(resp.code))
                }
                val json = JSONObject(resp.body?.string() ?: "{}")
                val tag = json.optString("tag_name", "")
                val name = json.optString("name", tag)
                val body = json.optString("body", "")
                val publishedAt = json.optString("published_at", "").take(10)
                val htmlUrl = json.optString("html_url", GITHUB_RELEASES_URL)
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val dl = asset.optString("browser_download_url", "")
                        if (dl.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = dl
                            break
                        }
                    }
                }
                val release = ReleaseInfo(
                    tagName = tag,
                    name = name,
                    body = body,
                    publishedAt = publishedAt,
                    htmlUrl = htmlUrl,
                    downloadUrl = apkUrl
                )
                if (isNewerVersion(tag, currentVersion)) {
                    UpdateCheckState.UpdateAvailable(release)
                } else {
                    UpdateCheckState.UpToDate(currentVersion)
                }
            }
        }.getOrElse { err ->
            AppLog.w("Update check failed", err)
            UpdateCheckState.Error(ErrorMessages.from(err))
        }
    }

    private fun isNewerVersion(remoteTag: String, current: String): Boolean {
        val r = semVerRegex.find(remoteTag)?.groupValues ?: return false
        val c = semVerRegex.find(current)?.groupValues ?: return false
        val rTuple = Triple(r[1].toInt(), r[2].toInt(), r[3].toInt())
        val cTuple = Triple(c[1].toInt(), c[2].toInt(), c[3].toInt())
        if (rTuple.first != cTuple.first) return rTuple.first > cTuple.first
        if (rTuple.second != cTuple.second) return rTuple.second > cTuple.second
        return rTuple.third > cTuple.third
    }
}
