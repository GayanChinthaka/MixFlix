package com.pokerlanka.mixflix.core.tv

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import com.pokerlanka.mixflix.MainActivity
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.model.MediaItem
import com.pokerlanka.mixflix.core.model.MediaType
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Publishes Continue Watching, Trending Movies, and Trending TV Series channels
 * to the Android TV / Google TV Home Screen.
 */
object TvHomeChannelsManager {

    private const val PREFS_NAME = "mixflix_tv_channels"

    private val _hiddenChannels = kotlinx.coroutines.flow.MutableStateFlow<List<Pair<String, Long>>>(emptyList())

    /**
     * The app's rows that Android keeps off the TV home screen, as (key, channel id).
     * Settings offers to add them; the system prompt only opens from an activity.
     */
    val hiddenChannels: kotlinx.coroutines.flow.StateFlow<List<Pair<String, Long>>> = _hiddenChannels

    /** Checks again which rows are hidden, after the viewer answered the system prompt. */
    suspend fun refreshHidden(context: Context) = withContext(Dispatchers.IO) {
        _hiddenChannels.value = _hiddenChannels.value.filterNot { (_, id) -> isBrowsable(context, id) }
    }

    suspend fun publishChannels(
        context: Context,
        continueWatching: List<WatchHistoryEntity>,
        trendingMovies: List<MediaItem>,
        trendingTv: List<MediaItem>
    ) = withContext(Dispatchers.IO) {
        suspendRunCatching {
            if (continueWatching.isNotEmpty()) {
                val cwItems = continueWatching.take(10).map {
                    MediaItem(
                        id = it.mediaId,
                        title = it.title,
                        overview = it.episodeTitle.orEmpty(),
                        posterUrl = it.posterUrl,
                        backdropUrl = it.backdropUrl,
                        releaseYear = "",
                        rating = 0.0,
                        mediaType = if (it.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                    )
                }
                syncChannel(context, "continue_watching", context.getString(R.string.home_continue_watching), cwItems, isDefault = true)
            } else {
                // Another profile's titles, or a profile with a PIN: show nothing rather than them.
                clearChannelPrograms(context, "continue_watching")
            }
            if (trendingMovies.isNotEmpty()) {
                syncChannel(context, "trending_movies", context.getString(R.string.home_trending_movies), trendingMovies.take(12), isDefault = true)
            }
            if (trendingTv.isNotEmpty()) {
                syncChannel(context, "trending_tv", context.getString(R.string.home_trending_tv), trendingTv.take(12), isDefault = true)
            }
        }.onFailure { AppLog.w("Could not update the Android TV home-screen channels", it) }
    }

    private fun clearChannelPrograms(context: Context, key: String) {
        val channelId = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getLong(key, -1L)
        if (channelId == -1L) return
        context.contentResolver.delete(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), null, null)
    }

    private fun isBrowsable(context: Context, channelId: Long): Boolean =
        runCatching {
            context.contentResolver.query(TvContractCompat.buildChannelUri(channelId), null, null, null, null)
                ?.use { c -> c.moveToFirst() && Channel.fromCursor(c).isBrowsable }
        }.getOrNull() ?: false

    private fun syncChannel(
        context: Context,
        key: String,
        displayName: String,
        items: List<MediaItem>,
        isDefault: Boolean
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var channelId = prefs.getLong(key, -1L)

        // Clicking the channel's logo opens the app. (Earlier versions pointed at a
        // mixflix:// link that nothing handled, so existing channels are updated too.)
        val openAppIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val channel = Channel.Builder()
            .setType(TvContractCompat.Channels.TYPE_PREVIEW)
            .setDisplayName(displayName)
            .setAppLinkIntent(openAppIntent)
            .build()

        if (channelId != -1L) {
            context.contentResolver.update(
                TvContractCompat.buildChannelUri(channelId),
                channel.toContentValues(),
                null,
                null
            )
        } else {
            val channelUri = context.contentResolver.insert(
                TvContractCompat.Channels.CONTENT_URI,
                channel.toContentValues()
            ) ?: return

            channelId = ContentUris.parseId(channelUri)
            prefs.edit().putLong(key, channelId).apply()

            runCatching {
                val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_foreground)
                if (bmp != null) ChannelLogoUtils.storeChannelLogo(context, channelId, bmp)
            }
            if (isDefault) {
                runCatching { TvContractCompat.requestChannelBrowsable(context, channelId) }
            }
        }

        // Android shows only the app's first channel by itself; the others stay hidden
        // until the viewer adds them from Settings.
        val others = _hiddenChannels.value.filterNot { it.first == key }
        _hiddenChannels.value = if (isBrowsable(context, channelId)) others else others + (key to channelId)

        // Replace programs in this channel with fresh items
        context.contentResolver.delete(
            TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
            null,
            null
        )

        items.forEach { item ->
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra(MainActivity.EXTRA_MEDIA_ID, item.id)
                putExtra(MainActivity.EXTRA_MEDIA_TYPE, item.mediaType.apiPath)
                item.ytsUrl?.let { putExtra(MainActivity.EXTRA_YTS_URL, it) }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val programBuilder = PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(
                    if (item.mediaType == MediaType.TV) TvContractCompat.PreviewPrograms.TYPE_TV_SERIES
                    else TvContractCompat.PreviewPrograms.TYPE_MOVIE
                )
                .setTitle(item.title)
                .setDescription(item.overview)
                .setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
                .setIntent(launchIntent)

            val artUrl = item.posterUrl ?: item.backdropUrl
            if (!artUrl.isNullOrBlank()) {
                programBuilder.setPosterArtUri(Uri.parse(artUrl))
            }

            context.contentResolver.insert(
                TvContractCompat.PreviewPrograms.CONTENT_URI,
                programBuilder.build().toContentValues()
            )
        }
    }
}
