package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The suggestion strip and the keys, drawn by hand in one view so that a key press costs one
 * redraw and no layout. Knows where keys are and how fingers move. What a key writes is
 * decided by the core.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val core: Core, private val listener: Listener) : View(context) {

    interface Listener {
        fun key(code: Char)
        fun text(s: String)
        fun space()
        fun enter()
        fun backspace()
        fun pick(index: Int)
        fun language()
        /** An item of the menu on the language key. */
        fun menu(index: Int)
        fun nextKeyboard()
    }

    private enum class Shift { OFF, AUTO, ON, LOCKED }

    enum class Action { NEW_LINE, SEND, SEARCH, NEXT, DONE, GO }

    /** One finger. */
    private class Touch(val key: Key, val x: Float, val y: Float, val shift: Boolean) {
        var now = key
        var flick = false
        var menu: List<String> = emptyList()
        var picked = 0
        /** Where in the menu the finger started. */
        var slot = 0
        /** Its key has already acted; lifting the finger does nothing more. */
        var spent = false
        var chorded = false
        var timer: Runnable? = null
    }

    private val landscape = resources.displayMetrics.run { widthPixels > heightPixels }
    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val dark = resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
    val palette = if (dark) Palette.DARK else Palette.LIGHT

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val main = textPaint(500)
    private val bold = textPaint(650)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.9f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    private var layout = Core.PHONETIC
    private var field = Core.TEXT
    private var page = Page.LETTERS
    private var shift = Shift.OFF
    private var action = Action.NEW_LINE
    private var candidates: List<String> = emptyList()
    private var switcher = false
    /** There is no room for it when the phone is on its side. */
    var numberRow = false
        set(v) {
            field = v && !landscape
        }
    private var languageMenu: List<String> = emptyList()

    private var rows: List<List<Key>> = emptyList()
    private var keys: List<Key> = emptyList()
    private val touches = LinkedHashMap<Int, Touch>()
    private val fading = HashMap<Key, Long>()
    private var stripDown = -1
    private var lastShiftTap = NEVER

    private var side = 0f
    private var foot = 0f
    private val strip = dp(46f)
    private var area = 0f

    init {
        isHapticFeedbackEnabled = true
        setBackgroundColor(palette.ground)
        rebuild()
    }

    private fun textPaint(weight: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = typeface(context, weight)
    }

    // ---- State from the service ----

    fun setLanguageMenu(items: List<String>) {
        languageMenu = items
    }

    /** A new field: forget fingers and pages left over from the last one. */
    fun startField(layout: Int, field: Int, action: Action, capital: Boolean) {
        cancelAll()
        this.layout = layout
        this.field = field
        this.action = action
        page = Page.LETTERS
        shift = if (capital) Shift.AUTO else Shift.OFF
        candidates = emptyList()
        rebuild()
    }

    fun update(layout: Int, capital: Boolean, candidates: List<String>) {
        val auto = if (capital) Shift.AUTO else Shift.OFF
        val newShift = if (shift == Shift.OFF || shift == Shift.AUTO) auto else shift
        this.candidates = candidates
        if (layout != this.layout || newShift != shift) {
            if (layout != this.layout) page = Page.LETTERS
            this.layout = layout
            shift = newShift
            rebuild()
        } else {
            refreshHints()
            invalidate()
        }
    }

    fun showSwitcher(visible: Boolean) {
        switcher = visible
        invalidate()
    }

    // ---- Keys and sizes ----

    private fun rebuild() {
        val shape = Layouts.build(layout, page, field, numberRow)
        rows = shape
        keys = shape.flatten().filter { it.kind != Kind.GAP }
        val chars = keys.filter { it.kind == Kind.CHAR }
        val shown = { k: Key, up: Boolean -> if (up) k.up else k.code }
        val upper = shift != Shift.OFF
        val base = String(CharArray(chars.size) { ascii(shown(chars[it], upper && chars[it].shifts)) })
        val other = String(CharArray(chars.size) { ascii(shown(chars[it], !(upper && chars[it].shifts))) })
        val labels = core.labels(layout, base)
        val hints = core.labels(layout, other)
        chars.forEachIndexed { i, k ->
            k.label = if (k.literal) k.code.toString() else visible(labels[i])
            k.hint = hintFor(k, hints[i])
        }
        refreshHints()
        place()
        invalidate()
    }

    private fun hintFor(k: Key, other: String): String = when {
        k.up == '\u0000' || layout == Core.NUMBER || k.label == k.up.toString() -> ""
        // Flicking to a capital needs no hint. The symbol under a long press does.
        layout == Core.ENGLISH && k.shifts -> k.hold.firstOrNull().orEmpty()
        k.up == k.code -> k.code.toString()
        layout == Core.PROBHAT && k.shifts -> {
            if (k.code == '/') k.hint2 = "ঞ"
            visible(other)
        }
        k.up == '^' -> visible("\u0981")
        !k.shifts -> k.up.toString()
        else -> ""
    }

    private fun ascii(c: Char) = if (c in ' '..'~') c else ' '

    /** Living hints: what each letter would produce next. */
    private fun refreshHints() {
        if (layout != Core.PHONETIC || page != Page.LETTERS) return
        val letters = keys.filter { it.shifts }
        val upper = shift != Shift.OFF
        val hints = core.hints(String(CharArray(letters.size) { if (upper) letters[it].up else letters[it].code }))
        letters.forEachIndexed { i, k -> k.hint = visible(hints[i]) }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val m = resources.displayMetrics
        // Never more than about 47% of the screen, 55% when it is on its side.
        val room = m.heightPixels * (if (landscape) .55f else .47f) - strip
        val lines = if (numberRow) 4 + NUMBER_ROW else 4f
        area = min(dp(54f) * lines, room)
        val height = strip + area + dp(4f) + foot
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), height.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = place()

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val (bottom, edge) = if (Build.VERSION.SDK_INT >= 30) {
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            i.bottom to max(i.left, i.right)
        } else {
            @Suppress("DEPRECATION")
            insets.systemWindowInsetBottom to max(insets.systemWindowInsetLeft, insets.systemWindowInsetRight)
        }
        if (bottom.toFloat() != foot || edge.toFloat() != side) {
            foot = bottom.toFloat()
            side = edge.toFloat()
            requestLayout()
            place()
        }
        return insets
    }

    private fun place() {
        if (width == 0 || area == 0f) return
        val left = side + dp(4f)
        val total = width - 2 * left
        // The number row is a little shorter. Other pages share the same height, so nothing jumps.
        val short = rows.size == 5
        val each = area / if (short) 4 + NUMBER_ROW else 4f
        var y = strip
        rows.forEachIndexed { r, row ->
            val rowHeight = if (short && r == 0) each * NUMBER_ROW else each
            val unit = total / row.sumOf { it.weight.toDouble() }.toFloat()
            var x = left
            row.forEach { k ->
                val w = k.weight * unit
                k.hit.set(x, y, x + w, y + rowHeight)
                k.box.set(x + dp(3f), y + dp(3f), x + w - dp(3f), y + rowHeight - dp(3f))
                x += w
            }
            y += rowHeight
        }
    }

    /** The nearest key, so gaps and edges still type. */
    fun keyAt(x: Float, y: Float): Key? {
        if (area == 0f) return null
        val row = rows.firstOrNull { y < it[0].hit.bottom } ?: rows.last()
        return row.filter { it.kind != Kind.GAP }.minByOrNull { max(it.hit.left - x, x - it.hit.right) }
    }

    /** For tests. */
    fun findKey(match: (Key) -> Boolean): Key? = keys.firstOrNull(match)

    // ---- Touch ----

    @SuppressLint("ClickableViewAccessibility") // Exploring by touch comes with TalkBack support.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_MOVE -> for (p in 0 until e.pointerCount) move(e.getPointerId(p), e.getX(p), e.getY(p))
            MotionEvent.ACTION_POINTER_UP -> up(e.getPointerId(i))
            MotionEvent.ACTION_UP -> {
                up(e.getPointerId(i))
                if (stripDown >= 0) tapStrip(e.x, e.y)
            }
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        // Real two-thumb typing: a new finger settles the letter under the last one, in order.
        touches.entries.filter { it.value.key.kind != Kind.SHIFT && it.value.key.kind != Kind.BACKSPACE }
            .map { it.key }.forEach(::up)
        if (y < strip) {
            stripDown = id
            invalidate()
            return
        }
        val held = touches.values.firstOrNull { it.key.kind == Kind.SHIFT }
        held?.chorded = true
        val key = keyAt(x, y) ?: return
        val t = Touch(key, x, y, held != null || shift != Shift.OFF)
        touches[id] = t
        fading.remove(key)
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        when (key.kind) {
            Kind.BACKSPACE -> {
                t.spent = true
                listener.backspace()
                repeat(t)
            }
            Kind.SHIFT -> tapShift()
            Kind.LANGUAGE -> hold(t, languageMenu)
            else -> if (key.hold.isNotEmpty()) hold(t, key.hold)
        }
        invalidate()
    }

    private fun repeat(t: Touch) {
        var gap = REPEAT_SLOW
        t.timer = object : Runnable {
            override fun run() {
                listener.backspace()
                gap = max(REPEAT_FAST, gap - 3)
                postDelayed(this, gap)
            }
        }.also { postDelayed(it, REPEAT_AFTER) }
    }

    private fun hold(t: Touch, items: List<String>) {
        if (items.isEmpty()) return
        t.timer = Runnable {
            openMenu(t, items)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }.also { postDelayed(it, HOLD) }
    }

    /**
     * The first item goes right over the finger, so lifting picks it. The others go to its right
     * while there is room, then to its left.
     */
    private fun openMenu(t: Touch, items: List<String>) {
        val cell = cellWidth(items)
        val toTheRight = ((width - side - dp(4f) - t.key.box.centerX() - cell / 2) / cell).toInt()
        val right = toTheRight.coerceIn(0, items.lastIndex)
        t.menu = items.drop(1 + right).reversed() + items.take(1 + right)
        t.slot = items.lastIndex - right
        t.picked = t.slot
    }

    private fun cellWidth(items: List<String>) = dp(if (items.any { it.length > 4 }) 96f else 48f)

    private fun move(id: Int, x: Float, y: Float) {
        val t = touches[id] ?: return
        if (t.menu.isNotEmpty()) {
            val m = menuBounds(t, rect)
            val i = ((x - m.left) / (m.width() / t.menu.size)).toInt().coerceIn(0, t.menu.lastIndex)
            // A finger resting on the key's edge has not chosen anything else yet.
            if (abs(x - t.x) > dp(10f) || t.picked != t.slot) {
                if (i != t.picked) {
                    t.picked = i
                    invalidate()
                }
            }
            return
        }
        if (t.spent || t.key.kind != Kind.CHAR) return
        val flick = t.key.up != '\u0000' && t.y - y > dp(FLICK) && t.y - y > abs(x - t.x)
        // Sliding well off a key means the neighbour. Small slips do not.
        val slip = dp(12f)
        val h = t.key.hit
        val off = x < h.left - slip || x > h.right + slip || y > h.bottom + slip
        val now = if (!flick && off) keyAt(x, y)?.takeIf { it.kind == Kind.CHAR } ?: t.now else t.key
        if (flick != t.flick || now !== t.now) {
            t.flick = flick
            t.now = now
            stop(t)
            invalidate()
        }
    }

    private fun up(id: Int) {
        if (id == stripDown) return
        val t = touches.remove(id) ?: return
        stop(t)
        fading[t.now] = SystemClock.uptimeMillis()
        invalidate()
        if (t.key.kind == Kind.SHIFT) {
            if (t.chorded) setShift(Shift.OFF)
            return
        }
        if (t.spent) return
        if (t.menu.isNotEmpty()) {
            if (t.key.kind == Kind.LANGUAGE) listener.menu(languageMenu.indexOf(t.menu[t.picked])) else listener.text(t.menu[t.picked])
            return
        }
        press(t)
    }

    private fun press(t: Touch) {
        val k = t.now
        // Two shifts with a letter between them are two capitals, not a lock.
        lastShiftTap = NEVER
        when (k.kind) {
            Kind.CHAR -> {
                val upper = k.shifts && t.shift
                val second = upper != t.flick
                val c = if (second) k.up else k.code
                // Before the core answers, so its automatic capital can win.
                val once = shift == Shift.ON || shift == Shift.AUTO
                if (once) shift = Shift.OFF
                if (if (second) k.upLiteral else k.literal) listener.text(c.toString()) else listener.key(c)
                if (once && shift == Shift.OFF) rebuild()
            }
            Kind.SPACE -> listener.space()
            Kind.ENTER -> listener.enter()
            Kind.LANGUAGE -> listener.language()
            Kind.PAGE -> {
                page = k.page
                rebuild()
            }
            else -> Unit
        }
    }

    private fun tapShift() {
        val now = SystemClock.uptimeMillis()
        val double = now - lastShiftTap < DOUBLE_TAP
        lastShiftTap = now
        setShift(
            when {
                double && shift != Shift.LOCKED -> Shift.LOCKED
                shift == Shift.OFF -> Shift.ON
                else -> Shift.OFF
            },
        )
    }

    private fun setShift(s: Shift) {
        if (s == shift) return
        shift = s
        rebuild()
    }

    private fun stop(t: Touch) {
        t.timer?.let(::removeCallbacks)
        t.timer = null
    }

    fun cancelAll() {
        touches.values.forEach(::stop)
        touches.clear()
        fading.clear()
        stripDown = -1
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAll()
        super.onDetachedFromWindow()
    }

    private fun tapStrip(x: Float, y: Float) {
        stripDown = -1
        invalidate()
        if (y > strip) return
        if (switcher && x > width - side - strip) return listener.nextKeyboard()
        val i = ((x - side) / stripCell()).toInt()
        if (i in candidates.indices) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            listener.pick(i)
        }
    }

    private fun stripCell() = (width - 2 * side - if (switcher) strip else 0f) / max(candidates.size, 1)

    // ---- Drawing ----

    override fun onDraw(c: Canvas) {
        drawStrip(c)
        val now = SystemClock.uptimeMillis()
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        for (k in keys) {
            val down = touches.values.any { it.now.sameAs(k) }
            val since = fading.entries.firstOrNull { it.key.sameAs(k) }?.let { now - it.value }
            val glow = when {
                down -> 1f
                since != null && moving && since < FADE -> 1f - since / FADE.toFloat()
                else -> 0f
            }
            drawKey(c, k, glow)
        }
        fading.values.removeAll { now - it >= FADE }
        if (fading.isNotEmpty() && moving) postInvalidateOnAnimation()
        touches.values.forEach { drawPopup(c, it) }
    }

    /** Keys are rebuilt when shift or the page changes, so compare place and meaning. */
    private fun Key.sameAs(o: Key) = this === o || (kind == o.kind && code == o.code && page == o.page && hit == o.hit)

    private fun drawStrip(c: Canvas) {
        if (candidates.isNotEmpty()) {
            val cell = stripCell()
            candidates.forEachIndexed { i, s ->
                val p = if (i == 0) bold else main
                p.color = if (i == 0) palette.hint else palette.quiet
                p.textSize = dp(19f)
                val wide = p.measureText(s)
                if (wide > cell - dp(12f)) p.textSize *= (cell - dp(12f)) / wide
                c.drawText(s, side + cell * (i + .5f), strip / 2 + dp(6f), p)
            }
        }
        if (switcher) {
            val x = width - side - strip / 2
            line.color = palette.quiet
            path.rewind()
            path.addCircle(x, strip / 2, dp(9f), Path.Direction.CW)
            path.addOval(x - dp(4f), strip / 2 - dp(9f), x + dp(4f), strip / 2 + dp(9f), Path.Direction.CW)
            path.moveTo(x - dp(9f), strip / 2)
            path.rLineTo(dp(18f), 0f)
            c.drawPath(path, line)
        }
    }

    private fun drawKey(c: Canvas, k: Key, glow: Float) {
        val b = k.box
        val r = dp(9f)
        val quiet = k.kind != Kind.CHAR && k.kind != Kind.SPACE
        val base = if (k.kind == Kind.ENTER) palette.action else if (quiet) palette.quietKey else palette.key
        if (palette.edge != 0) {
            fill.color = palette.edge
            c.drawRoundRect(b.left, b.top + dp(1f), b.right, b.bottom + dp(1f), r, r, fill)
        }
        fill.color = mix(base, palette.pressed, glow)
        c.drawRoundRect(b, r, r, fill)
        val x = b.centerX()
        val y = b.centerY()
        when (k.kind) {
            Kind.CHAR -> drawLetter(c, k)
            Kind.SPACE -> word(c, SPACE_NAMES[layout.coerceAtMost(2)], x, y, dp(15f), palette.quiet, main, b.width())
            Kind.LANGUAGE -> word(c, if (layout == Core.ENGLISH) "বাং" else "EN", x, y, dp(16f), palette.quiet, bold, b.width())
            Kind.PAGE -> word(c, pageName(k.page), x, y, dp(16f), palette.quiet, bold, b.width())
            Kind.SHIFT -> icon(c, x, y, if (shift == Shift.OFF) palette.quiet else palette.hint, shift == Shift.LOCKED, ::shiftIcon)
            Kind.BACKSPACE -> icon(c, x, y, palette.quiet, build = ::backspaceIcon)
            Kind.ENTER -> icon(c, x, y, palette.onAction, build = ::enterIcon)
            Kind.GAP -> Unit
        }
    }

    private fun drawLetter(c: Canvas, k: Key) {
        val b = k.box
        val tall = b.height()
        val living = layout == Core.PHONETIC && page == Page.LETTERS && k.shifts
        val size = min(tall * .52f, dp(25f))
        val small = min(tall * .32f, dp(15.5f))
        when {
            living -> {
                word(c, k.hint, b.centerX(), b.top + tall * .24f, small, palette.hint, bold, b.width())
                word(c, k.label, b.centerX(), b.top + tall * .66f, size, palette.ink, main, b.width())
            }
            // Letters without a hint keep the same baseline as their neighbours.
            k.hint.isNotEmpty() || k.shifts -> {
                word(c, k.label, b.centerX() - dp(2f), b.top + tall * .62f, size, palette.ink, main, b.width() - dp(5f))
                word(c, k.hint, b.right - dp(9f), b.top + tall * .2f, small * .92f, palette.hint, bold, b.width())
                if (k.hint2.isNotEmpty()) {
                    word(c, k.hint2, b.left + dp(9f), b.top + tall * .2f, small * .92f, palette.hint, bold, b.width())
                }
            }
            else -> word(c, k.label, b.centerX(), b.centerY(), size, palette.ink, main, b.width())
        }
    }

    /** Text with its body, not its box, centred on [y]. */
    private fun word(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, p: Paint, room: Float) {
        if (s.isEmpty()) return
        p.textSize = size
        p.color = color
        val wide = p.measureText(s)
        if (wide > room - dp(3f)) p.textSize = size * (room - dp(3f)) / wide
        c.drawText(s, x, y + p.textSize * .32f, p)
    }

    private fun pageName(p: Page) = when (p) {
        Page.LETTERS -> if (layout == Core.ENGLISH) "abc" else "কখগ"
        Page.SYMBOLS -> if (layout == Core.ENGLISH) "123" else "১২৩"
        Page.MORE -> "=\\<"
    }

    private fun drawPopup(c: Canvas, t: Touch) {
        val menu = t.menu
        if (menu.isEmpty() && t.now.kind != Kind.CHAR) return
        val m = menuBounds(t, rect)
        val r = dp(12f)
        fill.color = palette.ink
        c.drawRoundRect(m, r, r, fill)
        if (menu.isEmpty()) {
            val second = (t.now.shifts && t.shift) != t.flick
            val s = popupText(t.now, second, t.flick)
            word(c, s, m.centerX(), m.centerY(), dp(29f), palette.ground, bold, m.width())
            return
        }
        val cell = m.width() / menu.size
        menu.forEachIndexed { i, s ->
            val x = m.left + cell * i
            if (i == t.picked) {
                fill.color = palette.action
                c.drawRoundRect(x, m.top, x + cell, m.bottom, r, r, fill)
            }
            val name = when (s) {
                Layouts.ZWNJ -> "ZWNJ"
                Layouts.ZWJ -> "ZWJ"
                else -> visible(s)
            }
            val size = if (s.length > 4 || name.length > 2 && s.length == 1) dp(15f) else dp(27f)
            word(c, name, x + cell / 2, m.centerY(), size, if (i == t.picked) palette.onAction else palette.ground, bold, cell - dp(10f))
        }
    }

    private fun popupText(k: Key, second: Boolean, flick: Boolean): String {
        val c = if (second) k.up else k.code
        if (if (second) k.upLiteral else k.literal) return c.toString()
        val s = visible(core.labels(layout, ascii(c).toString())[0])
        // On a flick show the Bangla too, as the finger covers the key.
        return if (flick && layout == Core.PHONETIC && k.shifts) "$s ${visible(core.hints(c.toString())[0])}" else s
    }

    private fun menuBounds(t: Touch, out: RectF): RectF {
        val b = t.now.box
        val cell = cellWidth(t.menu)
        val w = if (t.menu.isEmpty()) max(b.width() + dp(14f), dp(if (t.flick) 74f else 46f))
        else t.menu.size * cell
        var left = if (t.menu.isEmpty()) b.centerX() - w / 2 else b.centerX() - cell * (t.slot + .5f)
        left = min(left, width - side - dp(4f) - w).coerceAtLeast(side + dp(4f))
        val bottom = b.top - dp(4f)
        val top = max(dp(1f), bottom - dp(52f))
        out.set(left, top, left + w, max(bottom, top + dp(42f)))
        return out
    }

    private fun icon(c: Canvas, x: Float, y: Float, color: Int, filled: Boolean = false, build: (Path) -> Unit) {
        line.color = color
        line.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        path.rewind()
        build(path)
        val s = density
        c.save()
        c.translate(x - 12 * s, y - 12 * s)
        c.scale(s, s)
        line.strokeWidth = 1.9f
        c.drawPath(path, line)
        line.strokeWidth = 1.9f * s
        line.style = Paint.Style.STROKE
        c.restore()
    }

    // Icons on a 24 by 24 grid.
    private fun shiftIcon(p: Path) = p.poly(12f, 4f, 4f, 12.5f, 8.2f, 12.5f, 8.2f, 19f, 15.8f, 19f, 15.8f, 12.5f, 20f, 12.5f)

    private fun backspaceIcon(p: Path) {
        p.poly(9f, 5f, 20.5f, 5f, 20.5f, 19f, 9f, 19f, 3f, 12f)
        p.lines(12f, 9.5f, 17f, 14.5f)
        p.lines(17f, 9.5f, 12f, 14.5f)
    }

    private fun enterIcon(p: Path) = when (action) {
        Action.NEW_LINE -> {
            p.lines(19f, 6f, 19f, 13f, 5f, 13f)
            p.lines(9.5f, 8.5f, 5f, 13f, 9.5f, 17.5f)
        }
        Action.SEND -> p.poly(4f, 5f, 20.5f, 12f, 4f, 19f, 6.5f, 12f)
        Action.SEARCH -> {
            p.addCircle(10.5f, 10.5f, 5.5f, Path.Direction.CW)
            p.lines(14.8f, 14.8f, 20f, 20f)
        }
        Action.NEXT -> {
            p.lines(4f, 12f, 16.5f, 12f)
            p.lines(11f, 6.5f, 16.5f, 12f, 11f, 17.5f)
            p.lines(20f, 6f, 20f, 18f)
        }
        Action.DONE -> p.lines(4.5f, 12.5f, 9.5f, 17.5f, 19.5f, 7f)
        Action.GO -> {
            p.lines(4f, 12f, 19f, 12f)
            p.lines(13f, 6f, 19f, 12f, 13f, 18f)
        }
    }

    private fun Path.lines(vararg v: Float) {
        moveTo(v[0], v[1])
        for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1])
    }

    private fun Path.poly(vararg v: Float) {
        lines(*v)
        close()
    }

    companion object {
        /** How far up a finger moves, in dp, to mean the second letter. */
        const val FLICK = 16f
        private const val NUMBER_ROW = .8f
        private const val HOLD = 340L
        private const val REPEAT_AFTER = 380L
        private const val REPEAT_SLOW = 70L
        private const val REPEAT_FAST = 35L
        private const val DOUBLE_TAP = 300L
        private const val NEVER = -DOUBLE_TAP
        private const val FADE = 130L
        private val SPACE_NAMES = listOf("অব্যয় · ফোনেটিক", "প্রভাত", "English")

        private val faces = HashMap<Int, Typeface>()

        private fun typeface(context: Context, weight: Int): Typeface = faces.getOrPut(weight) {
            Typeface.Builder(context.assets, "NotoSansBengali.ttf").setFontVariationSettings("'wght' $weight").build()
                ?: Typeface.DEFAULT
        }

        /** Signs that need a letter get a dotted circle to sit on. Joiners get a name. */
        fun visible(s: String): String = when {
            s.isEmpty() -> s
            s[0] in '\u0981'..'\u0983' || s[0] in '\u09be'..'\u09cd' -> "\u25cc$s"
            else -> s
        }

        private fun mix(a: Int, b: Int, t: Float): Int {
            if (t <= 0f) return a
            fun ch(shift: Int): Int {
                val x = a ushr shift and 0xff
                return (x + ((b ushr shift and 0xff) - x) * t).toInt()
            }
            return Color.rgb(ch(16), ch(8), ch(0))
        }
    }
}
