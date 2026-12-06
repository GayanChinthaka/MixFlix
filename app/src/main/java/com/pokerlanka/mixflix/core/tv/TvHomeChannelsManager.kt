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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Publishes Continue Watching, Trending Movies, and Trending TV Series channels
 * to the Android TV / Google TV Home Screen.
 */
object TvHomeChannelsManager {

    private const val PREFS_NAME = "mixflix_tv_channels"

    suspend fun publishChannels(
        context: Context,
        continueWatching: List<WatchHistoryEntity>,
        trendingMovies: List<MediaItem>,
        trendingTv: List<MediaItem>
    ) = withContext(Dispatchers.IO) {
        runCatching {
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
                syncChannel(context, "continue_watching", "Continue Watching", cwItems, isDefault = true)
            }
            if (trendingMovies.isNotEmpty()) {
                syncChannel(context, "trending_movies", "Trending Movies", trendingMovies.take(12), isDefault = true)
            }
            if (trendingTv.isNotEmpty()) {
                syncChannel(context, "trending_tv", "Trending TV Series", trendingTv.take(12), isDefault = false)
            }
        }
    }

    private fun syncChannel(
        context: Context,
        key: String,
        displayName: String,
        items: List<MediaItem>,
        isDefault: Boolean
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var channelId = prefs.getLong(key, -1L)

        if (channelId == -1L) {
            val builder = Channel.Builder()
                .setType(TvContractCompat.Channels.TYPE_PREVIEW)
                .setDisplayName(displayName)
                .setAppLinkIntentUri(Uri.parse("mixflix://home"))

            val channelUri = context.contentResolver.insert(
                TvContractCompat.Channels.CONTENT_URI,
                builder.build().toContentValues()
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

        // Replace programs in this channel with fresh items
        context.contentResolver.delete(
            TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
            null,
            null
        )

        items.forEach { item ->
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("extra_media_id", item.id)
                putExtra("extra_media_type", item.mediaType.apiPath)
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
