package com.pokerlanka.mixflix.core.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.pokerlanka.mixflix.MainActivity
import com.pokerlanka.mixflix.R

object DownloadNotifications {

    private const val CHANNEL_PROGRESS = "downloads"
    private const val CHANNEL_DONE = "downloads_done"
    const val PROGRESS_ID = 7101

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.download_channel_progress), NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, context.getString(R.string.download_channel_done), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_DOWNLOADS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** The notification the download work shows while it runs. [percent] null: size not known yet. */
    fun foregroundInfo(context: Context, title: String?, percent: Int?, queued: Int): ForegroundInfo {
        ensureChannels(context)
        val text = when {
            title == null -> context.getString(R.string.download_notification_starting)
            percent == null -> title
            else -> context.getString(R.string.download_notification_progress, title, percent)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.download_notification_title))
            .setContentText(text)
            .apply { if (queued > 0) setSubText(context.getString(R.string.download_notification_queued, queued)) }
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_ID, notification)
        }
    }

    /** A download finished, stopped for good, or needs the app to find the video again. */
    fun showResult(context: Context, item: DownloadEntity, status: DownloadStatus) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(context)
        val name = item.episodeTitle?.let { "${item.title} · $it" } ?: item.title
        val (icon, text) = when (status) {
            DownloadStatus.COMPLETED -> android.R.drawable.stat_sys_download_done to context.getString(R.string.download_done, name)
            DownloadStatus.NEEDS_STREAM -> android.R.drawable.stat_sys_warning to context.getString(R.string.download_needs_stream, name)
            else -> android.R.drawable.stat_sys_warning to context.getString(R.string.download_failed, name)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(icon)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(item.key.hashCode(), notification) }
    }
}
