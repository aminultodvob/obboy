package com.obboy.keyboard

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableString
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/** Shows a line to write and the keys for its next word, and goes on when it is written. */
@SuppressLint("ViewConstructor")
class Drill(private val page: PageActivity, private val lesson: Lesson, layout: Int, from: Int, private val finished: () -> Unit) : LinearLayout(page) {
    /** The line at hand. When the phone is turned the page is made anew, and goes on from here. */
    var at = from.coerceIn(lesson.lines.indices)
        private set
    private var word = 0
    private var wrong = false
    private val line get() = lesson.lines[at]
    private val goal = page.text(28f, bold = true).apply { id = R.id.goal; gravity = Gravity.CENTER; includeFontPadding = true }
    private val keys = Keycaps(page, layout, space = lesson.tip == R.string.tip_space).apply { id = R.id.goal_keys }
    private val note = page.text(15f).apply { gravity = Gravity.CENTER; tag = PageActivity.NOTE }
    val field = EditText(page).apply {
        id = R.id.practice_field
        tag = PageActivity.CARD
        background = page.card(0)
        gravity = Gravity.CENTER
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        minHeight = page.dp(56)
        textSize = 22f
        setHint(R.string.write_here)
        defaultFocusHighlightEnabled = false
    }

    init {
        fun column(vararg parts: Pair<View, Int>) = LinearLayout(page).apply {
            orientation = VERTICAL
            for ((v, top) in parts) addView(v, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = page.dp(top) })
        }
        if (resources.low) {
            // Side by side: a phone lying down has little height above the keyboard.
            goal.textSize = 22f
            addView(column(goal to 0, keys to 2), LayoutParams(0, WRAP_CONTENT, 3f))
            addView(column(field to 6, note to 4), LayoutParams(0, WRAP_CONTENT, 2f).apply { marginStart = page.dp(14) })
        } else addView(column(goal to 0, keys to 4, field to 8, note to 8), LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable) = check(s.toString(), false)
        })
        field.setOnEditorActionListener { v, _, _ ->
            check(v.text.toString(), true)
            true
        }
        show()
    }

    private fun check(text: String, enter: Boolean) {
        if (word == line.size) return
        val n = Lessons.done(line, text, enter)
        wrong = n < 0
        if (n >= 0) word = n
        show()
        if (word == line.size) postDelayed(::next, PAUSE)
    }

    private fun next() {
        if (at == lesson.lines.size - 1) return finished()
        at++
        word = 0
        field.setText("")
        // The keyboard may still be thinking of the last word.
        page.getSystemService(InputMethodManager::class.java).restartInput(field)
        show()
    }

    /** After the page has put on its colours, too. */
    fun show() {
        val p = page.worn
        val all = line.withIndex().joinToString(" ") { it.value.word }
        goal.text = SpannableString(all).apply {
            var from = 0
            for ((i, t) in line.withIndex()) {
                val color = if (i == word) p?.accent else if (i < word) p?.hint else p?.ink
                if (color != null) setSpan(ForegroundColorSpan(color), from, from + t.word.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                from += t.word.length + 1
            }
        }
        val done = word == line.size
        keys.task = if (done) null else line[word]
        note.setText(if (done) R.string.right else if (wrong) R.string.wrong else lesson.tip)
        if (p != null) note.setTextColor(if (done || wrong) p.accent else p.hint)
    }

    /** Opens the keyboard. */
    fun start() {
        field.requestFocus()
        page.getSystemService(InputMethodManager::class.java).showSoftInput(field, 0)
    }

    private companion object {
        const val PAUSE = 650L
    }
}

/** The keys that write a word, drawn like the keyboard's own. One that must be pulled up has an arrow. */
@SuppressLint("ViewConstructor")
private class Keycaps(private val page: PageActivity, private val layout: Int, private val space: Boolean) : View(page) {
    private class Cap(val label: String, val up: String, val wide: Float, val box: RectF = RectF())

    private val core = Core().apply { layout(this@Keycaps.layout) }
    private val board = Layouts.build(layout, Page.LETTERS, Core.TEXT, false).flatten().filter { it.kind == Kind.CHAR }
    private val usual = min(resources.configuration.fontScale, 1.12f) * page.density
    /** A little less where that saves a second row. */
    private var size = usual
    private val icons = Icons(page.density * .62f)
    private val latin = pen(Fonts.LATIN)
    private val bangla = pen(Fonts.BANGLA)
    private var caps: List<Cap> = emptyList()
    private var skin: Skin? = null
    private val ink = Rect()

    private fun pen(file: String) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.get(context, file, 560)
    }

    var task: Task? = null
        set(v) {
            field = v
            caps = v?.keys?.map(::cap).orEmpty() + if (v == null || !space) emptyList() else listOf(Cap(context.getString(R.string.key_space_short), "", 62f))
            contentDescription = v?.let { "${it.word}: ${caps.joinToString { c -> c.up.ifEmpty { c.label } }}" }
            requestLayout()
            invalidate()
        }

    /** What the keyboard shows on the key, and what it gives when it is pulled up. */
    private fun cap(c: Char): Cap {
        fun name(x: Char) = KeyboardView.visible(core.labels(layout, x.toString())[0].ifEmpty { x.toString() })
        val key = board.firstOrNull { it.code == c } ?: return board.first { it.up == c }.let {
            Cap(name(it.code), if (layout == Core.PHONETIC && c == '^') KeyboardView.visible("\u0981") else name(c), 52f)
        }
        return Cap(name(key.code), "", 35f)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val room = MeasureSpec.getSize(widthSpec).toFloat()
        val one = (caps.sumOf { it.wide + 5.0 }.toFloat() - 5) * usual
        size = if (one > room && one * .84f <= room) usual * room / one else usual
        val tall = 44 * size
        val gap = 5 * size
        var y = 0f
        var from = 0
        while (from < caps.size) {
            // As many in a row as fit, each row in the middle.
            var to = from
            var wide = -gap
            while (to < caps.size && (to == from || wide + gap + caps[to].wide * size <= room + 1)) wide += gap + caps[to++].wide * size
            var x = (room - wide) / 2
            for (i in from until to) {
                val c = caps[i]
                c.box.set(x, y + 2, x + c.wide * size, y + tall - 2)
                x += c.wide * size + gap
            }
            from = to
            y += tall + gap
        }
        setMeasuredDimension(room.toInt(), (maxOf(y - gap, 0f) + 4 * page.density).toInt())
    }

    override fun onDraw(c: Canvas) {
        val p = page.worn ?: return
        // Made once for each theme.
        @SuppressLint("DrawAllocation")
        val s = skin?.takeIf { it.p == p.wall } ?: Skin(p.wall, page.density).also { skin = it }
        s.size(width, height)
        for (k in caps) {
            s.key(c, k.box, Skin.Surface.KEY)
            val y = k.box.centerY()
            val plain = k.up.isEmpty()
            word(c, k.label, if (plain) k.box.centerX() else k.box.left + k.box.width() * .3f, y, if (k.wide > 60) 14f else 21f, if (plain) p.ink else p.hint)
            if (plain) continue
            val x = k.box.left + k.box.width() * .7f
            c.save()
            c.rotate(-90f, x, k.box.top + 9 * size)
            icons.draw(c, x, k.box.top + 9 * size, p.accent, build = Icons.forward)
            c.restore()
            word(c, k.up, x, y + 6 * size, 21f, p.accent)
        }
    }

    private fun word(c: Canvas, s: String, x: Float, y: Float, sp: Float, color: Int) {
        val lone = s.startsWith(KeyboardView.SEAT)
        val p = if (lone || s.any { it in '\u0964'..'\u09ff' }) bangla else latin
        p.textSize = sp * size
        p.color = color
        if (!lone) return c.drawText(s, x, y + p.textSize * .34f, p)
        // A lone sign hangs beside its seat: its ink goes in the middle.
        p.textAlign = Paint.Align.LEFT
        p.getTextBounds(s, 0, s.length, ink)
        c.drawText(s, x - ink.exactCenterX(), y + p.textSize * .34f, p)
        p.textAlign = Paint.Align.CENTER
    }
}
