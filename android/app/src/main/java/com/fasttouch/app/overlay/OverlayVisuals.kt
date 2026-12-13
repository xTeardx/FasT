package com.fasttouch.app.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Shared motion curves and brand palette for the full-screen gesture overlay. */
internal object OverlayMotion {
    val GOOGLE_COLORS = intArrayOf(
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

/** Pre-rendered downscaled Circle-to-Search aurora + dark scrim backdrop. */
internal class AuroraBackdrop {
    private val scrimPaint = Paint()
    private val auroraPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fullRect = RectF()
    private var bitmap: Bitmap? = null

    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        fullRect.set(0f, 0f, w.toFloat(), h.toFloat())
        recycle()

        // Pre-render the 4-corner aurora into a small downscaled bitmap once instead of 4 full-screen RadialGradients per frame.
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
        bitmap = bmp
    }

    fun draw(canvas: Canvas, w: Float, h: Float, globalAlpha: Float, tSec: Float) {
        scrimPaint.color = Color.argb((150 * globalAlpha).toInt(), 6, 8, 12)
        canvas.drawRect(0f, 0f, w, h, scrimPaint)
        bitmap?.let { bmp ->
            val breathe = 0.84f + 0.16f * sin(tSec * 2.1f)
            auroraPaint.alpha = (255 * globalAlpha * breathe).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bmp, null, fullRect, auroraPaint)
        }
    }

    fun recycle() {
        bitmap?.recycle()
        bitmap = null
    }
}

/** Lightweight particle system for trailing sparkles along the gesture stroke. */
internal class SparkleSystem(private val density: Float) {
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

    private val sparkles = mutableListOf<Sparkle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun dp(v: Float): Float = v * density

    fun spawn(x: Float, y: Float, count: Int) {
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
                    color = OverlayMotion.GOOGLE_COLORS[Random.nextInt(4)]
                )
            )
        }
        if (sparkles.size > 90) {
            repeat(sparkles.size - 90) { sparkles.removeAt(0) }
        }
    }

    fun step() {
        val iter = sparkles.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            s.x += s.vx
            s.y += s.vy
            s.life++
            if (s.life >= s.maxLife) iter.remove()
        }
    }

    fun draw(canvas: Canvas, exitFade: Float) {
        for (s in sparkles) {
            val lifeT = s.life.toFloat() / s.maxLife
            paint.color = s.color
            paint.alpha = ((1f - lifeT) * 230 * exitFade).toInt().coerceIn(0, 255)
            canvas.drawCircle(s.x, s.y, s.size * (1f - lifeT * 0.7f), paint)
        }
    }
}
