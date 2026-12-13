package com.fasttouch.app.overlay

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.window.SplashScreen
import com.fasttouch.app.data.FastTouchRepository
import com.fasttouch.app.data.FastTouchSettings
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Hosts the trigger-zone pad and full-screen gesture overlay on a supplied [WindowManager].
 * Used by [FastTouchAccessibilityService] (with TYPE_ACCESSIBILITY_OVERLAY, no notification)
 * and as a fallback by [FastTouchOverlayService] (with TYPE_APPLICATION_OVERLAY).
 */
class OverlayController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val windowType: Int
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val wakeThresholdPx = 14f * context.resources.displayMetrics.density
    private var isScreenInteractive = powerManager.isInteractive

    private var triggerPadView: ZonePadView? = null
    private var triggerPadParams: WindowManager.LayoutParams? = null
    private var overlayView: GestureOverlayView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    private var installedAppsMap = emptyMap<String, InstalledApp>()
    private var gestures = emptyList<GestureBinding>()
    private var settings = FastTouchSettings()

    private var downRawX = 0f
    private var downRawY = 0f
    private var downTime = 0L
    private var forwardedToOverlay = false

    private val repoListener: () -> Unit = { reloadState() }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            refreshInstalledApps()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    removeTriggerPad()
                    removeOverlay()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    reloadState()
                }
            }
        }
    }

    fun start() {
        refreshInstalledApps(notify = false)
        FastTouchRepository.addListener(repoListener)

        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(packageReceiver, pkgFilter, Context.RECEIVER_NOT_EXPORTED)
            context.registerReceiver(screenReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(packageReceiver, pkgFilter)
            context.registerReceiver(screenReceiver, screenFilter)
        }
        reloadState()
    }

    fun destroy() {
        FastTouchRepository.removeListener(repoListener)
        try {
            context.unregisterReceiver(packageReceiver)
            context.unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        mainHandler.removeCallbacksAndMessages(null)
        removeTriggerPad()
        removeOverlay()
    }

    fun onConfigurationChanged() {
        removeOverlay()
        if (triggerPadView != null) attachOrUpdateTriggerPad()
    }

    fun reloadState() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { reloadState() }
            return
        }
        settings = FastTouchRepository.loadSettings(context)
        gestures = FastTouchRepository.loadGestures(context, installedAppsMap.values.toList())
        overlayView?.updateData(gestures, settings)

        val interactive = isScreenInteractive && powerManager.isInteractive
        val hasHostPermission = windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY ||
            Settings.canDrawOverlays(context)
        val onAwakeLockScreen = interactive && keyguardManager.isKeyguardLocked
        val inRecents = FastTouchAccessibilityService.instance != null &&
            FastTouchAccessibilityService.isInRecents
        val pausedInOtherApp = settings.onlyOnHomeScreen &&
            !onAwakeLockScreen &&
            FastTouchAccessibilityService.instance != null &&
            !FastTouchAccessibilityService.isOnHomeScreen

        if (!interactive || !settings.enabled || !hasHostPermission) {
            removeTriggerPad()
            removeOverlay()
            return
        }
        if (FastTouchOverlayService.isAppInForeground || inRecents || pausedInOtherApp) {
            removeTriggerPad()
            if (overlayView?.isExiting() != true) removeOverlay()
            return
        }
        attachOrUpdateTriggerPad()
    }

    private fun refreshInstalledApps(notify: Boolean = true) {
        Thread {
            val apps = FastTouchRepository.loadInstalledApps(context, forceRefresh = true)
            mainHandler.post {
                installedAppsMap = apps.associateBy { it.packageName }
                IconCache.clear()
                if (notify) reloadState()
            }
        }.start()
        if (installedAppsMap.isEmpty()) {
            installedAppsMap = FastTouchRepository.loadInstalledApps(context).associateBy { it.packageName }
        }
    }

    private fun getFullScreenBounds(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun applyEdgeToEdgeParams(params: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.fitInsetsTypes = 0
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun baseFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun attachOrUpdateTriggerPad() {
        val (screenW, screenH) = getFullScreenBounds()
        val zone = settings.triggerZone

        val xPx = (screenW * zone.x / 100f).roundToInt()
        val yPx = (screenH * zone.y / 100f).roundToInt()
        val wPx = (screenW * zone.width / 100f).roundToInt().coerceAtLeast(48)
        val hPx = (screenH * zone.height / 100f).roundToInt().coerceAtLeast(48)

        val params = WindowManager.LayoutParams(
            wPx,
            hPx,
            windowType,
            baseFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = xPx
            y = yPx
            applyEdgeToEdgeParams(this)
        }
        triggerPadParams = params

        val existing = triggerPadView
        if (existing != null) {
            existing.showHint = settings.showZoneHint
            try {
                windowManager.updateViewLayout(existing, params)
                return
            } catch (_: Exception) {
                removeTriggerPad()
            }
        }

        val pad = ZonePadView(context).apply {
            showHint = settings.showZoneHint
            setOnTouchListener { _, event -> handleTriggerPadTouch(event) }
        }
        triggerPadView = pad
        try {
            windowManager.addView(pad, params)
        } catch (_: Exception) {
            triggerPadView = null
        }
    }

    private fun handleTriggerPadTouch(event: MotionEvent): Boolean {
        val rawX = event.rawX
        val rawY = event.rawY

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = rawX
                downRawY = rawY
                downTime = SystemClock.uptimeMillis()
                forwardedToOverlay = false
                triggerPadView?.pulse(event.x, event.y)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!forwardedToOverlay) {
                    if (hypot(rawX - downRawX, rawY - downRawY) >= wakeThresholdPx) {
                        forwardedToOverlay = true
                        showFullOverlay(downRawX, downRawY, rawX, rawY)
                    }
                } else {
                    overlayView?.handleForwardedTouch(event)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (forwardedToOverlay) {
                    overlayView?.handleForwardedTouch(event)
                    forwardedToOverlay = false
                } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                    passThroughTap(rawX, rawY, SystemClock.uptimeMillis() - downTime)
                }
                return true
            }
        }
        return false
    }

    private fun passThroughTap(x: Float, y: Float, heldMs: Long) {
        if (!settings.passThroughTaps) return
        val a11y = FastTouchAccessibilityService.instance ?: return
        val pad = triggerPadView ?: return
        val params = triggerPadParams ?: return

        setPadTouchable(pad, params, false)
        val restore = Runnable { triggerPadView?.let { v -> triggerPadParams?.let { setPadTouchable(v, it, true) } } }
        mainHandler.postDelayed(restore, heldMs.coerceIn(60L, 1500L) + 600L)

        val ok = a11y.dispatchTap(x, y, heldMs.coerceIn(1L, 1500L)) {
            mainHandler.post {
                mainHandler.removeCallbacks(restore)
                restore.run()
            }
        }
        if (!ok) {
            mainHandler.removeCallbacks(restore)
            restore.run()
        }
    }

    private fun setPadTouchable(pad: View, params: WindowManager.LayoutParams, touchable: Boolean) {
        params.flags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        try {
            windowManager.updateViewLayout(pad, params)
        } catch (_: Exception) {
        }
    }

    private fun showFullOverlay(startX: Float, startY: Float, currX: Float, currY: Float) {
        if (overlayView != null) removeOverlay()

        val view = GestureOverlayView(
            context = context,
            installedAppsMap = installedAppsMap,
            gestures = gestures,
            settings = settings,
            onLaunchPackage = { pkg, ox, oy -> launchPackage(pkg, ox, oy) },
            onExecuteSystemAction = { action -> SystemActionExecutor.executeSystemAction(context, action) },
            onExecuteShortcut = { uri -> executeShortcut(uri) },
            onExitStarted = { makeOverlayUntouchable() },
            onFinished = { removeOverlay() }
        )
        view.seedInitialStroke(startX, startY, currX, currY)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            baseFlags() or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            applyEdgeToEdgeParams(this)
            title = "FastTouchOverlay"
        }

        overlayView = view
        overlayParams = params
        try {
            windowManager.addView(view, params)
        } catch (_: Exception) {
            overlayView = null
            overlayParams = null
        }
    }

    private fun executeShortcut(uri: String) {
        if (SystemActionExecutor.tryExecuteSilentShortcut(context, uri)) return
        if (keyguardManager.isKeyguardLocked) {
            val intent = SystemActionExecutor.buildShortcutIntent(uri) ?: return
            UnlockAndLaunchActivity.launchIntent(context, intent)
        } else {
            SystemActionExecutor.executeShortcut(context, uri)
        }
    }

    private fun launchPackage(pkg: String, originX: Float, originY: Float) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
        } ?: return
        if (keyguardManager.isKeyguardLocked) {
            UnlockAndLaunchActivity.launchIntent(context, launchIntent)
            return
        }
        try {
            val view = overlayView
            val opts = if (view != null && view.width > 0 && view.height > 0) {
                val sizePx = (64f * context.resources.displayMetrics.density).roundToInt()
                val half = sizePx / 2
                val left = (originX.roundToInt() - half).coerceIn(0, (view.width - sizePx).coerceAtLeast(0))
                val top = (originY.roundToInt() - half).coerceIn(0, (view.height - sizePx).coerceAtLeast(0))
                launchIntent.sourceBounds = Rect(left, top, left + sizePx, top + sizePx)
                ActivityOptions.makeClipRevealAnimation(view, left, top, sizePx, sizePx)
            } else {
                ActivityOptions.makeBasic()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                opts.setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_ICON)
            }
            context.startActivity(launchIntent, opts.toBundle())
        } catch (_: Exception) {
        }
    }

    private fun makeOverlayUntouchable() {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun removeTriggerPad() {
        triggerPadView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        triggerPadView = null
        triggerPadParams = null
    }

    private fun removeOverlay() {
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        overlayParams = null
    }
}

/** Invisible touch catcher for the trigger zone, with an optional faint hint and touch pulse. */
class ZonePadView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0x2EFFFFFF
    }
    private val hintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x0AFFFFFF }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    var showHint: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private var pulseX = 0f
    private var pulseY = 0f
    private var pulseAt = 0L

    fun pulse(x: Float, y: Float) {
        if (!showHint) return
        pulseX = x
        pulseY = y
        pulseAt = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!showHint) return
        val inset = hintPaint.strokeWidth
        rect.set(inset, inset, width - inset, height - inset)
        val r = 28f * density
        canvas.drawRoundRect(rect, r, r, hintFill)
        canvas.drawRoundRect(rect, r, r, hintPaint)

        val t = (SystemClock.uptimeMillis() - pulseAt) / 380f
        if (pulseAt > 0 && t < 1f) {
            pulsePaint.color = 0xFFFFFFFF.toInt()
            pulsePaint.alpha = ((1f - t) * 60).toInt()
            canvas.drawCircle(pulseX, pulseY, (18f + 40f * t) * density, pulsePaint)
            postInvalidateOnAnimation()
        }
    }
}
