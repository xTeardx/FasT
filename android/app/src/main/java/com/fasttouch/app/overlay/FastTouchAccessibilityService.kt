package com.fasttouch.app.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Path
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager

/**
 * Hosts the gesture overlay directly via TYPE_ACCESSIBILITY_OVERLAY (no persistent notification),
 * replays plain taps in the trigger zone, and tracks whether the user is on the Home screen.
 */
class FastTouchAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: FastTouchAccessibilityService? = null
            private set

        @Volatile
        var isOnHomeScreen: Boolean = false
            private set

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, FastTouchAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any {
                ComponentName.unflattenFromString(it) == expected
            }
        }
    }

    private var homePackages: Set<String> = emptySet()
    private var imePackages: Set<String> = emptySet()
    private var overlayController: OverlayController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        refreshSystemPackages()
        isOnHomeScreen = false
        overlayController = OverlayController(
            context = this,
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager,
            windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        ).also { it.start() }
        // Stop the fallback foreground service so its silent notification disappears.
        stopService(Intent(this, FastTouchOverlayService::class.java))
    }

    fun syncOverlay() {
        overlayController?.reloadState()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.onConfigurationChanged()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    private fun tearDown() {
        overlayController?.destroy()
        overlayController = null
        instance = null
        isOnHomeScreen = true
        FastTouchOverlayService.syncServiceState(applicationContext)
    }

    private fun refreshSystemPackages() {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homes = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.activityInfo?.packageName }
            .toMutableSet()
        packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.let { homes.add(it) }
        homePackages = homes

        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imePackages = imm?.enabledInputMethodList?.mapNotNull { it.packageName }?.toSet().orEmpty()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Ignore transient/system windows (notifications, volume, keyboard, own overlay).
        if (pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg in imePackages
        ) {
            return
        }

        val onHome = pkg in homePackages
        if (onHome != isOnHomeScreen) {
            isOnHomeScreen = onHome
            overlayController?.reloadState()
        }
    }

    override fun onInterrupt() = Unit

    fun dispatchTap(x: Float, y: Float, durationMs: Long, onDone: () -> Unit): Boolean {
        val path = Path().apply { moveTo(x.coerceAtLeast(0f), y.coerceAtLeast(0f)) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(1L)))
            .build()
        return try {
            dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) = onDone()
                    override fun onCancelled(gestureDescription: GestureDescription?) = onDone()
                },
                null
            )
        } catch (_: Exception) {
            false
        }
    }
}
