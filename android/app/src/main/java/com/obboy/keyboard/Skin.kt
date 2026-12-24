package com.obboy.keyboard

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Paints a theme's surfaces: the ground, and keys on it. The keys, the panels and the previews share it. */
class Skin(val p: Palette, private val density: Float) {
    enum class Surface { KEY, QUIET, NUMBER, ACTION }

    private fun dp(v: Float) = v * density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(density, 1f)
    }
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val matrix = Matrix()
    private val all = RectF()
    /** Cloth lies only under the keys, so nothing is written across it. */
    private val under = RectF()
    private var painted: Bitmap? = null
    private var keyLight: Shader? = null
    private val actionLight = LinearGradient(0f, 0f, 0f, 1f, p.actionTop, p.action, Shader.TileMode.CLAMP)
    private val halo = if (p.halo == 0) null else Paint().apply {
        shader = RadialGradient(0f, 0f, 1f, p.halo, p.halo and 0xFFFFFF, Shader.TileMode.CLAMP)
    }
    private val cloth = if (p.weave == 0) null else Paint().apply {
        shader = BitmapShader(motif(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    /** The keys lie between [top] and [bottom], and one light falls across all of them. */
    fun size(w: Int, h: Int, top: Float = 0f, bottom: Float = h.toFloat()) {
        if (w <= 0 || h <= 0) return
        keyLight = LinearGradient(0f, top, 0f, max(bottom, top + 1), p.keyTop, p.key, Shader.TileMode.CLAMP)
        under.set(0f, top, w.toFloat(), h.toFloat())
        if (w == all.width().toInt() && h == all.height().toInt()) return
        all.set(0f, 0f, w.toFloat(), h.toFloat())
        // Soft light has no detail, so a small picture of it, made once, is enough.
        // A picture has.
        val small = min(1f, (if (p.scene == null && p.photo == null) 270f else 720f) / w)
        painted = Bitmap.createBitmap(max(1, (w * small).toInt()), max(1, (h * small).toInt()), Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            paintGround(c, it.width.toFloat(), it.height.toFloat())
            if (p.veil != 0) c.drawColor(p.veil)
            if (p.stripVeil != 0) c.drawRect(0f, 0f, it.width.toFloat(), top * small, Paint().apply { color = p.stripVeil })
            settle(c, it.height.toFloat())
        }
    }

    private fun paintGround(c: Canvas, w: Float, h: Float) {
        p.scene?.let { return Brush(c, w, h).run { it.paint(this); grain() } }
        p.photo?.let { Photos.load(it, w.toInt()) }?.let { b ->
            // As much of it as fits, from the middle.
            val by = max(w / b.width, h / b.height)
            matrix.setScale(by, by)
            matrix.postTranslate((w - b.width * by) / 2, (h - b.height * by) / 2)
            c.drawBitmap(b, matrix, picture)
            return
        }
        val paint = Paint(Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h, p.groundTop, p.ground, Shader.TileMode.CLAMP)
        c.drawPaint(paint)
        for (g in p.glows) {
            paint.shader = RadialGradient(g.x * w, g.y * h, g.r * w, g.color, g.color and 0xFFFFFF, Shader.TileMode.CLAMP)
            c.drawPaint(paint)
        }
    }

    /** The last stretch settles to one colour, to meet the system's bar. */
    private fun settle(c: Canvas, h: Float) {
        val paint = Paint(Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, h * .8f, 0f, h, p.ground and 0xFFFFFF, p.ground, Shader.TileMode.CLAMP)
        c.drawPaint(paint)
    }

    /** One repeat of the cloth: a stepped diamond with a flower in it, small flowers between. */
    private fun motif(): Bitmap {
        val n = 18
        val unit = max(1, (1.7f * density).toInt())
        val b = Bitmap.createBitmap(n * unit, n * unit, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        fill.color = p.weave
        for (i in 0 until n) for (j in 0 until n) {
            val x = abs(i - n / 2)
            val y = abs(j - n / 2)
            val diamond = x + y == 6 && x % 2 == 0
            val flower = x + y in 1..3 && (x == 0 || y == 0) || x == 1 && y == 1
            val u = min(i, n - i)
            val v = min(j, n - j)
            if (diamond || flower || u + v in 1..2 && (u == 0 || v == 0)) {
                c.drawRect(i * unit.toFloat(), j * unit.toFloat(), (i + 1f) * unit, (j + 1f) * unit, fill)
            }
        }
        return b
    }

    fun ground(c: Canvas) {
        painted?.let { c.drawBitmap(it, null, all, picture) }
        cloth?.let { c.drawRect(under, it) }
    }

    /** Light on the ground around a pressed key. */
    fun halo(c: Canvas, b: RectF, strength: Float) {
        val paint = halo ?: return
        val r = dp(58f)
        matrix.setScale(r, r)
        matrix.postTranslate(b.centerX(), b.centerY())
        paint.shader.setLocalMatrix(matrix)
        paint.alpha = (strength * 255).toInt()
        c.drawCircle(b.centerX(), b.centerY(), r, paint)
    }

    fun radius(b: RectF, s: Surface) = if (s == Surface.ACTION) min(b.width(), b.height()) / 2 else dp(p.radius)

    fun key(c: Canvas, b: RectF, s: Surface, glow: Float = 0f) {
        val r = radius(b, s)
        val raised = s == Surface.KEY || s == Surface.ACTION
        // Under see-through keys a shadow would show, so it is only a line below them.
        if (raised && p.soft != 0) {
            fill.color = p.soft
            c.drawRoundRect(b.left - dp(.5f), b.top + dp(1f), b.right + dp(.5f), b.bottom + dp(2.6f), r, r, fill)
        }
        if (raised && p.shadow != 0) {
            fill.color = p.shadow
            c.drawRoundRect(b.left, b.top + dp(1f), b.right, b.bottom + dp(1.1f), r, r, fill)
        }
        val color = when (s) {
            Surface.QUIET -> p.quietKey
            Surface.NUMBER -> p.numberKey
            else -> Color.BLACK
        }
        if (color != 0) {
            fill.color = color
            fill.shader = when (s) {
                Surface.KEY -> keyLight
                Surface.ACTION -> actionLight.also {
                    matrix.setScale(1f, b.height())
                    matrix.postTranslate(0f, b.top)
                    it.setLocalMatrix(matrix)
                }
                else -> null
            }
            c.drawRoundRect(b, r, r, fill)
            fill.shader = null
        }
        if (glow > 0f) {
            fill.color = p.pressed
            fill.alpha = (glow * Color.alpha(p.pressed)).toInt()
            c.drawRoundRect(b, r, r, fill)
        }
        if (p.edge != 0 && s == Surface.KEY) edge(c, b, r)
    }

    /** A round button beside the keys. */
    fun round(c: Canvas, b: RectF, glow: Float) {
        fill.shader = null
        fill.color = p.chosen
        c.drawOval(b, fill)
        if (glow == 0f) return
        fill.color = p.pressed
        c.drawOval(b, fill)
    }

    /** Light on the upper edge, gone halfway down the sides. */
    private fun edge(c: Canvas, b: RectF, r: Float) {
        matrix.setScale(1f, b.height() * .6f)
        matrix.postTranslate(0f, b.top)
        edgeLight.setLocalMatrix(matrix)
        line.shader = edgeLight
        val h = line.strokeWidth / 2
        c.drawRoundRect(b.left + h, b.top + h, b.right - h, b.bottom - h, r - h, r - h, line)
    }

    private val edgeLight = LinearGradient(0f, 0f, 0f, 1f, p.edge, p.edge and 0xFFFFFF, Shader.TileMode.CLAMP)

    /** The ground as a background for ordinary views. */
    fun drawable(): Drawable = object : Drawable() {
        override fun onBoundsChange(bounds: Rect) = size(bounds.width(), bounds.height(), dp(46f))
        override fun draw(c: Canvas) = ground(c)
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }
}
