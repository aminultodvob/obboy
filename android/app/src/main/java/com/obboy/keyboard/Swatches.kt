package com.obboy.keyboard

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import kotlin.math.min

/** A row of colours to choose from. The first may mean "whatever fits", the last opens every colour there is. */
@SuppressLint("ViewConstructor")
class Swatches(context: Context, private val auto: Boolean, private val pick: (Int) -> Unit) : HorizontalScrollView(context) {
    private val density = resources.displayMetrics.density
    private val row = LinearLayout(context)
    private val dots = ArrayList<Dot>()
    var ring = Color.GRAY

    /** 0 is "whatever fits". */
    var chosen = 0
        set(v) {
            field = v
            dots.forEach { it.invalidate() }
        }

    init {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
        if (auto) add(Dot(0, context.getString(R.string.colour_auto)))
        COLOURS.forEachIndexed { i, c -> add(Dot(c, context.getString(R.string.colour_n, i + 1))) }
        add(Dot(null, context.getString(R.string.colour_any)))
        addView(row)
    }

    private fun add(d: Dot) {
        dots += d
        row.addView(d, LinearLayout.LayoutParams((48 * density).toInt(), (52 * density).toInt()))
    }

    private inner class Dot(val color: Int?, name: String) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val wheel = SweepGradient(0f, 0f, IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f % 360, .75f, .95f)) }, null)

        init {
            contentDescription = name
            setOnClickListener {
                if (color == null) ColourPicker.ask(context, if (chosen == 0) COLOURS[8] else chosen) { choose(it) } else choose(color)
            }
        }

        private fun choose(c: Int) {
            chosen = c
            pick(c)
        }

        override fun onDraw(c: Canvas) {
            val other = chosen != 0 && chosen !in COLOURS
            val on = if (color == null) other else color == chosen
            isSelected = on
            c.translate(width / 2f, height / 2f)
            val r = (if (on) 14f else 17f) * density
            paint.style = Paint.Style.FILL
            when (color) {
                null -> {
                    paint.shader = wheel
                    c.drawCircle(0f, 0f, r, paint)
                    paint.shader = null
                    if (other) {
                        paint.color = chosen
                        c.drawCircle(0f, 0f, r * .62f, paint)
                    }
                }
                0 -> {
                    // Half dark, half light.
                    paint.color = 0xFF1C1C1E.toInt()
                    c.drawArc(-r, -r, r, r, 135f, 180f, true, paint)
                    paint.color = Color.WHITE
                    c.drawArc(-r, -r, r, r, -45f, 180f, true, paint)
                }
                else -> {
                    paint.color = color
                    c.drawCircle(0f, 0f, r, paint)
                }
            }
            paint.style = Paint.Style.STROKE
            paint.color = ring
            if (on) {
                paint.strokeWidth = 2.4f * density
                c.drawCircle(0f, 0f, 18.5f * density, paint)
            } else {
                paint.alpha = 60
                paint.strokeWidth = density
                c.drawCircle(0f, 0f, r, paint)
            }
        }
    }

    companion object {
        /** Paper and slate first, then once round the wheel, deep and light by turns. */
        val COLOURS = listOf(
            0xFFFFFFFF, 0xFFF4EFE6, 0xFFD5DAE1, 0xFF7D8794, 0xFF2B3038, 0xFF000000,
            0xFFF9C6C9, 0xFFE5484D, 0xFF8C1D2B, 0xFFFFC9A3, 0xFFF2722B, 0xFF7A3413,
            0xFFFFE08A, 0xFFF5B81F, 0xFF6B4E10, 0xFFCFE8B5, 0xFF5FA83B, 0xFF1F5130,
            0xFFB5E8DC, 0xFF12A594, 0xFF0B4A4A, 0xFFBFDDFB, 0xFF2B7FE0, 0xFF12305E,
            0xFFCDC9FA, 0xFF5B55D6, 0xFF29236B, 0xFFEBC6F2, 0xFFA944C0, 0xFF4B1B5A,
            0xFFFBC4DD, 0xFFE0408A, 0xFF6E1741,
        ).map { it.toInt() }
    }
}

/** Every colour: how strong and how light in the square, which one in the bar. */
@SuppressLint("ViewConstructor") // Only made in code.
class ColourPicker(context: Context, start: Int) : View(context) {
    private val density = resources.displayMetrics.density
    private val hsv = FloatArray(3).also { Color.colorToHSV(start, it) }
    val color get() = Color.HSVToColor(hsv)
    private val square = RectF()
    private val bar = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rainbow = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) }
    private var across: Shader? = null
    private var down: Shader? = null
    private var hues: Shader? = null
    private var inBar = false

    override fun onMeasure(w: Int, h: Int) {
        val wide = MeasureSpec.getSize(w)
        setMeasuredDimension(wide, min(wide, (330 * density).toInt()))
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        val m = 22 * density
        bar.set(m, h - 44 * density, w - m, h - 20 * density)
        square.set(m, m, w - m, bar.top - 18 * density)
        down = LinearGradient(0f, square.top, 0f, square.bottom, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        hues = LinearGradient(bar.left, 0f, bar.right, 0f, rainbow, null, Shader.TileMode.CLAMP)
        tint()
    }

    private fun tint() {
        across = LinearGradient(square.left, 0f, square.right, 0f, Color.WHITE, Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f)), Shader.TileMode.CLAMP)
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val r = 14 * density
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        for (s in listOf(across, down)) {
            paint.shader = s
            c.drawRoundRect(square, r, r, paint)
        }
        paint.shader = hues
        c.drawRoundRect(bar, 12 * density, 12 * density, paint)
        paint.shader = null
        thumb(c, square.left + hsv[1] * square.width(), square.bottom - hsv[2] * square.height(), color)
        thumb(c, bar.left + hsv[0] / 360 * bar.width(), bar.centerY(), Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f)))
    }

    private fun thumb(c: Canvas, x: Float, y: Float, color: Int) {
        paint.color = Color.WHITE
        paint.setShadowLayer(3 * density, 0f, density, 0x66000000)
        c.drawCircle(x, y, 14 * density, paint)
        paint.clearShadowLayer()
        paint.color = color
        c.drawCircle(x, y, 11 * density, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            parent.requestDisallowInterceptTouchEvent(true)
            inBar = e.y > (square.bottom + bar.top) / 2
        }
        if (inBar) {
            hsv[0] = ((e.x - bar.left) / bar.width()).coerceIn(0f, 1f) * 359.9f
            tint()
        } else {
            hsv[1] = ((e.x - square.left) / square.width()).coerceIn(0f, 1f)
            hsv[2] = ((square.bottom - e.y) / square.height()).coerceIn(0f, 1f)
            invalidate()
        }
        return true
    }

    companion object {
        fun ask(context: Context, start: Int, done: (Int) -> Unit) {
            val picker = ColourPicker(context, start)
            AlertDialog.Builder(context).setView(picker)
                .setPositiveButton(R.string.colour_use) { _, _ -> done(picker.color) }
                .setNegativeButton(R.string.cancel, null).show()
        }
    }
}
