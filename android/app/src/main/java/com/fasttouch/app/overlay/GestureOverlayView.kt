package com.fasttouch.app.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.fasttouch.app.R
import com.fasttouch.app.data.BindingMode
import com.fasttouch.app.data.FastTouchSettings
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import com.fasttouch.app.data.SelectionMode
import com.fasttouch.app.data.SystemAction
import com.fasttouch.app.engine.GestureRecognizer
import com.fasttouch.app.engine.GestureTemplate
import com.fasttouch.app.engine.Point
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Full-screen overlay coordinator that handles touch input, gesture recognition,
 * and phase transitions while delegating visuals to [AuroraBackdrop],
 * [GestureTrailRenderer], [SparkleSystem], and [FolderCloudController].
 */
class GestureOverlayView(
    context: Context,
    private val installedAppsMap: Map<String, InstalledApp>,
    private var gestures: List<GestureBinding>,
    private var settings: FastTouchSettings,
    private val onLaunchPackage: (String, Float, Float) -> Unit,
    private val onExecuteSystemAction: (SystemAction) -> Unit,
    private val onExecuteShortcut: (String) -> Unit,
    private val onExitStarted: () -> Unit,
    private val onFinished: () -> Unit
) : View(context) {

    private enum class Phase { DRAWING, CLOUD, EXITING }
    private enum class ExitKind { DISMISS, LAUNCH, NO_MATCH }

    companion object {
        private const val ENTER_MS = 200f
        private const val EXIT_DISMISS_MS = 200L
        private const val EXIT_LAUNCH_MS = 200L
        private const val EXIT_LAUNCH_SCRIM_MS = 155f
        private const val NO_MATCH_HOLD_MS = 620L
        private const val CLOUD_IDLE_TIMEOUT_MS = 7000L
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val backdrop = AuroraBackdrop()
    private val trail = GestureTrailRenderer(density)
    private val sparkles = SparkleSystem(density)
    private val cloud = FolderCloudController(density)

    private var phase = Phase.DRAWING
    private val createdAt = SystemClock.uptimeMillis()
    private var finished = false

    // ---- Drawing state
    private val strokes = mutableListOf<MutableList<Point>>()
    private var currentStroke = mutableListOf<Point>()
    private var emaX = 0f
    private var emaY = 0f
    private var hasEma = false
    private var isPointerDown = false

    private var dwellAnchorX = 0f
    private var dwellAnchorY = 0f
    private var dwellStartMs = 0L

    private var pendingEvalAt = 0L
    private var pendingEvalStart = 0L
    private var pendingX = 0f
    private var pendingY = 0f
    private var lastInteractionAt = 0L

    // ---- Exit / launch bloom state
    private var exitAt = 0L
    private var exitKind = ExitKind.DISMISS
    private var exitDuration = EXIT_DISMISS_MS
    private var launchBitmap: Bitmap? = null
    private var launchX = 0f
    private var launchY = 0f
    private var noMatchAt = 0L
    private var noMatchText = ""
    private var noMatchX = 0f
    private var noMatchY = 0f
    private var strokeFadeFrom = 0L

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpRect = RectF()

    private val screenLoc = IntArray(2)
    private var locX = 0
    private var locY = 0

    private val frameLoop = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow || finished) return
            step()
            invalidate()
            postOnAnimation(this)
        }
    }

    init {
        setLayerType(LAYER_TYPE_NONE, null)
        isHapticFeedbackEnabled = true
    }

    private fun refreshScreenLoc() {
        getLocationOnScreen(screenLoc)
        locX = screenLoc[0]
        locY = screenLoc[1]
    }

    private fun toLocal(rawX: Float, rawY: Float): Pair<Float, Float> =
        (rawX - locX) to (rawY - locY)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        refreshScreenLoc()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postOnAnimation(frameLoop)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(frameLoop)
        backdrop.recycle()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backdrop.resize(w, h)
        trail.resize(w, h)
    }

    fun updateData(newGestures: List<GestureBinding>, newSettings: FastTouchSettings) {
        gestures = newGestures
        settings = newSettings
    }

    fun seedInitialStroke(startX: Float, startY: Float, currX: Float, currY: Float) {
        phase = Phase.DRAWING
        strokes.clear()
        val sx = startX + 0.42f * (currX - startX)
        val sy = startY + 0.42f * (currY - startY)
        currentStroke = mutableListOf(Point(startX, startY, 0), Point(sx, sy, 0))
        strokes.add(currentStroke)
        emaX = sx
        emaY = sy
        hasEma = true
        isPointerDown = true
        dwellAnchorX = sx
        dwellAnchorY = sy
        dwellStartMs = SystemClock.uptimeMillis()
        haptic(HapticFeedbackConstants.KEYBOARD_TAP)
        sparkles.spawn(sx, sy, 3)
        invalidate()
    }

    fun handleForwardedTouch(event: MotionEvent): Boolean = onTouchEvent(event)

    fun dismissAnimated() {
        if (phase != Phase.EXITING) startExit(ExitKind.DISMISS)
    }

    fun isExiting(): Boolean = phase == Phase.EXITING

    // ------------------------------------------------------------------ touch

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (phase == Phase.EXITING) return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN) refreshScreenLoc()
        val (x, y) = toLocal(event.rawX, event.rawY)
        val now = SystemClock.uptimeMillis()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (phase == Phase.CLOUD && !cloud.oneStrokeActive) {
                    lastInteractionAt = now
                    val hit = cloud.findHit(x, y)
                    if (hit != null) {
                        cloud.pressedPackage = hit.app.packageName
                        haptic(HapticFeedbackConstants.VIRTUAL_KEY)
                    } else if (!cloud.containsExpanded(x, y)) {
                        startExit(ExitKind.DISMISS)
                    }
                    return true
                }

                cancelPendingEvaluation()
                isPointerDown = true
                emaX = x
                emaY = y
                hasEma = true
                currentStroke = mutableListOf(Point(x, y, strokes.size))
                strokes.add(currentStroke)
                dwellAnchorX = x
                dwellAnchorY = y
                dwellStartMs = now
                sparkles.spawn(x, y, 3)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (phase == Phase.CLOUD) {
                    lastInteractionAt = now
                    if (cloud.oneStrokeActive && isPointerDown) {
                        updateHoveredIcon(x, y)
                    } else if (cloud.pressedPackage != null) {
                        val hit = cloud.findHit(x, y)?.app?.packageName
                        if (hit != cloud.pressedPackage) cloud.pressedPackage = null
                    }
                    return true
                }
                if (!isPointerDown || phase != Phase.DRAWING) return true

                for (h in 0 until event.historySize) {
                    val (hx, hy) = toLocal(
                        event.getHistoricalX(h) + (event.rawX - event.x),
                        event.getHistoricalY(h) + (event.rawY - event.y)
                    )
                    addDrawPoint(hx, hy, now)
                }
                addDrawPoint(x, y, now)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasDown = isPointerDown
                isPointerDown = false
                if (phase == Phase.CLOUD) {
                    lastInteractionAt = now
                    if (cloud.oneStrokeActive) {
                        val pkg = cloud.hoveredPackage
                        if (pkg != null && event.actionMasked == MotionEvent.ACTION_UP) {
                            launchFromCloud(pkg)
                        } else {
                            cloud.oneStrokeActive = false
                            cloud.hoveredPackage = null
                        }
                    } else {
                        val pkg = cloud.pressedPackage
                        cloud.pressedPackage = null
                        if (pkg != null && event.actionMasked == MotionEvent.ACTION_UP &&
                            cloud.findHit(x, y)?.app?.packageName == pkg
                        ) {
                            launchFromCloud(pkg)
                        }
                    }
                    return true
                }
                if (phase == Phase.DRAWING && wasDown) {
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        startExit(ExitKind.DISMISS)
                    } else {
                        scheduleEvaluation(x, y)
                    }
                }
                return true
            }
        }
        return true
    }

    private fun addDrawPoint(x: Float, y: Float, now: Long) {
        val sx = if (hasEma) emaX + 0.5f * (x - emaX) else x
        val sy = if (hasEma) emaY + 0.5f * (y - emaY) else y
        emaX = sx
        emaY = sy
        hasEma = true

        val last = currentStroke.lastOrNull()
        if (last == null || hypot(sx - last.x, sy - last.y) >= dp(2.5f)) {
            currentStroke.add(Point(sx, sy, max(0, strokes.size - 1)))
            if (Random.nextFloat() < 0.55f) sparkles.spawn(sx, sy, 1)
        }
        if (hypot(sx - dwellAnchorX, sy - dwellAnchorY) > dp(11f)) {
            dwellAnchorX = sx
            dwellAnchorY = sy
            dwellStartMs = now
        }
    }

    // ------------------------------------------------------------- recognition

    private fun scheduleEvaluation(x: Float, y: Float) {
        val last = strokes.lastOrNull()?.lastOrNull()
        pendingX = last?.x ?: x
        pendingY = last?.y ?: y
        val delay = settings.recognitionDelayMs.coerceAtLeast(0)
        if (delay == 0) {
            evaluateNow()
            return
        }
        val now = SystemClock.uptimeMillis()
        pendingEvalStart = now
        pendingEvalAt = now + delay
    }

    private fun cancelPendingEvaluation() {
        pendingEvalAt = 0L
        pendingEvalStart = 0L
    }

    private fun evaluateNow() {
        cancelPendingEvaluation()
        val totalLen = GestureRecognizer.computeTotalLength(strokes)
        if (totalLen < dp(30f)) {
            startExit(ExitKind.DISMISS)
            return
        }
        val match = recognizeNow()
        if (match != null) {
            handleMatch(match, pendingX, pendingY, false)
        } else {
            showNoMatch(context.getString(R.string.overlay_no_match), pendingX, pendingY)
        }
    }

    private fun recognizeNow(): GestureBinding? {
        val templates = gestures.map { GestureTemplate(it.id, it.name, it.samples) }
        val result = GestureRecognizer.recognizeGesture(strokes, templates, settings.sensitivity)
            ?: return null
        return gestures.firstOrNull { it.id == result.templateId }
    }

    private fun handleMatch(binding: GestureBinding, anchorX: Float, anchorY: Float, isOneStroke: Boolean) {
        if (binding.systemAction != null) {
            haptic(confirmHaptic())
            onExecuteSystemAction(binding.systemAction)
            startExit(
                if (binding.systemAction == SystemAction.SCREENSHOT) ExitKind.DISMISS else ExitKind.LAUNCH
            )
            return
        }
        val shortcut = binding.shortcutUri
        if (!shortcut.isNullOrBlank()) {
            haptic(confirmHaptic())
            val iconApp = binding.shortcutPackage?.let { installedAppsMap[it] }
            if (iconApp != null) {
                launchBitmap = IconCache.circular(iconApp.packageName, iconApp.icon, dp(64f).toInt())
                launchX = anchorX
                launchY = (anchorY - dp(56f)).coerceAtLeast(dp(72f))
            }
            onExecuteShortcut(shortcut)
            startExit(ExitKind.LAUNCH)
            return
        }
        val apps = binding.packages.mapNotNull { installedAppsMap[it] }
        if (apps.isEmpty()) {
            showNoMatch(context.getString(R.string.overlay_app_not_found), anchorX, anchorY)
            return
        }
        if (binding.mode == BindingMode.APP || apps.size == 1) {
            launchDirect(apps.first(), anchorX, anchorY)
        } else {
            openCloud(binding, apps, anchorX, anchorY, isOneStroke)
        }
    }

    private fun launchDirect(app: InstalledApp, x: Float, y: Float) {
        haptic(confirmHaptic())
        launchBitmap = IconCache.circular(app.packageName, app.icon, dp(64f).toInt())
        launchX = x
        launchY = (y - dp(56f)).coerceAtLeast(dp(72f))
        onLaunchPackage(app.packageName, launchX, launchY)
        startExit(ExitKind.LAUNCH)
    }

    private fun launchFromCloud(pkg: String) {
        val item = cloud.findByPackage(pkg)
        haptic(confirmHaptic())
        if (item != null) {
            launchBitmap = item.bitmap
            launchX = item.cx
            launchY = item.cy
        } else {
            launchX = width / 2f
            launchY = height / 2f
        }
        onLaunchPackage(pkg, launchX, launchY)
        startExit(ExitKind.LAUNCH)
    }

    private fun showNoMatch(text: String, x: Float, y: Float) {
        haptic(rejectHaptic())
        noMatchText = text
        noMatchX = x
        noMatchY = y
        noMatchAt = SystemClock.uptimeMillis()
        startExit(ExitKind.NO_MATCH)
    }

    private fun openCloud(
        binding: GestureBinding,
        allApps: List<InstalledApp>,
        anchorX: Float,
        anchorY: Float,
        isOneStroke: Boolean
    ) {
        cancelPendingEvaluation()
        phase = Phase.CLOUD
        val now = SystemClock.uptimeMillis()
        lastInteractionAt = now
        strokeFadeFrom = now
        haptic(HapticFeedbackConstants.LONG_PRESS)
        cloud.open(binding, allApps, anchorX, anchorY, width, height, now, isOneStroke)
        if (isOneStroke) updateHoveredIcon(anchorX, anchorY)
    }

    private fun updateHoveredIcon(x: Float, y: Float) {
        val hit = cloud.findHit(x, y)?.app?.packageName
        if (hit != cloud.hoveredPackage) {
            cloud.hoveredPackage = hit
            if (hit != null) haptic(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun startExit(kind: ExitKind) {
        if (phase == Phase.EXITING) return
        cancelPendingEvaluation()
        phase = Phase.EXITING
        exitKind = kind
        exitAt = SystemClock.uptimeMillis()
        if (strokeFadeFrom == 0L) strokeFadeFrom = exitAt
        exitDuration = when (kind) {
            ExitKind.DISMISS -> EXIT_DISMISS_MS
            ExitKind.LAUNCH -> EXIT_LAUNCH_MS
            ExitKind.NO_MATCH -> NO_MATCH_HOLD_MS + EXIT_DISMISS_MS
        }
        if (kind != ExitKind.LAUNCH) {
            onExitStarted()
        }
    }

    // ------------------------------------------------------------------ frame

    private fun step() {
        val now = SystemClock.uptimeMillis()
        sparkles.step()

        when (phase) {
            Phase.DRAWING -> {
                if (pendingEvalAt > 0L && now >= pendingEvalAt) {
                    evaluateNow()
                } else if (
                    settings.selectionMode == SelectionMode.ONE_STROKE &&
                    isPointerDown &&
                    GestureRecognizer.computeTotalLength(strokes) >= dp(42f) &&
                    now - dwellStartMs >= settings.dwellMs
                ) {
                    val match = recognizeNow()
                    if (match != null) {
                        handleMatch(match, dwellAnchorX, dwellAnchorY, true)
                    } else {
                        dwellStartMs = now
                    }
                }
            }

            Phase.CLOUD -> {
                cloud.stepScales()
                if (!isPointerDown && now - lastInteractionAt > CLOUD_IDLE_TIMEOUT_MS) {
                    startExit(ExitKind.DISMISS)
                }
            }

            Phase.EXITING -> {
                if (now - exitAt >= exitDuration && !finished) {
                    finished = true
                    post { onFinished() }
                }
            }
        }
    }

    // ------------------------------------------------------------------- draw

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val w = width.toFloat()
        val h = height.toFloat()

        val enter = OverlayMotion.easeOutCubic((now - createdAt) / ENTER_MS)
        val exitT = exitProgress(now)
        val exitFade = 1f - OverlayMotion.easeOutCubic(exitT)
        val bgExitFade = if (phase == Phase.EXITING && exitKind == ExitKind.LAUNCH) {
            1f - OverlayMotion.easeOutCubic(((now - exitAt) / EXIT_LAUNCH_SCRIM_MS).coerceIn(0f, 1f))
        } else {
            exitFade
        }
        val tSec = (now - createdAt) / 1000f

        backdrop.draw(canvas, w, h, enter * bgExitFade, tSec)

        val strokeAlpha = if (strokeFadeFrom > 0L) {
            val fadeMs = when {
                phase == Phase.EXITING && exitKind == ExitKind.NO_MATCH -> 520f
                phase == Phase.EXITING && exitKind == ExitKind.LAUNCH -> 100f
                else -> 240f
            }
            1f - OverlayMotion.easeOutCubic((now - strokeFadeFrom) / fadeMs)
        } else 1f
        val penTip = if (phase == Phase.DRAWING && isPointerDown) currentStroke.lastOrNull() else null
        trail.drawStrokes(
            canvas = canvas,
            strokes = strokes,
            width = width,
            height = height,
            tSec = tSec,
            alpha = (strokeAlpha * exitFade).coerceIn(0f, 1f),
            noMatchTint = phase == Phase.EXITING && exitKind == ExitKind.NO_MATCH,
            penTip = penTip
        )

        if (phase == Phase.DRAWING && pendingEvalAt > 0L) {
            trail.drawCountdownRing(canvas, pendingX, pendingY, now, pendingEvalStart, pendingEvalAt)
        }

        if (phase == Phase.DRAWING && settings.selectionMode == SelectionMode.ONE_STROKE && isPointerDown) {
            if (GestureRecognizer.computeTotalLength(strokes) >= dp(42f)) {
                val progress = min(1f, (now - dwellStartMs).toFloat() / settings.dwellMs.coerceAtLeast(1))
                trail.drawDwellRing(canvas, dwellAnchorX, dwellAnchorY, progress)
            }
        }

        sparkles.draw(canvas, exitFade)

        if (cloud.activeBinding != null && (phase == Phase.CLOUD || (phase == Phase.EXITING && cloud.openAt > 0L))) {
            cloud.drawCloud(
                canvas = canvas,
                now = now,
                exitFade = exitFade,
                isExiting = phase == Phase.EXITING,
                isLaunching = phase == Phase.EXITING && exitKind == ExitKind.LAUNCH,
                launchBitmap = launchBitmap,
                installedAppsMap = installedAppsMap
            )
        }

        if (phase == Phase.EXITING && exitKind == ExitKind.LAUNCH) {
            launchBitmap?.let { bmp ->
                val t = ((now - exitAt) / 160f).coerceIn(0f, 1f)
                val eased = OverlayMotion.easeOutCubic(t)
                val s = 1f + 0.25f * eased
                val r = bmp.width / 2f * s
                iconHaloPaint.color = Color.WHITE
                iconHaloPaint.alpha = (64 * (1f - eased)).toInt()
                canvas.drawCircle(launchX, launchY, r * 1.18f, iconHaloPaint)
                iconPaint.alpha = (235 * (1f - eased)).toInt()
                tmpRect.set(launchX - r, launchY - r, launchX + r, launchY + r)
                canvas.drawBitmap(bmp, null, tmpRect, iconPaint)
                iconPaint.alpha = 255
            }
        }

        if (phase == Phase.EXITING && exitKind == ExitKind.NO_MATCH) {
            cloud.drawNoMatch(
                canvas = canvas,
                text = noMatchText,
                anchorX = noMatchX,
                anchorY = noMatchY,
                viewWidth = width,
                elapsed = (now - noMatchAt).toFloat(),
                holdMs = NO_MATCH_HOLD_MS,
                dismissMs = EXIT_DISMISS_MS
            )
        }
    }

    private fun exitProgress(now: Long): Float {
        if (phase != Phase.EXITING) return 0f
        val elapsed = (now - exitAt).toFloat()
        return when (exitKind) {
            ExitKind.NO_MATCH -> ((elapsed - NO_MATCH_HOLD_MS) / EXIT_DISMISS_MS).coerceIn(0f, 1f)
            ExitKind.LAUNCH -> (elapsed / EXIT_LAUNCH_MS).coerceIn(0f, 1f)
            ExitKind.DISMISS -> (elapsed / EXIT_DISMISS_MS).coerceIn(0f, 1f)
        }
    }

    // ---------------------------------------------------------------- haptics

    private fun confirmHaptic(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.LONG_PRESS

    private fun rejectHaptic(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
        else HapticFeedbackConstants.LONG_PRESS

    private fun haptic(flag: Int) {
        if (settings.haptics) performHapticFeedback(flag)
    }
}
