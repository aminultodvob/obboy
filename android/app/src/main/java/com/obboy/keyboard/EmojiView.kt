package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Every emoji in one long scroll, with a tab for each group. Draws only the rows in sight. */
@SuppressLint("ViewConstructor")
class EmojiView(context: Context, private val palette: Palette, private val listener: Listener) : View(context) {

    interface Listener {
        fun emoji(s: String)
        fun backspace()
        fun closeEmoji()
        fun searchEmoji()
    }

    private class Row(val top: Float, val tab: Int, val title: String?, val items: List<Emoji>)

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ground = Paint()
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.get(context, Fonts.BANGLA, 600) }
    private val icons = Icons(density)
    private val titles = resources.getStringArray(R.array.emoji_groups)
    private val searchLabel = resources.getString(R.string.emoji_search)
    private val lettersLabel = resources.getString(R.string.letters)
    private val rect = RectF()

    private val bar = dp(46f)
    private val foot = dp(50f)
    private val titleHeight = dp(30f)
    private var bottomInset = 0f
    private var side = 0f
    private var columns = 8
    private var cell = 0f
    private var rowHeight = 0f
    private var rows: List<Row> = emptyList()
    private var full = 0f
    private var recent: List<String> = emptyList()

    private val scroller = OverScroller(context)
    private var scroll = 0f
    private val config = ViewConfiguration.get(context)
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var pressed: Emoji? = null
    private val pressedAt = RectF()
    private var tones: List<String> = emptyList()
    private var tone = 0
    private var hold: Runnable? = null

    /** Fresh each time it opens, so recents do not shuffle under the finger. */
    fun open() {
        recent = EmojiStore.recent(context)
        scroll = 0f
        scroller.forceFinished(true)
        layoutRows()
        EmojiStore.load { layoutRows() }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val (b, s) = Insets.of(insets)
        bottomInset = b
        side = s
        layoutRows()
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = layoutRows()

    private val bottom get() = height - bottomInset - foot

    private fun layoutRows() {
        if (width == 0) return
        ground.shader =
            LinearGradient(0f, bar, 0f, height.toFloat(), palette.groundTop, palette.ground, Shader.TileMode.CLAMP)
        val wide = width - 2 * (side + dp(6f))
        columns = max(6, (wide / dp(43f)).toInt())
        cell = wide / columns
        rowHeight = min(cell, dp(46f))
        val out = ArrayList<Row>()
        var y = 0f
        val sections = listOf(recent.map { Emoji(it, emptyList()) }) + EmojiStore.groups
        sections.forEachIndexed { tab, items ->
            if (items.isEmpty()) return@forEachIndexed
            out += Row(y, tab, titles[tab], emptyList())
            y += titleHeight
            items.chunked(columns).forEach {
                out += Row(y, tab, null, it)
                y += rowHeight
            }
        }
        rows = out
        full = y + dp(8f)
        scroll = scroll.coerceIn(0f, limit())
        invalidate()
    }

    private fun limit() = max(0f, full - (bottom - bar))

    /** The first row that ends below [y] in the long list. */
    private fun rowAt(y: Float): Int {
        val i = rows.binarySearchBy(y) { it.top }
        return if (i >= 0) i else max(0, -i - 2)
    }

    // ---- Drawing ----

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scroll = scroller.currY.toFloat().coerceIn(0f, limit())
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ground)
        drawTabs(c)
        c.save()
        c.clipRect(0f, bar, width.toFloat(), bottom)
        val left = side + dp(6f)
        pen.textSize = min(cell, rowHeight) * .68f
        val drop = -(pen.fontMetrics.ascent + pen.fontMetrics.descent) / 2
        if (pressed != null && tones.isEmpty()) {
            fill.color = palette.pressed
            c.drawRoundRect(pressedAt, dp(12f), dp(12f), fill)
        }
        var i = rowAt(scroll)
        while (i < rows.size) {
            val row = rows[i++]
            val y = bar + row.top - scroll
            if (y > bottom) break
            if (row.title != null) {
                words.color = palette.hint
                words.textSize = dp(12.5f)
                words.textAlign = Paint.Align.LEFT
                c.drawText(row.title, left + dp(6f), y + titleHeight - dp(9f), words)
                continue
            }
            row.items.forEachIndexed { n, e ->
                val x = left + cell * (n + .5f)
                c.drawText(e.base, x, y + rowHeight / 2 + drop, pen)
                if (e.tones.isNotEmpty()) {
                    // A small corner says: hold for skin tones.
                    val r = dp(3.5f)
                    fill.color = palette.hint
                    fill.alpha = 130
                    val cx = x + cell * .4f
                    val cy = y + rowHeight * .88f
                    triangle.rewind()
                    triangle.moveTo(cx, cy - r)
                    triangle.lineTo(cx, cy)
                    triangle.lineTo(cx - r, cy)
                    triangle.close()
                    c.drawPath(triangle, fill)
                }
            }
        }
        c.restore()
        drawFoot(c)
        drawTones(c)
    }

    private val triangle = android.graphics.Path()

    private fun tabs() = if (recent.isEmpty()) 1..9 else 0..9
    private fun tabWidth() = (width - 2 * (side + dp(4f))) / tabs().count()

    private fun drawTabs(c: Canvas) {
        val here = rows.getOrNull(rowAt(scroll + dp(8f)))?.tab ?: tabs().first
        val w = tabWidth()
        for (t in tabs()) {
            val x = side + dp(4f) + w * (t - tabs().first + .5f)
            val y = bar / 2 + dp(1f)
            if (t == here) {
                fill.color = palette.chosen
                val r = dp(16f)
                val half = min(w / 2 - dp(1f), dp(20f))
                c.drawRoundRect(x - half, y - r, x + half, y + r, r, r, fill)
            }
            icons.draw(c, x, y, if (t == here) palette.accent else palette.hint, build = Icons.TABS[t])
        }
    }

    private fun footY() = bottom + foot / 2 - dp(1f)
    private fun footKey(from: Float, to: Float) = rect.apply {
        set(from, footY() - dp(20f), to, footY() + dp(20f))
    }

    private fun lettersKey() = footKey(side + dp(6f), side + dp(70f))
    private fun eraseKey() = footKey(width - side - dp(70f), width - side - dp(6f))
    private fun searchKey() = footKey(side + dp(76f), width - side - dp(76f))

    private fun drawFoot(c: Canvas) {
        val r = dp(10f)
        fill.color = palette.quietKey
        c.drawRoundRect(lettersKey(), r, r, fill)
        words.textAlign = Paint.Align.CENTER
        words.color = palette.quiet
        words.textSize = dp(15.5f)
        c.drawText(lettersLabel, rect.centerX(), footY() + dp(5f), words)
        c.drawRoundRect(eraseKey(), r, r, fill)
        icons.draw(c, rect.centerX(), footY(), palette.quiet, build = Icons.backspace)
        fill.color = palette.key
        val pill = dp(20f)
        c.drawRoundRect(searchKey(), pill, pill, fill)
        words.textSize = dp(14.5f)
        words.color = palette.hint
        val half = words.measureText(searchLabel) / 2
        icons.draw(c, rect.centerX() - half - dp(6f), footY(), palette.hint, build = Icons.search)
        c.drawText(searchLabel, rect.centerX() + dp(10f), footY() + dp(5f), words)
    }

    private fun tonesBox() = rect.apply {
        val w = tones.size * dp(46f) + dp(8f)
        val l = (pressedAt.centerX() - w / 2).coerceIn(side + dp(4f), max(side + dp(4f), width - side - dp(4f) - w))
        val b = max(pressedAt.top - dp(4f), dp(58f))
        set(l, b - dp(54f), l + w, b)
    }

    private fun drawTones(c: Canvas) {
        if (tones.isEmpty()) return
        val m = tonesBox()
        val r = dp(14f)
        fill.color = palette.shadow
        c.drawRoundRect(m.left - dp(1f), m.top, m.right + dp(1f), m.bottom + dp(3f), r, r, fill)
        fill.color = palette.popup
        c.drawRoundRect(m, r, r, fill)
        pen.textSize = dp(29f)
        val drop = -(pen.fontMetrics.ascent + pen.fontMetrics.descent) / 2
        val y = m.centerY() + drop
        val top = m.top + dp(4f)
        val base = m.bottom - dp(4f)
        val l = m.left + dp(4f)
        tones.forEachIndexed { i, s ->
            val x = l + dp(46f) * i
            if (i == tone) {
                fill.color = palette.action
                c.drawRoundRect(x, top, x + dp(46f), base, dp(11f), dp(11f), fill)
            }
            c.drawText(s, x + dp(23f), y, pen)
        }
    }

    // ---- Touch ----

    private fun find(x: Float, y: Float): Emoji? {
        if (y < bar || y > bottom) return null
        val row = rows.getOrNull(rowAt(y - bar + scroll)) ?: return null
        val n = ((x - side - dp(6f)) / cell).toInt()
        val e = row.items.getOrNull(n) ?: return null
        val l = side + dp(6f) + cell * n
        val t = bar + row.top - scroll
        pressedAt.set(l + dp(1f), t + dp(1f), l + cell - dp(1f), t + rowHeight - dp(1f))
        return e
    }

    @SuppressLint("ClickableViewAccessibility") // Exploring by touch comes with TalkBack support.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val track = tracker ?: VelocityTracker.obtain().also { tracker = it }
        track.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(e.x, e.y)
            MotionEvent.ACTION_MOVE -> move(e.x, e.y)
            MotionEvent.ACTION_UP -> up(e.x, e.y)
            MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private fun down(x: Float, y: Float) {
        downX = x
        downY = y
        lastY = y
        val gliding = !scroller.isFinished
        scroller.forceFinished(true)
        if (y > bottom && eraseKey().left < x) return erase()
        // Touching a moving list only stops it.
        pressed = if (gliding) null else find(x, y)
        val e = pressed
        if (e != null && e.tones.isNotEmpty()) {
            hold = Runnable {
                tones = listOf(e.base) + e.tones
                tone = 0
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                invalidate()
            }.also { postDelayed(it, HOLD) }
        }
        invalidate()
    }

    private fun erase() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        listener.backspace()
        hold = object : Runnable {
            override fun run() {
                listener.backspace()
                postDelayed(this, 60)
            }
        }.also { postDelayed(it, HOLD) }
    }

    private fun move(x: Float, y: Float) {
        if (tones.isNotEmpty()) {
            if (abs(x - downX) > dp(10f) || tone != 0) {
                tone = ((x - tonesBox().left - dp(4f)) / dp(46f)).toInt().coerceIn(0, tones.lastIndex)
                invalidate()
            }
            return
        }
        if (downY < bar || downY > bottom) return
        if (!dragging && abs(y - downY) > config.scaledTouchSlop) {
            dragging = true
            pressed = null
            cancelHold()
            lastY = y
        }
        if (dragging) {
            scroll = (scroll + lastY - y).coerceIn(0f, limit())
            lastY = y
            invalidate()
        }
    }

    private fun up(x: Float, y: Float) {
        val e = pressed
        when {
            tones.isNotEmpty() -> pick(tones[tone])
            dragging -> {
                tracker!!.computeCurrentVelocity(1000, config.scaledMaximumFlingVelocity.toFloat())
                val v = -tracker!!.yVelocity
                if (abs(v) > config.scaledMinimumFlingVelocity) {
                    scroller.fling(0, scroll.toInt(), 0, v.toInt(), 0, 0, 0, limit().toInt())
                }
            }
            downY < bar -> tapTab(x)
            downY > bottom && lettersKey().right > downX -> listener.closeEmoji()
            downY > bottom && searchKey().contains(downX, footY()) -> listener.searchEmoji()
            e != null -> pick(e.base)
        }
        release()
    }

    private fun pick(s: String) {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        listener.emoji(s)
    }

    private fun tapTab(x: Float) {
        val t = tabs().first + ((x - side - dp(4f)) / tabWidth()).toInt()
        val row = rows.firstOrNull { it.tab == t } ?: return
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        scroll = min(row.top, limit())
    }

    private fun cancelHold() {
        hold?.let(::removeCallbacks)
        hold = null
    }

    private fun release() {
        cancelHold()
        pressed = null
        tones = emptyList()
        dragging = false
        tracker?.recycle()
        tracker = null
        invalidate()
    }

    override fun onVisibilityChanged(changed: View, visibility: Int) {
        super.onVisibilityChanged(changed, visibility)
        if (visibility != VISIBLE) release()
    }

    /** For tests: where the first emoji whose text is [s] is on screen, if it is. */
    fun find(s: String): Pair<Float, Float>? {
        for (row in rows) {
            val n = row.items.indexOfFirst { it.base == s }
            if (n < 0) continue
            val y = bar + row.top - scroll + rowHeight / 2
            return if (y in bar..bottom) side + dp(6f) + cell * (n + .5f) to y else null
        }
        return null
    }

    private companion object {
        const val HOLD = 340L
    }
}
