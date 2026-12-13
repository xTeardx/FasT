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
import com.fasttouch.app.R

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

        @Volatile
        var isInRecents: Boolean = false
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
    private var recentsKeywords: List<String> = emptyList()
    private var overlayController: OverlayController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        refreshSystemPackages()
        recentsKeywords = getString(R.string.a11y_recents_keywords)
            .split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        isOnHomeScreen = false
        isInRecents = false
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
        isInRecents = false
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
        val cls = event.className?.toString().orEmpty()
        val changes = event.contentChangeTypes

        // Detect Recents / Overview across Pixel Launcher, QuickStep, One UI, and HyperOS.
        if (isRecentsClassName(cls)) {
            val entering = (changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED) == 0
            if (isInRecents != entering) {
                isInRecents = entering
                overlayController?.reloadState()
            }
            return
        }

        // Ignore transient/system windows (notifications, volume, keyboard, own overlay).
        if (pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg in imePackages
        ) {
            return
        }

        val onHome = pkg in homePackages
        val nextInRecents = if (onHome && isRecentsEventText(event)) {
            (changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED) == 0
        } else {
            false
        }

        if (onHome != isOnHomeScreen || nextInRecents != isInRecents) {
            isOnHomeScreen = onHome
            isInRecents = nextInRecents
            overlayController?.reloadState()
        }
    }

    private fun isRecentsClassName(cls: String): Boolean =
        cls.contains("Recents", ignoreCase = true) ||
            cls.contains("Overview", ignoreCase = true)

    private fun isRecentsEventText(event: AccessibilityEvent): Boolean {
        if (recentsKeywords.isEmpty()) return false
        val joined = buildString {
            event.text?.forEach { append(it).append(' ') }
            event.contentDescription?.let { append(it) }
        }
        if (joined.isBlank()) return false
        return recentsKeywords.any { joined.contains(it, ignoreCase = true) }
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
