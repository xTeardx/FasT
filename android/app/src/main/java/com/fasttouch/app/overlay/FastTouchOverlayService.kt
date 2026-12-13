package com.fasttouch.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager
import com.fasttouch.app.MainActivity
import com.fasttouch.app.R
import com.fasttouch.app.data.FastTouchRepository

/**
 * Fallback foreground service used only when [FastTouchAccessibilityService] is not enabled.
 * When Accessibility is active, the overlay runs directly inside it with zero notifications.
 */
class FastTouchOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "fast_touch_overlay"
        private const val NOTIF_ID = 101

        @Volatile
        var isAppInForeground = false
            private set

        fun setAppInForeground(context: Context, inForeground: Boolean) {
            isAppInForeground = inForeground
            syncServiceState(context)
        }

        fun syncServiceState(context: Context) {
            val intent = Intent(context, FastTouchOverlayService::class.java)
            val a11y = FastTouchAccessibilityService.instance
            if (a11y != null || FastTouchAccessibilityService.isEnabled(context)) {
                context.stopService(intent)
                a11y?.syncOverlay()
                return
            }

            val settings = FastTouchRepository.loadSettings(context)
            val canOverlay = Settings.canDrawOverlays(context)
            if (settings.enabled && canOverlay) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                } catch (_: Exception) {
                    // Background start restrictions — will be retried when the app is opened.
                }
            } else {
                context.stopService(intent)
            }
        }
    }

    private var overlayController: OverlayController? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIF_ID, createNotification())
        overlayController = OverlayController(
            context = this,
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager,
            windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        ).also { it.start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        overlayController?.reloadState()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.onConfigurationChanged()
    }

    override fun onDestroy() {
        overlayController?.destroy()
        overlayController = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setSmallIcon(com.fasttouch.app.R.drawable.ic_stat_fasttouch)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }
}
