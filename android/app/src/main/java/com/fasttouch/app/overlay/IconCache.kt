package com.fasttouch.app.overlay

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.LruCache

/**
 * Pre-rendered circular app icons so the pill cloud can appear instantly
 * without re-rasterizing adaptive icons on every open.
 */
object IconCache {
    private val cache = object : LruCache<String, Bitmap>(48) {}

    fun circular(packageName: String, drawable: Drawable, sizePx: Int): Bitmap {
        val key = "$packageName@$sizePx"
        cache.get(key)?.let { return it }

        val src = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        Canvas(src).also { c ->
            val old = drawable.bounds
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(c)
            drawable.bounds = old
        }

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val r = sizePx / 2f
        Canvas(out).drawCircle(r, r, r, paint)
        src.recycle()

        cache.put(key, out)
        return out
    }

    fun clear() = cache.evictAll()
}
