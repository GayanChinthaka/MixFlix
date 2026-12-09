package com.pokerlanka.mixflix.core.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pokerlanka.mixflix.MainActivity
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the phone sending a download to the TV while its screen is off: a notification says
 * so and has Stop, and Wi-Fi and the processor stay awake. Ends when the viewer taps Stop,
 * when the TV closes the video (the app calls [stop]), or when the TV has asked for nothing
 * for [IDLE_MS].
 */
class WatchOnTvService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var idleJob: Job? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AppLog.i("Watch on TV: stopped from the notification")
            stop(this)
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(title),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            )
        } catch (e: Exception) {
            // The video still plays while the app is open; it may stop once the screen is off.
            AppLog.w("Watch on TV: could not keep the phone awake: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        holdLocks()
        if (idleJob?.isActive != true) idleJob = scope.launch { stopWhenIdle() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        super.onDestroy()
    }

    private suspend fun stopWhenIdle() {
        val server = DownloadLanServer.get(this)
        while (scope.isActive) {
            delay(CHECK_EVERY_MS)
            if (!server.isRunning) {
                stopSelf()
                return
            }
            if (SystemClock.elapsedRealtime() - server.lastRequestAt > IDLE_MS) {
                AppLog.i("Watch on TV: the TV asked for nothing for ${IDLE_MS / 60_000} minutes; stopping")
                stop(this)
                return
            }
        }
    }

    private fun holdLocks() {
        if (wifiLock == null) {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wifi?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MixFlix:WatchOnTv")
                ?.apply { setReferenceCounted(false) }
        }
        if (wakeLock == null) {
            val power = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MixFlix:WatchOnTv")
                ?.apply { setReferenceCounted(false) }
        }
        runCatching { wifiLock?.acquire() }
        // Held again on each new video; let go after the longest film, whatever happens.
        runCatching { wakeLock?.acquire(MAX_WAKE_MS) }
    }

    private fun notification(title: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.watch_on_tv_channel), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, WatchOnTvService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = getString(R.string.watch_on_tv_notification_text, title)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.watch_on_tv_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.watch_on_tv_stop), stop)
            .build()
    }

    companion object {
        private const val CHANNEL = "watch_on_tv"
        private const val NOTIFICATION_ID = 7201
        private const val ACTION_STOP = "com.pokerlanka.mixflix.WATCH_ON_TV_STOP"
        private const val EXTRA_TITLE = "title"
        private const val CHECK_EVERY_MS = 60_000L
        private const val IDLE_MS = 30 * 60_000L
        private const val MAX_WAKE_MS = 4 * 60 * 60_000L

        /** Shows the notification and keeps the phone awake. Call it while the app is open. */
        fun start(context: Context, title: String) {
            val intent = Intent(context, WatchOnTvService::class.java).putExtra(EXTRA_TITLE, title)
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { AppLog.w("Watch on TV: could not start the service: ${it.message}") }
        }

        /** Stops sending downloads to the TV, and the notification with it. */
        fun stop(context: Context) {
            DownloadLanServer.get(context).stop()
            context.stopService(Intent(context, WatchOnTvService::class.java))
        }
    }
}
