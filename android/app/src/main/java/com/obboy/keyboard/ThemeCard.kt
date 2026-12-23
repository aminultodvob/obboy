package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** A small, true picture of the keyboard in one theme, with its name. */
@SuppressLint("ViewConstructor")
class ThemeCard(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val latin = text(Fonts.LATIN, 500)
    private val bangla = text(Fonts.BANGLA, 600)
    private val box = RectF()
    private val key = RectF()
    private val clip = Path()
    private var skin: Skin? = null
    private var icons = Icons(density)

    var theme: Palette = Themes.ALL.first()
        set(v) {
            field = v
            skin = null
            contentDescription = v.title(context)
            invalidate()
        }

    private fun text(file: String, weight: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.get(context, file, weight)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        setMeasuredDimension(w, height(w, density))
    }

    /** Not View.isSelected, which a grid keeps for itself. */
    var chosen = false
        set(v) {
            field = v
            invalidate()
        }

    /** The page's own colours, for the name and for the ring around the chosen one. */
    var ink = 0
    var ring = 0

    fun on(page: Palette) {
        ink = page.ink
        ring = page.accent
        chosen = theme.id == page.id
    }

    override fun onDraw(c: Canvas) {
        box.set(dp(4f), dp(4f), width - dp(4f), dp(4f) + (width - dp(8f)) * SHAPE)
        val round = dp(14f)
        // As on a phone 360 dp wide.
        val scale = box.width() / 360f
        val strip = 44 * scale
        // Made once, the first time it shows.
        @SuppressLint("DrawAllocation")
        val s = skin ?: Skin(theme, scale).also {
            skin = it
            icons = Icons(scale)
            it.size(box.width().toInt(), box.height().toInt(), strip, box.height())
        }
        c.save()
        clip.rewind()
        clip.addRoundRect(box, round, round, Path.Direction.CW)
        c.clipPath(clip)
        c.translate(box.left, box.top)
        s.ground(c)
        word(c, "অব্যয়", box.width() / 2, strip * .58f, 21 * scale, theme.page.accent)
        val p = 4 * scale
        val unit = (box.width() - 2 * p) / 10
        val tall = (box.height() - strip - p) / 4
        ROWS.forEachIndexed { r, letters ->
            val y = strip + tall * r
            var x = p + if (r == 1) unit / 2 else 0f
            if (r == 2) {
                place(c, s, x, y, unit * 1.5f, tall, scale, Skin.Surface.QUIET)
                icons.draw(c, key.centerX(), key.centerY(), theme.quiet, build = Icons.shift)
                x += unit * 1.5f
            }
            for (l in letters) {
                place(c, s, x, y, unit, tall, scale, Skin.Surface.KEY)
                word(c, l.toString(), key.centerX(), key.centerY(), 22 * scale, theme.ink)
                x += unit
            }
            if (r == 2) {
                place(c, s, x, y, unit * 1.5f, tall, scale, Skin.Surface.QUIET)
                icons.draw(c, key.centerX(), key.centerY(), theme.quiet, build = Icons.backspace)
            }
        }
        val y = strip + tall * 3
        place(c, s, p, y, unit * 1.5f, tall, scale, Skin.Surface.QUIET)
        word(c, "১২৩", key.centerX(), key.centerY(), 15 * scale, theme.quiet)
        place(c, s, p + unit * 1.5f, y, unit, tall, scale, Skin.Surface.QUIET)
        icons.draw(c, key.centerX(), key.centerY(), theme.quiet, build = Icons.smile)
        place(c, s, p + unit * 2.5f, y, unit * 5f, tall, scale, Skin.Surface.KEY)
        word(c, "অভ্র", key.centerX(), key.centerY(), 15 * scale, theme.hint)
        place(c, s, p + unit * 7.5f, y, unit, tall, scale, Skin.Surface.KEY)
        word(c, "।", key.centerX(), key.centerY(), 20 * scale, theme.ink)
        place(c, s, p + unit * 8.5f, y, unit * 1.5f, tall, scale, Skin.Surface.ACTION)
        icons.draw(c, key.centerX(), key.centerY(), theme.onAction, build = Icons.enter(KeyboardView.Action.SEND))
        c.restore()

        paint.style = Paint.Style.STROKE
        if (chosen) {
            paint.color = ring
            paint.strokeWidth = dp(2.5f)
            val o = dp(2.6f)
            c.drawRoundRect(box.left - o, box.top - o, box.right + o, box.bottom + o, round + o, round + o, paint)
        } else {
            paint.color = ink
            paint.alpha = 40
            paint.strokeWidth = density
            c.drawRoundRect(box, round, round, paint)
        }
        val name = contentDescription.toString()
        val line = box.bottom + dp(15f)
        word(c, name, width / 2f, line, dp(13.5f), if (chosen) ring else ink)
    }

    private fun place(c: Canvas, s: Skin, x: Float, y: Float, w: Float, h: Float, scale: Float, kind: Skin.Surface) {
        key.set(x + 2.75f * scale, y + 3.5f * scale, x + w - 2.75f * scale, y + h - 3.5f * scale)
        s.key(c, key, kind)
    }

    private fun word(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        val p = if (s.any { it in '\u0964'..'\u09ff' }) bangla else latin
        p.textSize = size
        p.color = color
        c.drawText(s, x, y + size * .335f, p)
    }

    companion object {
        private const val SHAPE = .66f
        private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

        fun height(w: Int, density: Float) = ((w - 8 * density) * SHAPE + 32 * density).toInt()

        /** As many as fit side by side, each at least [least] dp wide. */
        fun columns(wideDp: Float, least: Int) = (wideDp / least).toInt().coerceIn(2, 6)
    }
}

/** A pen on a small dark disc, for changing a theme of one's own. */
@SuppressLint("ViewConstructor")
class PenButton(context: Context, theme: Palette, act: () -> Unit) : View(context) {
    private val density = resources.displayMetrics.density
    private val icons = Icons(density)
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3000000.toInt() }

    init {
        contentDescription = "${context.getString(R.string.theme_edit)}: ${theme.title(context)}"
        setOnClickListener { act() }
    }

    override fun onDraw(c: Canvas) {
        c.drawCircle(width / 2f, height / 2f, 14 * density, disc)
        icons.draw(c, width / 2f, height / 2f, -1, scale = .68f, build = Icons.pen)
    }
}
