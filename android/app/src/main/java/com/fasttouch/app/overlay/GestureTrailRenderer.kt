package com.fasttouch.app.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.fasttouch.app.engine.Point
import kotlin.math.hypot
import kotlin.math.min

/** Renders the luminous multi-layer gesture trail, rotating shimmer, pen tip, and delay/dwell rings. */
internal class GestureTrailRenderer(private val density: Float) {
    private fun dp(v: Float): Float = v * density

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
    private val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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

    private var strokeShader: LinearGradient? = null
    private var glowShader: LinearGradient? = null
    private val shaderMatrix = Matrix()
    private val splinePath = Path()

    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val diag = hypot(w.toFloat(), h.toFloat()) * 0.5f
        strokeShader = LinearGradient(
            -diag, 0f, diag, 0f,
            OverlayMotion.GOOGLE_COLORS, null, Shader.TileMode.MIRROR
        )
        glowShader = LinearGradient(
            -diag, 0f, diag, 0f,
            OverlayMotion.GOOGLE_COLORS.map { (it and 0x00FFFFFF) or 0x77000000 }.toIntArray(),
            null, Shader.TileMode.MIRROR
        )
    }

    fun drawStrokes(
        canvas: Canvas,
        strokes: List<List<Point>>,
        width: Int,
        height: Int,
        tSec: Float,
        alpha: Float,
        noMatchTint: Boolean,
        penTip: Point?
    ) {
        if (strokes.isEmpty() || alpha <= 0.01f) return

        // Slowly rotating gradient, like the Gemini / Circle-to-Search shimmer.
        shaderMatrix.reset()
        shaderMatrix.setRotate(tSec * 40f)
        shaderMatrix.postTranslate(width / 2f, height / 2f)
        strokeShader?.setLocalMatrix(shaderMatrix)
        glowShader?.setLocalMatrix(shaderMatrix)
        glowStrokePaint.shader = glowShader
        midStrokePaint.shader = strokeShader

        glowStrokePaint.alpha = (200 * alpha).toInt()
        midStrokePaint.alpha = (255 * alpha).toInt()
        coreStrokePaint.color = if (noMatchTint) 0xFFFFB4AB.toInt() else Color.WHITE
        coreStrokePaint.alpha = (255 * alpha).toInt()

        for (stroke in strokes) {
            if (stroke.size < 2) continue
            buildSplinePath(stroke)
            canvas.drawPath(splinePath, glowStrokePaint)
            canvas.drawPath(splinePath, midStrokePaint)
            canvas.drawPath(splinePath, coreStrokePaint)
        }

        if (penTip != null) {
            tipPaint.color = Color.WHITE
            tipPaint.alpha = 70
            canvas.drawCircle(penTip.x, penTip.y, dp(11f), tipPaint)
            tipPaint.alpha = 255
            canvas.drawCircle(penTip.x, penTip.y, dp(4f), tipPaint)
        }
    }

    fun drawCountdownRing(canvas: Canvas, cx: Float, cy: Float, now: Long, startMs: Long, endMs: Long) {
        val total = (endMs - startMs).coerceAtLeast(1L).toFloat()
        if (total < 140f) return
        val progress = ((now - startMs) / total).coerceIn(0f, 1f)
        val r = dp(16f)
        val appear = OverlayMotion.easeOutCubic(min(1f, (now - startMs) / 120f))
        ringTrackPaint.alpha = (60 * appear).toInt()
        ringPaint.alpha = (255 * appear).toInt()
        canvas.drawCircle(cx, cy, r, ringTrackPaint)
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 360f * progress, false, ringPaint)
    }

    fun drawDwellRing(canvas: Canvas, cx: Float, cy: Float, progress: Float) {
        if (progress <= 0.12f) return
        val r = dp(24f)
        ringPaint.alpha = 255
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 360f * progress, false, ringPaint)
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
}
