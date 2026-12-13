package com.fasttouch.app.overlay

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import com.fasttouch.app.R
import com.fasttouch.app.data.SystemAction

/** Executes built-in system actions and launcher shortcuts triggered by gestures. */
object SystemActionExecutor {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var torchEnabled = false

    @Volatile
    private var torchCallbackRegistered = false

    fun executeSystemAction(context: Context, action: SystemAction) {
        when (action) {
            SystemAction.FLASHLIGHT -> toggleFlashlight(context)

            SystemAction.WIFI_PANEL -> {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
                startSafely(context, intent) {
                    startSafely(context, Intent(Settings.ACTION_WIFI_SETTINGS))
                }
            }

            SystemAction.BLUETOOTH -> startSafely(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

            SystemAction.VPN_SETTINGS -> startSafely(context, Intent(Settings.ACTION_VPN_SETTINGS))

            SystemAction.SCREENSHOT -> {
                // Wait briefly so the overlay scrim fades out before taking the screenshot.
                mainHandler.postDelayed({
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        FastTouchAccessibilityService.instance?.performGlobalAction(
                            AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                        )
                    }
                }, 240L)
            }

            SystemAction.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    FastTouchAccessibilityService.instance?.performGlobalAction(
                        AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
                    )
                }
            }

            SystemAction.QUICK_SETTINGS -> {
                FastTouchAccessibilityService.instance?.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
                )
            }

            SystemAction.MEDIA_PLAY_PAUSE -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            }
        }
    }

    fun buildShortcutIntent(uri: String): Intent? = try {
        Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Toggles SagerNet/Husi-based VPNs via their Tasker BroadcastReceiver with zero
     * Activity window creation, completely avoiding Android's sliding black status bar.
     */
    fun tryExecuteSilentShortcut(context: Context, uri: String): Boolean {
        val intent = buildShortcutIntent(uri) ?: return false
        val comp = intent.component ?: return false
        if (!comp.className.endsWith(".QuickToggleShortcut")) return false

        val pkg = comp.packageName
        val receivers = context.packageManager.queryBroadcastReceivers(
            Intent("com.twofortyfouram.locale.intent.action.FIRE_SETTING").setPackage(pkg),
            0
        )
        val targetReceiver = receivers.firstOrNull { it.activityInfo.exported } ?: return false

        val vpnActive = isVpnActive(context)
        val bundle = Bundle().apply {
            putInt("action", if (vpnActive) 1 else 0)
            putLong("profileId", -1L)
        }
        val broadcast = Intent("com.twofortyfouram.locale.intent.action.FIRE_SETTING").apply {
            component = ComponentName(pkg, targetReceiver.activityInfo.name)
            putExtra("com.twofortyfouram.locale.intent.extra.BUNDLE", bundle)
        }
        return try {
            context.sendBroadcast(broadcast)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isVpnActive(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        for (net in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(net) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true
        }
        return false
    }

    fun executeShortcut(context: Context, uri: String) {
        if (tryExecuteSilentShortcut(context, uri)) return
        val intent = buildShortcutIntent(uri) ?: return
        try {
            val opts = ActivityOptions.makeCustomAnimation(context, R.anim.no_anim, R.anim.no_anim).toBundle()
            context.startActivity(intent, opts)
        } catch (_: Exception) {
        }
    }

    private fun toggleFlashlight(context: Context) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        if (!torchCallbackRegistered) {
            torchCallbackRegistered = true
            try {
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        torchEnabled = enabled
                    }
                }, mainHandler)
            } catch (_: Exception) {
            }
        }
        try {
            val camId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return

            val next = !torchEnabled
            cm.setTorchMode(camId, next)
            torchEnabled = next
        } catch (_: Exception) {
        }
    }

    private fun startSafely(context: Context, intent: Intent, onFail: (() -> Unit)? = null) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            onFail?.invoke()
        }
    }
}
