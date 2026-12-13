package com.fasttouch.app.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Manages layout, hit-testing, hover/press springs, and rendering for the smart folder pill and no-match pill. */
internal class FolderCloudController(private val density: Float) {
    companion object {
        private const val ICON_STAGGER_MS = 38L
        private const val MAX_CLOUD_APPS = 8
    }

    class CloudIconItem(
        val app: InstalledApp,
        val bitmap: Bitmap,
        val cx: Float,
        val cy: Float,
        val radius: Float,
        var scale: Float = 1f
    )

    private fun dp(v: Float): Float = v * density

    var activeBinding: GestureBinding? = null
        private set
    var openAt: Long = 0L
        private set
    var hoveredPackage: String? = null
    var pressedPackage: String? = null
    var oneStrokeActive: Boolean = false

    private var cloudRect = RectF()
    private var cloudCornerRadius = 0f
    private var cloudPivotX = 0f
    private var cloudPivotY = 0f
    private var cloudBelowAnchor = false
    private var items = listOf<CloudIconItem>()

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
    private val tmpRect = RectF()

    fun open(
        binding: GestureBinding,
        allApps: List<InstalledApp>,
        anchorX: Float,
        anchorY: Float,
        viewWidth: Int,
        viewHeight: Int,
        now: Long,
        isOneStroke: Boolean
    ) {
        activeBinding = binding
        openAt = now
        hoveredPackage = null
        pressedPackage = null
        oneStrokeActive = isOneStroke

        val apps = allApps.take(MAX_CLOUD_APPS)
        val w = viewWidth.toFloat().coerceAtLeast(1f)
        val h = viewHeight.toFloat().coerceAtLeast(1f)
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
        items = apps.mapIndexed { idx, app ->
            val col = idx % cols
            val row = idx / cols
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
    }

    fun findHit(x: Float, y: Float): CloudIconItem? {
        val maxDist = dp(38f)
        var best: CloudIconItem? = null
        var bestD = Float.MAX_VALUE
        for (item in items) {
            val d = hypot(x - item.cx, y - item.cy)
            if (d <= maxDist && d < bestD) {
                bestD = d
                best = item
            }
        }
        return best
    }

    fun findByPackage(pkg: String): CloudIconItem? =
        items.firstOrNull { it.app.packageName == pkg }

    fun containsExpanded(x: Float, y: Float): Boolean {
        tmpRect.set(cloudRect)
        tmpRect.inset(-dp(12f), -dp(48f))
        return tmpRect.contains(x, y)
    }

    fun stepScales() {
        for (item in items) {
            val pkg = item.app.packageName
            val target = when (pkg) {
                pressedPackage -> 0.86f
                hoveredPackage -> 1.22f
                else -> if (hoveredPackage != null) 0.94f else 1f
            }
            item.scale += (target - item.scale) * 0.32f
        }
    }

    fun drawCloud(
        canvas: Canvas,
        now: Long,
        exitFade: Float,
        isExiting: Boolean,
        isLaunching: Boolean,
        launchBitmap: Bitmap?,
        installedAppsMap: Map<String, InstalledApp>
    ) {
        val binding = activeBinding ?: return
        val openSec = (now - openAt) / 1000f
        val pillSpring = OverlayMotion.spring(openSec, zeta = 0.68f, omega = 17f)
        val exitScale = if (isExiting) 1f - 0.08f * (1f - exitFade) else 1f
        val scale = (0.35f + 0.65f * pillSpring) * exitScale
        val alpha = (OverlayMotion.easeOutCubic(openSec / 0.14f) * exitFade).coerceIn(0f, 1f)
        if (alpha <= 0.01f) return

        canvas.save()
        canvas.scale(scale, scale, cloudPivotX, cloudPivotY)

        cloudBgPaint.color = 0xFF1E1F24.toInt()
        cloudBgPaint.alpha = (250 * alpha).toInt()
        cloudBgPaint.setShadowLayer(dp(24f), 0f, dp(10f), Color.argb((150 * alpha).toInt(), 0, 0, 0))
        canvas.drawRoundRect(cloudRect, cloudCornerRadius, cloudCornerRadius, cloudBgPaint)
        cloudBorderPaint.color = Color.argb((34 * alpha).toInt(), 255, 255, 255)
        canvas.drawRoundRect(cloudRect, cloudCornerRadius, cloudCornerRadius, cloudBorderPaint)

        items.forEachIndexed { idx, item ->
            val local = openSec - (idx * ICON_STAGGER_MS) / 1000f - 0.04f
            val pop = OverlayMotion.spring(local, zeta = 0.55f, omega = 19f).coerceAtLeast(0f)
            if (pop <= 0.001f) return@forEachIndexed
            val isLaunched = isLaunching && item.bitmap === launchBitmap
            val r = item.radius * pop * item.scale
            if (item.app.packageName == hoveredPackage) {
                iconHaloPaint.color = binding.accentColor.toInt()
                iconHaloPaint.alpha = (70 * alpha).toInt()
                canvas.drawCircle(item.cx, item.cy, r + dp(7f), iconHaloPaint)
            }
            if (isLaunched) return@forEachIndexed
            iconPaint.alpha = (255 * alpha * min(1f, pop)).toInt().coerceIn(0, 255)
            tmpRect.set(item.cx - r, item.cy - r, item.cx + r, item.cy + r)
            canvas.drawBitmap(item.bitmap, null, tmpRect, iconPaint)
        }
        iconPaint.alpha = 255
        canvas.restore()

        val label = hoveredPackage?.let { installedAppsMap[it]?.label } ?: binding.name
        val chipAppear = OverlayMotion.easeOutCubic((openSec - 0.08f) / 0.22f) * exitFade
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

    fun drawNoMatch(
        canvas: Canvas,
        text: String,
        anchorX: Float,
        anchorY: Float,
        viewWidth: Int,
        elapsed: Float,
        holdMs: Long,
        dismissMs: Long
    ) {
        val appear = OverlayMotion.spring(elapsed / 1000f, zeta = 0.6f, omega = 18f)
        val fade = 1f - OverlayMotion.easeOutCubic(((elapsed - holdMs) / dismissMs).coerceIn(0f, 1f))
        val shakeT = (elapsed / 380f).coerceIn(0f, 1f)
        val shake = sin(shakeT * Math.PI.toFloat() * 6f) * dp(7f) * (1f - shakeT)

        val textW = chipTextPaint.measureText(text)
        val chipH = dp(40f)
        val chipW = textW + dp(48f)
        val cx = anchorX.coerceIn(chipW / 2f + dp(16f), viewWidth - chipW / 2f - dp(16f)) + shake
        val cy = (anchorY - dp(70f)).coerceAtLeast(dp(110f))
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
}
