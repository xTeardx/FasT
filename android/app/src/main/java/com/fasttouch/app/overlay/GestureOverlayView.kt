package com.fasttouch.app.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Full-screen overlay that renders the luminous gesture trail, recognizes the shape and
 * then either launches the bound app directly or blooms an expressive pill "folder" cloud.
 *
 * All motion runs on a single vsync-driven frame loop with spring physics.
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

    private data class Sparkle(
        var x: Float,
        var y: Float,
        val vx: Float,
        val vy: Float,
        var life: Int,
        val maxLife: Int,
        val size: Float,
        val color: Int
    )

    private class CloudIconItem(
        val app: InstalledApp,
        val bitmap: Bitmap,
        val cx: Float,
        val cy: Float,
        val radius: Float,
        var scale: Float = 1f
    )

    companion object {
        private const val ENTER_MS = 200f
        private const val EXIT_DISMISS_MS = 200L
        private const val EXIT_LAUNCH_MS = 200L
        private const val EXIT_LAUNCH_SCRIM_MS = 155f
        private const val NO_MATCH_HOLD_MS = 620L
        private const val CLOUD_IDLE_TIMEOUT_MS = 7000L
        private const val ICON_STAGGER_MS = 38L
        private const val MAX_CLOUD_APPS = 8

        private val GOOGLE_COLORS = intArrayOf(
            0xFF4285F4.toInt(),
            0xFFEA4335.toInt(),
            0xFFFBBC05.toInt(),
            0xFF34A853.toInt(),
            0xFF4285F4.toInt()
        )

        /** Critically-under-damped spring step response (≈8% overshoot, settles in ~0.45s). */
        fun spring(tSec: Float, zeta: Float = 0.62f, omega: Float = 15f): Float {
            if (tSec <= 0f) return 0f
            val wd = omega * sqrt(1f - zeta * zeta)
            val e = exp(-zeta * omega * tSec)
            return 1f - e * (cos(wd * tSec) + (zeta * omega / wd) * sin(wd * tSec))
        }

        fun easeOutCubic(t: Float): Float {
            val c = t.coerceIn(0f, 1f)
            val inv = 1f - c
            return 1f - inv * inv * inv
        }
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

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

    private val sparkles = mutableListOf<Sparkle>()

    // ---- Cloud state
    private var activeBinding: GestureBinding? = null
    private var cloudRect = RectF()
    private var cloudCornerRadius = 0f
    private var cloudPivotX = 0f
    private var cloudPivotY = 0f
    private var cloudBelowAnchor = false
    private var cloudItems = listOf<CloudIconItem>()
    private var cloudOpenAt = 0L
    private var lastInteractionAt = 0L
    private var hoveredPackage: String? = null
    private var pressedPackage: String? = null
    private var oneStrokeActive = false

    // ---- Exit state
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

    // ---- Paints
    private val scrimPaint = Paint()
    private val auroraPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var auroraBitmap: Bitmap? = null
    private val fullRect = RectF()

    private val glowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(14f)
    }
    private val midStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(6.5f)
    }
    private val coreStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
        strokeWidth = dp(3.2f)
    }
    private var strokeShader: LinearGradient? = null
    private var glowShader: LinearGradient? = null
    private val shaderMatrix = Matrix()

    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3.5f)
        color = Color.argb(60, 255, 255, 255)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(3.5f)
        color = 0xFF8AB4F8.toInt()
    }

    private val cloudBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cloudBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF1F3F4.toInt()
        textSize = dp(13f)
        textAlign = Paint.Align.LEFT
        isFakeBoldText = true
    }
    private val chipDotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val splinePath = Path()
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
        // Hardware layer friendly: everything we draw (incl. shadow layers) is GPU-supported on API 28+.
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
        auroraBitmap?.recycle()
        auroraBitmap = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val fw = w.toFloat()
        val fh = h.toFloat()
        fullRect.set(0f, 0f, fw, fh)

        // Pre-render the 4-corner aurora into a small downscaled bitmap once instead of 4 full-screen RadialGradients per frame.
        auroraBitmap?.recycle()
        val aw = max(1, w / 6)
        val ah = max(1, h / 6)
        val bmp = Bitmap.createBitmap(aw, ah, Bitmap.Config.ARGB_8888)
        val ac = Canvas(bmp)
        val gp = Paint(Paint.ANTI_ALIAS_FLAG)
        val faw = aw.toFloat()
        val fah = ah.toFloat()
        val specs = arrayOf(
            floatArrayOf(faw * 0.08f, fah * 0.12f, faw * 0.75f) to 0x66EA4335,
            floatArrayOf(faw * 0.94f, fah * 0.16f, faw * 0.70f) to 0x5534A853,
            floatArrayOf(faw * 0.92f, fah * 0.86f, faw * 0.80f) to 0x55FBBC05,
            floatArrayOf(faw * 0.12f, fah * 0.88f, faw * 0.85f) to 0x664285F4
        )
        for ((c, color) in specs) {
            gp.shader = RadialGradient(
                c[0], c[1], c[2],
                intArrayOf(color, Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
            ac.drawCircle(c[0], c[1], c[2], gp)
        }
        auroraBitmap = bmp

        val diag = hypot(fw, fh) * 0.5f
        strokeShader = LinearGradient(
            -diag, 0f, diag, 0f,
            GOOGLE_COLORS, null, Shader.TileMode.MIRROR
        )
        glowShader = LinearGradient(
            -diag, 0f, diag, 0f,
            GOOGLE_COLORS.map { (it and 0x00FFFFFF) or 0x77000000 }.toIntArray(),
            null, Shader.TileMode.MIRROR
        )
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
        spawnSparkles(sx, sy, 3)
        invalidate()
    }

    fun handleForwardedTouch(event: MotionEvent): Boolean = onTouchEvent(event)

    /** Called by the service when the user leaves (home / app switch) to fade away cleanly. */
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
                if (phase == Phase.CLOUD && !oneStrokeActive) {
                    lastInteractionAt = now
                    val hit = findHitIcon(x, y)
                    if (hit != null) {
                        pressedPackage = hit.app.packageName
                        haptic(HapticFeedbackConstants.VIRTUAL_KEY)
                    } else if (!expandedCloudRect().contains(x, y)) {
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
                spawnSparkles(x, y, 3)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (phase == Phase.CLOUD) {
                    lastInteractionAt = now
                    if (oneStrokeActive && isPointerDown) {
                        updateHoveredIcon(x, y)
                    } else if (pressedPackage != null) {
                        val hit = findHitIcon(x, y)?.app?.packageName
                        if (hit != pressedPackage) pressedPackage = null
                    }
                    return true
                }
                if (!isPointerDown || phase != Phase.DRAWING) return true

                // Process batched historical samples for a silky trail on 120 Hz panels.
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
                    if (oneStrokeActive) {
                        val pkg = hoveredPackage
                        if (pkg != null && event.actionMasked == MotionEvent.ACTION_UP) {
                            launchFromCloud(pkg)
                        } else {
                            // Release on nothing: keep the folder open in tap mode.
                            oneStrokeActive = false
                            hoveredPackage = null
                        }
                    } else {
                        val pkg = pressedPackage
                        pressedPackage = null
                        if (pkg != null && event.actionMasked == MotionEvent.ACTION_UP &&
                            findHitIcon(x, y)?.app?.packageName == pkg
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
            if (Random.nextFloat() < 0.55f) spawnSparkles(sx, sy, 1)
        }
        if (hypot(sx - dwellAnchorX, sy - dwellAnchorY) > dp(11f)) {
            dwellAnchorX = sx
            dwellAnchorY = sy
            dwellStartMs = now
        }
    }

    private fun expandedCloudRect(): RectF {
        tmpRect.set(cloudRect)
        tmpRect.inset(-dp(12f), -dp(48f))
        return tmpRect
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
        val item = cloudItems.firstOrNull { it.app.packageName == pkg }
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
        oneStrokeActive = isOneStroke
        activeBinding = binding
        hoveredPackage = null
        pressedPackage = null
        val now = SystemClock.uptimeMillis()
        cloudOpenAt = now
        lastInteractionAt = now
        strokeFadeFrom = now
        haptic(HapticFeedbackConstants.LONG_PRESS)

        val apps = allApps.take(MAX_CLOUD_APPS)
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val edgePad = dp(14f)

        val isSingleRow = apps.size <= 4
        val cols = if (isSingleRow) apps.size else 4
        val rows = (apps.size + cols - 1) / cols

        val iconSize = dp(50f)
        val gap = dp(12f)
        val padH = dp(12f)
        val padV = dp(12f)

        val pillW = min(w - edgePad * 2f, cols * iconSize + (cols - 1) * gap + padH * 2f)
        val pillH = rows * iconSize + (rows - 1) * gap + padV * 2f
        cloudCornerRadius = if (isSingleRow) pillH / 2f else dp(32f)

        val left = max(edgePad, min(w - pillW - edgePad, anchorX - pillW / 2f))
        val aboveTop = anchorY - pillH - dp(28f)
        val minTop = dp(96f)
        cloudBelowAnchor = aboveTop < minTop
        val top = if (cloudBelowAnchor) {
            min(h - pillH - dp(40f), anchorY + dp(40f))
        } else {
            aboveTop
        }
        cloudRect = RectF(left, top, left + pillW, top + pillH)
        cloudPivotX = anchorX.coerceIn(cloudRect.left + cloudCornerRadius, cloudRect.right - cloudCornerRadius)
        cloudPivotY = if (cloudBelowAnchor) cloudRect.top else cloudRect.bottom

        val iconPx = iconSize.toInt()
        cloudItems = apps.mapIndexed { idx, app ->
            val col = idx % cols
            val row = idx / cols
            // Center a partially filled last row.
            val inRow = if (row == rows - 1) apps.size - row * cols else cols
            val rowWidth = inRow * iconSize + (inRow - 1) * gap
            val rowStart = cloudRect.left + (pillW - rowWidth) / 2f
            CloudIconItem(
                app = app,
                bitmap = IconCache.circular(app.packageName, app.icon, iconPx),
                cx = rowStart + iconSize / 2f + col * (iconSize + gap),
                cy = top + padV + iconSize / 2f + row * (iconSize + gap),
                radius = iconSize / 2f,
                scale = 1f
            )
        }
        if (isOneStroke) updateHoveredIcon(anchorX, anchorY)
    }

    private fun findHitIcon(x: Float, y: Float): CloudIconItem? {
        val maxDist = dp(38f)
        var best: CloudIconItem? = null
        var bestD = Float.MAX_VALUE
        for (item in cloudItems) {
            val d = hypot(x - item.cx, y - item.cy)
            if (d <= maxDist && d < bestD) {
                bestD = d
                best = item
            }
        }
        return best
    }

    private fun updateHoveredIcon(x: Float, y: Float) {
        val hit = findHitIcon(x, y)?.app?.packageName
        if (hit != hoveredPackage) {
            hoveredPackage = hit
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

        val iter = sparkles.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            s.x += s.vx
            s.y += s.vy
            s.life++
            if (s.life >= s.maxLife) iter.remove()
        }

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
                for (item in cloudItems) {
                    val pkg = item.app.packageName
                    val target = when (pkg) {
                        pressedPackage -> 0.86f
                        hoveredPackage -> 1.22f
                        else -> if (hoveredPackage != null) 0.94f else 1f
                    }
                    item.scale += (target - item.scale) * 0.32f
                }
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

    private fun spawnSparkles(x: Float, y: Float, count: Int) {
        repeat(count) {
            val angle = Random.nextDouble(0.0, Math.PI * 2)
            val speed = dp(0.3f + Random.nextFloat() * 1.2f)
            sparkles.add(
                Sparkle(
                    x = x,
                    y = y,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    life = 0,
                    maxLife = 18 + Random.nextInt(14),
                    size = dp(1.4f + Random.nextFloat() * 2.2f),
                    color = GOOGLE_COLORS[Random.nextInt(4)]
                )
            )
        }
        if (sparkles.size > 90) {
            repeat(sparkles.size - 90) { sparkles.removeAt(0) }
        }
    }

    // ------------------------------------------------------------------- draw

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val w = width.toFloat()
        val h = height.toFloat()

        val enter = easeOutCubic((now - createdAt) / ENTER_MS)
        val exitT = exitProgress(now)
        val exitFade = 1f - easeOutCubic(exitT)
        val bgExitFade = if (phase == Phase.EXITING && exitKind == ExitKind.LAUNCH) {
            1f - easeOutCubic(((now - exitAt) / EXIT_LAUNCH_SCRIM_MS).coerceIn(0f, 1f))
        } else {
            exitFade
        }
        val global = enter * bgExitFade

        // 1. Scrim + breathing Circle-to-Search aurora
        scrimPaint.color = Color.argb((150 * global).toInt(), 6, 8, 12)
        canvas.drawRect(0f, 0f, w, h, scrimPaint)
        val tSec = (now - createdAt) / 1000f
        auroraBitmap?.let { bmp ->
            val breathe = 0.84f + 0.16f * sin(tSec * 2.1f)
            auroraPaint.alpha = (255 * global * breathe).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bmp, null, fullRect, auroraPaint)
        }

        // 2. Luminous stroke
        drawStrokes(canvas, now, tSec, exitFade)

        // 3. Countdown ring while waiting for the recognition delay
        if (phase == Phase.DRAWING && pendingEvalAt > 0L) {
            val total = (pendingEvalAt - pendingEvalStart).coerceAtLeast(1L).toFloat()
            val p = ((now - pendingEvalStart) / total).coerceIn(0f, 1f)
            if (total >= 140f) {
                val r = dp(16f)
                val appear = easeOutCubic(min(1f, (now - pendingEvalStart) / 120f))
                ringTrackPaint.alpha = (60 * appear).toInt()
                ringPaint.alpha = (255 * appear).toInt()
                canvas.drawCircle(pendingX, pendingY, r, ringTrackPaint)
                canvas.drawArc(
                    pendingX - r, pendingY - r, pendingX + r, pendingY + r,
                    -90f, 360f * p, false, ringPaint
                )
            }
        }

        // 4. Dwell ring (one-stroke mode)
        if (phase == Phase.DRAWING && settings.selectionMode == SelectionMode.ONE_STROKE && isPointerDown) {
            if (GestureRecognizer.computeTotalLength(strokes) >= dp(42f)) {
                val progress = min(1f, (now - dwellStartMs).toFloat() / settings.dwellMs.coerceAtLeast(1))
                if (progress > 0.12f) {
                    val r = dp(24f)
                    ringPaint.alpha = 255
                    canvas.drawArc(
                        dwellAnchorX - r, dwellAnchorY - r, dwellAnchorX + r, dwellAnchorY + r,
                        -90f, 360f * progress, false, ringPaint
                    )
                }
            }
        }

        // 5. Sparkles
        for (s in sparkles) {
            val lifeT = s.life.toFloat() / s.maxLife
            sparklePaint.color = s.color
            sparklePaint.alpha = ((1f - lifeT) * 230 * exitFade).toInt().coerceIn(0, 255)
            canvas.drawCircle(s.x, s.y, s.size * (1f - lifeT * 0.7f), sparklePaint)
        }

        // 6. Folder cloud
        if (activeBinding != null && (phase == Phase.CLOUD || (phase == Phase.EXITING && cloudOpenAt > 0L))) {
            drawCloud(canvas, now, exitFade)
        }

        // 7. Launch bloom
        if (phase == Phase.EXITING && exitKind == ExitKind.LAUNCH) {
            launchBitmap?.let { bmp ->
                val t = ((now - exitAt) / 160f).coerceIn(0f, 1f)
                val eased = easeOutCubic(t)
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

        // 8. "Not recognized" pill with a gentle shake
        if (phase == Phase.EXITING && exitKind == ExitKind.NO_MATCH) {
            drawNoMatch(canvas, now)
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

    private fun drawStrokes(canvas: Canvas, now: Long, tSec: Float, exitFade: Float) {
        if (strokes.isEmpty()) return
        val strokeAlpha = if (strokeFadeFrom > 0L) {
            val fadeMs = when {
                phase == Phase.EXITING && exitKind == ExitKind.NO_MATCH -> 520f
                phase == Phase.EXITING && exitKind == ExitKind.LAUNCH -> 100f
                else -> 240f
            }
            1f - easeOutCubic((now - strokeFadeFrom) / fadeMs)
        } else 1f
        val a = (strokeAlpha * exitFade).coerceIn(0f, 1f)
        if (a <= 0.01f) return

        // Slowly rotating gradient, like the Gemini / Circle-to-Search shimmer.
        shaderMatrix.reset()
        shaderMatrix.setRotate(tSec * 40f)
        shaderMatrix.postTranslate(width / 2f, height / 2f)
        strokeShader?.setLocalMatrix(shaderMatrix)
        glowShader?.setLocalMatrix(shaderMatrix)
        glowStrokePaint.shader = glowShader
        midStrokePaint.shader = strokeShader

        val noMatchTint = phase == Phase.EXITING && exitKind == ExitKind.NO_MATCH
        glowStrokePaint.alpha = (200 * a).toInt()
        midStrokePaint.alpha = (255 * a).toInt()
        coreStrokePaint.color = if (noMatchTint) 0xFFFFB4AB.toInt() else Color.WHITE
        coreStrokePaint.alpha = (255 * a).toInt()

        for (stroke in strokes) {
            if (stroke.size < 2) continue
            buildSplinePath(stroke)
            canvas.drawPath(splinePath, glowStrokePaint)
            canvas.drawPath(splinePath, midStrokePaint)
            canvas.drawPath(splinePath, coreStrokePaint)
        }

        // Bright pen tip
        if (phase == Phase.DRAWING && isPointerDown) {
            val tip = currentStroke.lastOrNull()
            if (tip != null) {
                iconHaloPaint.color = Color.WHITE
                iconHaloPaint.alpha = 70
                canvas.drawCircle(tip.x, tip.y, dp(11f), iconHaloPaint)
                iconHaloPaint.alpha = 255
                canvas.drawCircle(tip.x, tip.y, dp(4f), iconHaloPaint)
            }
        }
    }

    private fun drawCloud(canvas: Canvas, now: Long, exitFade: Float) {
        val binding = activeBinding ?: return
        val openSec = (now - cloudOpenAt) / 1000f
        val launching = phase == Phase.EXITING && exitKind == ExitKind.LAUNCH
        val pillSpring = spring(openSec, zeta = 0.68f, omega = 17f)
        val exitScale = if (phase == Phase.EXITING) 1f - 0.08f * (1f - exitFade) else 1f
        val scale = (0.35f + 0.65f * pillSpring) * exitScale
        val alpha = (easeOutCubic(openSec / 0.14f) * exitFade).coerceIn(0f, 1f)
        if (alpha <= 0.01f) return

        canvas.save()
        canvas.scale(scale, scale, cloudPivotX, cloudPivotY)

        // Matte tonal surface with soft ambient shadow
        cloudBgPaint.color = 0xFF1E1F24.toInt()
        cloudBgPaint.alpha = (250 * alpha).toInt()
        cloudBgPaint.setShadowLayer(dp(24f), 0f, dp(10f), Color.argb((150 * alpha).toInt(), 0, 0, 0))
        canvas.drawRoundRect(cloudRect, cloudCornerRadius, cloudCornerRadius, cloudBgPaint)
        cloudBorderPaint.color = Color.argb((34 * alpha).toInt(), 255, 255, 255)
        canvas.drawRoundRect(cloudRect, cloudCornerRadius, cloudCornerRadius, cloudBorderPaint)

        // Icons pop in with a staggered spring
        cloudItems.forEachIndexed { idx, item ->
            val local = openSec - (idx * ICON_STAGGER_MS) / 1000f - 0.04f
            val pop = spring(local, zeta = 0.55f, omega = 19f).coerceAtLeast(0f)
            if (pop <= 0.001f) return@forEachIndexed
            val isLaunched = launching && item.bitmap === launchBitmap
            val r = item.radius * pop * item.scale
            if (item.app.packageName == hoveredPackage) {
                iconHaloPaint.color = binding.accentColor.toInt()
                iconHaloPaint.alpha = (70 * alpha).toInt()
                canvas.drawCircle(item.cx, item.cy, r + dp(7f), iconHaloPaint)
            }
            if (isLaunched) return@forEachIndexed // drawn by the bloom on top
            iconPaint.alpha = (255 * alpha * min(1f, pop)).toInt().coerceIn(0, 255)
            tmpRect.set(item.cx - r, item.cy - r, item.cx + r, item.cy + r)
            canvas.drawBitmap(item.bitmap, null, tmpRect, iconPaint)
        }
        iconPaint.alpha = 255
        canvas.restore()

        // Header chip: folder name, or hovered app name in one-stroke mode
        val label = hoveredPackage?.let { installedAppsMap[it]?.label } ?: binding.name
        val chipAppear = easeOutCubic((openSec - 0.08f) / 0.22f) * exitFade
        if (chipAppear > 0.01f) {
            val textW = chipTextPaint.measureText(label)
            val dotR = dp(4f)
            val chipH = dp(30f)
            val chipW = textW + dp(16f) + dotR * 2 + dp(10f) + dp(4f)
            val cx = cloudRect.centerX()
            val slide = (1f - chipAppear) * dp(8f)
            val chipTop = if (cloudBelowAnchor) {
                cloudRect.bottom + dp(10f) - slide
            } else {
                cloudRect.top - dp(10f) - chipH + slide
            }
            tmpRect.set(cx - chipW / 2f, chipTop, cx + chipW / 2f, chipTop + chipH)
            chipBgPaint.color = 0xFF2B2D33.toInt()
            chipBgPaint.alpha = (245 * chipAppear).toInt()
            canvas.drawRoundRect(tmpRect, chipH / 2f, chipH / 2f, chipBgPaint)
            chipDotPaint.color = binding.accentColor.toInt()
            chipDotPaint.alpha = (255 * chipAppear).toInt()
            val dotX = tmpRect.left + dp(12f) + dotR
            canvas.drawCircle(dotX, tmpRect.centerY(), dotR, chipDotPaint)
            chipTextPaint.alpha = (255 * chipAppear).toInt()
            val baseline = tmpRect.centerY() - (chipTextPaint.descent() + chipTextPaint.ascent()) / 2f
            canvas.drawText(label, dotX + dotR + dp(8f), baseline, chipTextPaint)
        }
    }

    private fun drawNoMatch(canvas: Canvas, now: Long) {
        val elapsed = (now - noMatchAt).toFloat()
        val appear = spring(elapsed / 1000f, zeta = 0.6f, omega = 18f)
        val fade = 1f - easeOutCubic(((elapsed - NO_MATCH_HOLD_MS) / EXIT_DISMISS_MS).coerceIn(0f, 1f))
        val shakeT = (elapsed / 380f).coerceIn(0f, 1f)
        val shake = sin(shakeT * Math.PI.toFloat() * 6f) * dp(7f) * (1f - shakeT)

        val text = noMatchText
        val textW = chipTextPaint.measureText(text)
        val chipH = dp(40f)
        val chipW = textW + dp(48f)
        val cx = noMatchX.coerceIn(chipW / 2f + dp(16f), width - chipW / 2f - dp(16f)) + shake
        val cy = (noMatchY - dp(70f)).coerceAtLeast(dp(110f))
        val s = 0.6f + 0.4f * appear

        canvas.save()
        canvas.scale(s, s, cx, cy)
        tmpRect.set(cx - chipW / 2f, cy - chipH / 2f, cx + chipW / 2f, cy + chipH / 2f)
        chipBgPaint.color = 0xFF3B1E1E.toInt()
        chipBgPaint.alpha = (245 * fade).toInt()
        canvas.drawRoundRect(tmpRect, chipH / 2f, chipH / 2f, chipBgPaint)
        chipDotPaint.color = 0xFFFFB4AB.toInt()
        chipDotPaint.alpha = (255 * fade).toInt()
        canvas.drawCircle(tmpRect.left + dp(18f), cy, dp(4f), chipDotPaint)
        chipTextPaint.alpha = (255 * fade).toInt()
        val baseline = cy - (chipTextPaint.descent() + chipTextPaint.ascent()) / 2f
        canvas.drawText(text, tmpRect.left + dp(30f), baseline, chipTextPaint)
        canvas.restore()
    }

    private fun buildSplinePath(stroke: List<Point>) {
        splinePath.reset()
        splinePath.moveTo(stroke[0].x, stroke[0].y)
        if (stroke.size == 2) {
            splinePath.lineTo(stroke[1].x, stroke[1].y)
            return
        }
        for (i in 1 until stroke.size - 1) {
            val midX = (stroke[i].x + stroke[i + 1].x) / 2f
            val midY = (stroke[i].y + stroke[i + 1].y) / 2f
            splinePath.quadTo(stroke[i].x, stroke[i].y, midX, midY)
        }
        val last = stroke.last()
        splinePath.lineTo(last.x, last.y)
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
