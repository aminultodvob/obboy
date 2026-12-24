package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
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
class KeyboardView(
    context: Context,
    private val core: Core,
    private val listener: Listener,
    private val palette: Palette = Themes.current(context),
) : View(context) {

    interface Listener {
        fun key(code: Char)
        fun text(s: String)
        fun space()
        fun enter()
        fun backspace()
        fun pick(index: Int)
        /** The cursor by one letter. False if it stands at the end. */
        fun moveCursor(forward: Boolean): Boolean
        /** To the next layout, or with -1 to the one before. */
        fun language(step: Int)
        fun openEmoji()
        /** All that the keyboard can do besides typing. */
        fun openTools() = Unit
        fun openClips()
        fun openThemes()
        /** Lets the height be dragged. */
        fun openSize() = Unit
        fun pasteFresh()
        fun closeSearch()
        /** A layout from the core's list, or [Menu.SETTINGS]. */
        fun menu(choice: Int)
        fun nextKeyboard()
        /** In a number field: from the number pad to the person's own letters, and back. */
        fun letters() = Unit
        fun numbers() = Unit
        /** Marks the last [words] words before the cursor. False if that cannot be done here. */
        fun mark(words: Int): Boolean = false
        /** Erases what is marked. */
        fun wipe() = Unit
        /** Starts or stops listening. */
        fun voice() = Unit
        /** Turns autocorrect on or off. */
        fun autocorrect() = Unit
        /** The keys to the left, the right, or 0 for both hands. */
        fun hand(which: Int) = Unit
    }

    object Menu {
        const val SETTINGS = 9
        val ORDER = listOf(Core.PHONETIC, Core.PROBHAT, Core.ENGLISH, SETTINGS)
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
        /** The item chosen before the finger moves. */
        var start = 0
        /** Lines in the menu. Items run left to right, then down. */
        var lines = 1
        /** Its key has already acted; lifting the finger does nothing more. */
        var spent = false
        var chorded = false
        var timer: Runnable? = null
        /** How far it has slid along the space bar. */
        var slide = 0f
        /** Held: the space bar now moves the cursor, last at this place. */
        var steering = false
        var at = x
        /** On Backspace: how many words are marked, or -1 before the first. */
        var marked = -1
        /** When its popup last changed shape. */
        var since = SystemClock.uptimeMillis()
    }

    /** No room for a row of numbers, nor any need of one hand. */
    private val low = resources.low
    private val density = resources.unit
    private fun dp(v: Float) = v * density

    /** For the strip above the keys. */
    private val above = palette.page
    private val skin = Skin(palette, density)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val latin = textPaint(Fonts.LATIN, 470)
    private val latinBold = textPaint(Fonts.LATIN, 590)
    private val bangla = textPaint(Fonts.BANGLA, 500)
    private val banglaBold = textPaint(Fonts.BANGLA, 620)
    private val icons = Icons(density)
    private val rect = RectF()

    private var layout = Core.PHONETIC
    private var field = Core.TEXT
    private var page = Page.LETTERS
    private var shift = Shift.OFF
    private var action = Action.NEW_LINE
    private var candidates: List<String> = emptyList()

    /** The candidates are guesses at the next word: they share the strip with the tools. */
    private var guessing = false

    private enum class Tool { MORE, CLIPS, AUTO, THEMES, SETTINGS, VOICE, GLOBE }

    /** What stands on the strip now, and where its middle is. */
    private var shown: List<Pair<Tool, Float>> = emptyList()

    /** There is a microphone: not in private fields, nor on phones that cannot listen. */
    var hears = false
        set(v) {
            field = v
            layOut()
            invalidate()
        }
    private var voice = Voice.State.OFF
    private var level = 0f
    private var loud = 0f
    private var voiceSince = 0L

    /** 1 leaves room at the right for a left thumb, 2 the other way round. */
    var hand = 0
        set(v) {
            field = if (low) 0 else v
            requestLayout()
            place()
            invalidate()
        }
    val feedback = Feedback(this)
    /** Where each candidate ends, and where the first begins. */
    private var edges = FloatArray(1)
    private var switcher = false
    /** There is no room for it when the phone is on its side. */
    var numberRow = false
        set(v) {
            if (field == (v && !low)) return
            field = v && !low
            requestLayout()
            rebuild()
        }
    var languageKey = false
    /** Height of the keys against the usual. */
    var tallness = 1f
        set(v) {
            field = v
            requestLayout()
        }
    /** The keys' height in pixels at 100 percent, and the most percent this screen has room for. */
    var usual = 1f
        private set
    val tallest get() = (room / usual * 100).toInt().coerceIn(100, SizeView.TALLEST)
    private var room = 1f
    /** For eyes that need it. */
    var large = false
        set(v) {
            field = v
            layOut()
            invalidate()
        }
    private val wordSize get() = dp(if (large) WORD * 1.15f else WORD)

    /** Offered with one tap, in place of anything else, until the person types: [words], or a [picture] and what it is. */
    data class Fresh(val words: String, val picture: Bitmap? = null, val icon: (Path.() -> Unit)? = null)

    /** Something copied, or a picture of the screen taken, a moment ago. */
    var fresh: Fresh? = null
        set(v) {
            if (field == v) return
            field = v
            offered = v != null
            layOut()
            invalidate()
        }
    private var offered = false
    private val chip = RectF()
    /** What the tools leave free. */
    private val middle = RectF()
    /** False where only one layout makes sense, as in an address. */
    var slides = false

    /** The layout behind the letters key of the number pad. */
    var home = Core.PHONETIC
        set(v) {
            field = v
            invalidate()
        }
    private var languageMenu: List<String> = emptyList()

    private var rows: List<List<Key>> = emptyList()
    private var keys: List<Key> = emptyList()
    private val touches = LinkedHashMap<Int, Touch>()
    private val fading = HashMap<Key, Long>()
    private var stripDown = -1
    private var aimed: Aim? = null
    private var lastShiftTap = NEVER
    /** When the layout last changed. The new letters fade in. */
    private var turned = NEVER
    private var fade = 1f

    private var side = 0f
    private var foot = 0f
    private val strip = dp(46f)
    private var area = 0f

    private val reader by lazy { context.getSystemService(android.view.accessibility.AccessibilityManager::class.java) }
    private val nodes by lazy { KeyNodes(this, ::items) }
    private val signNames by lazy { resources.getStringArray(R.array.sign_names).associate { it.substringBefore('|') to it.substringAfter('|') } }

    init {
        isHapticFeedbackEnabled = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        rebuild()
    }

    private fun textPaint(file: String, weight: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.get(context, file, weight)
    }

    // ---- State from the service ----

    fun setLanguageMenu(items: List<String>) {
        languageMenu = items
    }

    /** A new field: forget fingers and pages left over from the last one. */
    fun startField(layout: Int, field: Int, action: Action, capital: Boolean) {
        cancelAll()
        page = Page.LETTERS
        this.layout = layout
        this.field = field
        this.action = action
        shift = if (capital) Shift.AUTO else Shift.OFF
        candidates = emptyList()
        guessing = false
        offered = fresh != null
        rebuild()
    }

    fun update(layout: Int, capital: Boolean, candidates: List<String>, next: Boolean = false) {
        said = null
        val auto = if (capital) Shift.AUTO else Shift.OFF
        val newShift = if (shift == Shift.OFF || shift == Shift.AUTO) auto else shift
        this.candidates = candidates
        guessing = next && candidates.isNotEmpty()
        layOut()
        if (layout != this.layout || newShift != shift) {
            if (layout != this.layout) {
                page = Page.LETTERS
                turned = SystemClock.uptimeMillis()
            }
            this.layout = layout
            shift = newShift
            rebuild()
        } else {
            refreshHints()
            invalidate()
        }
    }

    /** What the microphone is doing. [level] is how loud it hears, 0 to 1. */
    fun hear(state: Voice.State, level: Float) {
        if (state != voice) {
            // A trouble stands there for a moment, then the strip is its own again.
            removeCallbacks(calm)
            if (state != Voice.State.OFF && !state.hearing) postDelayed(calm, NOTICE)
            voiceSince = SystemClock.uptimeMillis()
            loud = 0f
        }
        voice = state
        this.level = level
        invalidate()
    }

    /** Whether the space bar puts words right. Null where nothing is corrected, and there is no button for it. */
    var corrects: Boolean? = null
        set(v) {
            if (field == v) return
            field = v
            layOut()
            invalidate()
        }

    /** A word about what a tap in the strip did. It gives way to typing. */
    fun say(what: Int) {
        said = resources.getString(what)
        removeCallbacks(hush)
        postDelayed(hush, SAID)
        invalidate()
        if (reader.isEnabled) nodes.changed()
    }

    private var said: String? = null
    private val hush = Runnable {
        said = null
        invalidate()
    }

    private val calm = Runnable { hear(Voice.State.OFF, 0f) }
    private val Voice.State.hearing get() = this == Voice.State.STARTING || this == Voice.State.LISTENING

    fun showSwitcher(visible: Boolean) {
        switcher = visible
        layOut()
        invalidate()
    }

    // ---- Keys and sizes ----

    private fun rebuild() {
        val shape = Layouts.build(layout, page, field, numberRow, languageKey, slides, banglaDigits = core.labels(layout, "1")[0] != "1")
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
            k.label = when {
                k.literal -> k.code.toString()
                // Avro's key says ^, as on a computer. The preview over the finger shows the sign it writes.
                page != Page.LETTERS && k.code == '^' -> "^"
                else -> visible(labels[i])
            }
            k.hint = hintFor(k, hints[i])
        }
        refreshHints()
        place()
        invalidate()
        if (reader.isEnabled) nodes.changed()
    }

    private fun hintFor(k: Key, other: String): String = when {
        // In Probhat the second letter belongs to the key. Everywhere else the signs can go.
        clean && !(layout == Core.PROBHAT && k.shifts) -> ""
        k.up == '\u0000' || k.label == k.up.toString() -> ""
        // Flicking to a capital needs no hint. The symbol under a long press does.
        layout != Core.PROBHAT && k.shifts -> k.hold.lastOrNull().orEmpty()
        k.up == k.code -> k.code.toString()
        layout == Core.PROBHAT && k.shifts -> visible(other)
        k.upText != null -> k.upText
        k.up == '^' -> visible("\u0981")
        !k.shifts -> visible(k.up.toString())
        else -> ""
    }

    /** Small signs in the corners: 0 as the theme has it, 1 always, 2 never. */
    var signs = 0
        set(v) {
            if (field == v) return
            field = v
            rebuild()
        }

    /** A calm theme leaves the letters bare. The symbol pages keep their corners: nobody knows those by heart. */
    private val clean get() = signs == 2 || signs == 0 && palette.calm && page == Page.LETTERS && layout != Core.NUMBER

    private fun ascii(c: Char) = if (c in ' '..'~') c else ' '

    /** The emoji search box takes over the strip while it is not null. */
    var search: Search? = null
        set(v) {
            field = v
            invalidate()
        }

    class Search(val query: String, val results: List<Emoji>)

    /** Off unless asked for: phonetic keys show the Bangla they would produce next, not their symbol. */
    var living = false

    private fun refreshHints() {
        if (!living || layout != Core.PHONETIC || page != Page.LETTERS) return
        val letters = keys.filter { it.shifts }
        val upper = shift != Shift.OFF
        val hints = core.hints(String(CharArray(letters.size) { if (upper) letters[it].up else letters[it].code }))
        letters.forEachIndexed { i, k -> k.hint = visible(hints[i]) }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val m = resources.displayMetrics
        // Never more than about 47% of the screen, 55% when it is on its side.
        val most = m.heightPixels * (if (low) .55f else .47f) - strip
        val lines = if (numberRow) 4 + NUMBER_ROW else 4f
        // The owner of the phone may go beyond that, but the app must stay visible.
        usual = min(dp(54f) * lines, most)
        room = m.heightPixels * .62f - strip
        area = min(usual * tallness, room)
        val height = strip + area + dp(4f) + foot
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), height.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = place()

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val (bottom, edge) = Insets.of(insets)
        if (bottom != foot || edge != side) {
            foot = bottom
            side = edge
            requestLayout()
            place()
        }
        return insets
    }

    private fun place() {
        layOut()
        if (width == 0 || area == 0f) return
        skin.size(width, height, strip, strip + area)
        val left = side + dp(4f) + if (hand == 2) spare else 0f
        val total = width - 2 * (side + dp(4f)) - spare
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
                k.box.set(x + dp(2.75f), y + dp(3.5f), x + w - dp(2.75f), y + rowHeight - dp(3.5f))
                x += w
            }
            y += rowHeight
        }
    }

    /** The room beside the keys when they stand to one side. On a tablet they are as wide as a phone, for no thumb reaches further. */
    private val spare get() = if (hand == 0) 0f else (width - 2 * side).let { max(it * .19f, it - dp(HAND)) }

    /** What the buttons take of that room, next to the keys, and the middle of it. */
    private val beside get() = min(spare, dp(88f))
    private val besideX get() = if (hand == 2) stripFrom + beside / 2 + dp(2f) else stripTo - beside / 2 - dp(2f)

    /** The strip stays above the keys and their buttons. */
    private val stripFrom get() = side + if (hand == 2) spare - beside else 0f
    private val stripTo get() = width - side - if (hand == 1) spare - beside else 0f

    /**
     * The key meant by a finger. Near an edge, the letter more likely to come next wins, though
     * nothing is drawn differently. The middle of a key is always that key.
     */
    fun aim(x: Float, y: Float): Key? {
        val nearest = keyAt(x, y) ?: return null
        if (Feel.likely.now == 0 || page != Page.LETTERS || !nearest.shifts) return nearest
        val b = nearest.hit
        val inX = abs(x - b.centerX()) / b.width()
        val inY = abs(y - b.centerY()) / b.height()
        if (max(inX, inY) < CORE) return nearest
        // Fingers land around the middle of a key; how far off says how unlikely it was the one.
        val around = keys.filter {
            it.shifts && abs(it.hit.centerX() - x) < it.hit.width() && abs(it.hit.centerY() - y) < it.hit.height()
        }
        if (nearest !in around) return nearest
        val chance = core.unlikely(String(CharArray(around.size) { around[it].code }))
        if (chance[around.indexOf(nearest)] == null) return nearest
        val wide = dp(Feel.spread.now.toFloat())
        return around.indices.filter { chance[it] != null }.minByOrNull {
            val dx = (x - around[it].hit.centerX()) / wide
            val dy = (y - around[it].hit.centerY()) / wide
            (dx * dx + dy * dy) / 2 + min(chance[it]!!, RAREST) / 16f * LN2 * Feel.likely.now / 100f
        }?.let(around::get) ?: nearest
    }

    /** The nearest key, so gaps and edges still type. */
    fun keyAt(x: Float, y: Float): Key? {
        if (area == 0f) return null
        val row = rows.firstOrNull { y < it[0].hit.bottom } ?: rows.last()
        return row.filter { it.kind != Kind.GAP }.minByOrNull { max(it.hit.left - x, x - it.hit.right) }
    }

    // ---- TalkBack ----

    override fun getAccessibilityNodeProvider() = nodes

    override fun dispatchHoverEvent(e: MotionEvent): Boolean {
        if (!reader.isTouchExplorationEnabled) return super.dispatchHoverEvent(e)
        val leaving = e.actionMasked == MotionEvent.ACTION_HOVER_EXIT
        nodes.hover(if (leaving) NO_ID else items().minByOrNull { away(it.place, e.x, e.y) }?.id ?: NO_ID)
        return true
    }

    private fun away(r: RectF, x: Float, y: Float) =
        max(0f, max(r.left - x, x - r.right)) + max(0f, max(r.top - y, y - r.bottom))

    private fun items(): List<KeyNodes.Item> {
        val all = ArrayList<KeyNodes.Item>()
        val half = dp(TOOL) / 2
        fun add(id: Int, name: String, place: RectF, isKey: Boolean = false, more: List<String> = emptyList(), tap: (String?) -> Unit) =
            all.add(KeyNodes.Item(id, name, place, isKey, more, tap))
        if (voice.hearing) {
            add(1, resources.getString(R.string.voice_stop), RectF(0f, 0f, width.toFloat(), strip)) { listener.voice() }
        } else if (search == null) {
            shown.forEach { (t, x) ->
                add(10 + t.ordinal, resources.getString(toolName(t)), RectF(x - half, 0f, x + half, strip)) { tapTool(t) }
            }
            if (freshShown) fresh?.let { f ->
                add(2, if (f.picture == null && f.icon == null) resources.getString(R.string.paste, f.words) else f.words, RectF(chip)) { listener.pasteFresh() }
            }
            if (!tooling) candidates.forEachIndexed { i, s ->
                add(30 + i, s, RectF(edges[i], 0f, edges[i + 1], strip)) { listener.pick(i) }
            }
        } else {
            add(3, resources.getString(R.string.back), RectF(0f, 0f, resultsLeft(), strip)) { listener.closeSearch() }
            search?.results?.forEachIndexed { i, e ->
                val left = resultsLeft() + resultCell * i
                if (left + resultCell < stripTo) add(30 + i, e.base, RectF(left, 0f, left + resultCell, strip)) { listener.pick(i) }
            }
        }
        if (spare > 0f) Beside.entries.forEachIndexed { i, b ->
            val top = strip + area / Beside.entries.size * i
            add(4 + i, resources.getString(b.title), RectF(besideX - beside / 2, top, besideX + beside / 2, top + area / Beside.entries.size)) { act(b) }
        }
        val upper = shift != Shift.OFF
        keys.forEachIndexed { i, k ->
            val more = if (k.kind != Kind.CHAR) emptyList() else k.hold + conjuncts(k, upper)
            add(100 + i, spoken(k), k.hit, isKey = true, more = more) { s -> if (s == null) act(k) else listener.text(s) }
        }
        return all
    }

    private fun toolName(t: Tool) = when (t) {
        Tool.MORE -> R.string.tools
        Tool.CLIPS -> R.string.clips
        Tool.AUTO -> if (corrects == true) R.string.smart_turn_off else R.string.smart_turn_on
        Tool.THEMES -> R.string.themes
        Tool.SETTINGS -> R.string.settings
        Tool.VOICE -> R.string.voice
        Tool.GLOBE -> R.string.next_keyboard
    }

    /** A tap without a finger. */
    private fun act(k: Key) {
        feedback.key(k.kind)
        when (k.kind) {
            Kind.BACKSPACE -> listener.backspace()
            Kind.SHIFT -> tapShift()
            else -> press(Touch(k, k.hit.centerX(), k.hit.centerY(), shift != Shift.OFF))
        }
    }

    /** What a key is called. A phonetic key also says the Bangla it would write next. */
    private fun spoken(k: Key): String = when (k.kind) {
        Kind.CHAR -> if (k.code == Layouts.TAB) resources.getString(R.string.key_tab)
        else if (k.code == Layouts.ZWNJ[0]) resources.getString(R.string.key_split)
        else if (k.code == ' ') resources.getString(R.string.key_blank)
        else {
            val sign = k.label.removePrefix(SEAT)
            val name = signNames[sign] ?: sign
            if (layout == Core.PHONETIC && k.shifts && page == Page.LETTERS) {
                val next = core.hints((if (shift != Shift.OFF) k.up else k.code).toString())[0]
                "$name, ${signNames[next] ?: next}"
            } else name
        }
        Kind.SHIFT -> resources.getString(
            when (shift) {
                Shift.OFF -> R.string.key_shift
                Shift.LOCKED -> R.string.key_shift_locked
                else -> R.string.key_shift_on
            },
        )
        Kind.BACKSPACE -> resources.getString(R.string.erase)
        Kind.SPACE -> if (layout == Core.NUMBER) resources.getString(R.string.key_blank) else resources.getString(R.string.key_space, LAYOUT_NAMES[layout])
        Kind.ENTER -> resources.getString(
            when (action) {
                Action.NEW_LINE -> R.string.enter_line
                Action.SEND -> R.string.enter_send
                Action.SEARCH -> R.string.enter_search
                Action.NEXT -> R.string.enter_next
                Action.DONE -> R.string.done
                Action.GO -> R.string.enter_go
            },
        )
        Kind.EMOJI -> resources.getString(R.string.emoji)
        Kind.LANGUAGE -> resources.getString(R.string.key_language)
        Kind.PAGE -> resources.getString(when (k.page) { Page.LETTERS -> R.string.key_letters; Page.PAD -> R.string.key_pad; else -> R.string.key_symbols })
        Kind.GAP -> ""
    }

    /** For tests. */
    fun allLabels() = keys.flatMap { listOf(it.label, it.hint) }

    /** For tests: the middle of what an open menu offers. */
    fun findInMenu(s: String): Pair<Float, Float>? {
        val t = touches.values.firstOrNull { s in it.menu } ?: return null
        val m = menuBounds(t, RectF())
        val columns = t.menu.size / t.lines
        val i = t.menu.indexOf(s)
        return m.left + m.width() / columns * (i % columns + .5f) to m.top + m.height() / t.lines * (i / columns + .5f)
    }

    /** For tests: the middles of the buttons in the strip, from the left. */
    fun toolPlaces() = shown.map { it.second }

    /** For tests: the middle of what is offered for one tap, or null if nothing is. */
    fun chipPlace(): Pair<Float, Float>? = if (freshShown) chip.centerX() to chip.centerY() else null

    /** For tests. */
    fun findKey(match: (Key) -> Boolean): Key? = keys.firstOrNull(match)

    // ---- Touch ----

    @SuppressLint("ClickableViewAccessibility") // TalkBack taps through KeyNodes.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_MOVE -> for (p in 0 until e.pointerCount) move(e.getPointerId(p), e.getX(p), e.getY(p))
            MotionEvent.ACTION_POINTER_UP -> lift(e, i)
            MotionEvent.ACTION_UP -> {
                lift(e, i)
                if (stripDown >= 0) tapStrip(e.x, e.y)
            }
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    /** A quick flick may end before any move is reported, so where the finger left counts too. */
    private fun lift(e: MotionEvent, i: Int) {
        move(e.getPointerId(i), e.getX(i), e.getY(i))
        up(e.getPointerId(i))
    }

    private fun down(id: Int, x: Float, y: Float) {
        // Real two-thumb typing: a new finger settles the letter under the last one, in order.
        touches.entries.filter { it.value.key.kind != Kind.SHIFT && it.value.key.kind != Kind.BACKSPACE }
            .map { it.key }.forEach(::up)
        if (y < strip) {
            stripDown = id
            aimed = aimStrip(x, y)
            invalidate()
            return
        }
        if (spare > 0f && y > strip && abs(x - besideX) < beside / 2) {
            pressed = Beside.entries[((y - strip) / (area / Beside.entries.size)).toInt().coerceIn(Beside.entries.indices)]
            stripDown = id
            invalidate()
            return
        }
        val held = touches.values.firstOrNull { it.key.kind == Kind.SHIFT }
        held?.chorded = true
        val key = aim(x, y) ?: return
        val t = Touch(key, x, y, held != null || shift != Shift.OFF)
        touches[id] = t
        // From here on the words matter more.
        if (offered && key.kind != Kind.PAGE) {
            offered = false
            layOut()
        }
        fading.remove(key)
        feedback.key(key.kind)
        when (key.kind) {
            Kind.BACKSPACE -> {
                t.spent = true
                listener.backspace()
                // Erasing an empty search box closes it. The finger is then no longer on a key.
                if (touches[id] === t) repeat(t)
            }
            Kind.SHIFT -> tapShift()
            Kind.SPACE -> t.timer = Runnable {
                t.steering = true
                t.slide = 0f
                feedback.hold()
                invalidate()
            }.also { postDelayed(it, Feel.hold.now.toLong()) }
            // The layout in use comes first, so a hold that ends where it began changes nothing.
            Kind.LANGUAGE -> hold(t, languageMenu.sortedBy { Menu.ORDER[languageMenu.indexOf(it)] != layout })
            else -> if (key.hold.isNotEmpty() || key.shifts && layout != Core.ENGLISH) hold(t, key.hold)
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
        t.timer = Runnable {
            // Asked for only now, so that a plain tap does not pay for it.
            val all = if (t.key.kind == Kind.CHAR && t.key.lines == 1) items + conjuncts(t) else items
            if (all.isEmpty()) return@Runnable
            openMenu(t, all)
            feedback.hold()
            invalidate()
        }.also { postDelayed(it, Feel.hold.now.toLong()) }
    }

    private fun conjuncts(t: Touch) = conjuncts(t.key, t.shift)

    private fun conjuncts(k: Key, up: Boolean): List<String> =
        if (!k.shifts || page != Page.LETTERS || layout == Core.ENGLISH || layout == Core.NUMBER) emptyList()
        else core.conjuncts(layout, if (up) k.up else k.code)

    /**
     * The first item goes right over the finger, so lifting picks it. The others go to its right
     * while there is room, then to its left.
     */
    private fun openMenu(t: Touch, items: List<String>) {
        if (t.key.lines > 1) {
            // Laid out by hand, with the usual choice near the end of the last line.
            t.menu = items
            t.lines = t.key.lines
            t.start = items.lastIndex - 1
            t.slot = items.size / t.lines - 2
            t.picked = t.start
            t.since = SystemClock.uptimeMillis()
            return
        }
        val cell = cellWidth(items)
        val toTheRight = ((width - side - dp(4f) - t.key.box.centerX() - cell / 2) / cell).toInt()
        val right = toTheRight.coerceIn(0, items.lastIndex)
        t.menu = items.drop(1 + right).reversed() + items.take(1 + right)
        t.slot = items.lastIndex - right
        t.start = t.slot
        t.picked = t.slot
        t.since = SystemClock.uptimeMillis()
    }

    private fun cellWidth(items: List<String>) = dp(if (items.any { it.length > 4 }) 80f else 48f)

    private fun move(id: Int, x: Float, y: Float) {
        val t = touches[id] ?: return
        if (t.menu.isNotEmpty()) {
            val m = menuBounds(t, rect)
            val columns = t.menu.size / t.lines
            val col = ((x - m.left) / (m.width() / columns)).toInt().coerceIn(0, columns - 1)
            val row = ((y - m.top) / (m.height() / t.lines)).toInt().coerceIn(0, t.lines - 1)
            val i = row * columns + col
            // A finger resting on the key's edge has not chosen anything else yet.
            val moved = abs(x - t.x) > dp(10f) || t.y - y > dp(10f) || t.picked != t.start
            if (moved && i != t.picked) {
                t.picked = i
                invalidate()
            }
            return
        }
        if (t.steering) return steer(t, x)
        if (t.key.kind == Kind.SPACE) t.at = x
        if (t.key.kind == Kind.SPACE && slides && layout != Core.NUMBER) {
            val before = switches(t)
            t.slide = x - t.x
            if (abs(t.slide) > dp(10f)) stop(t)
            if (switches(t) != before) feedback.tap()
            invalidate()
            return
        }
        if (t.key.kind == Kind.BACKSPACE) return markWords(t, x)
        if (t.spent || t.key.kind != Kind.CHAR) return
        val flick = t.key.up != '\u0000' && t.y - y > dp(Feel.flick.now.toFloat()) && t.y - y > abs(x - t.x)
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

    /** Sliding left from Backspace marks whole words. Sliding back lets go of them. */
    private fun markWords(t: Touch, x: Float) {
        val step = dp(Feel.wipe.now.toFloat())
        val n = max(0, ((t.x - x) / step).toInt())
        if (n == t.marked || t.marked < 0 && n == 0) return
        if (!listener.mark(n)) return
        stop(t)
        t.marked = n
        feedback.tick()
        invalidate()
    }

    private fun steer(t: Touch, x: Float) {
        val step = dp(Feel.steer.now.toFloat())
        while (abs(x - t.at) >= step) {
            val forward = x > t.at
            t.at += if (forward) step else -step
            if (listener.moveCursor(forward)) feedback.tick()
        }
    }

    private fun switches(t: Touch) = abs(t.slide) > dp(Feel.slide.now.toFloat())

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
        if (t.marked >= 0) return listener.wipe()
        if (t.spent || t.steering) return
        if (t.menu.isNotEmpty()) {
            if (t.key.kind == Kind.LANGUAGE) listener.menu(Menu.ORDER[languageMenu.indexOf(t.menu[t.picked])]) else listener.text(t.menu[t.picked])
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
                if (if (second) k.upLiteral else k.literal) listener.text(k.upText?.takeIf { second } ?: c.toString()) else listener.key(c)
                if (once && shift == Shift.OFF) rebuild()
            }
            Kind.SPACE -> if (switches(t)) listener.language(if (t.slide > 0) -1 else 1) else listener.space()
            Kind.ENTER -> listener.enter()
            Kind.EMOJI -> listener.openEmoji()
            Kind.LANGUAGE -> listener.language(1)
            Kind.PAGE -> when {
                k.page == Page.LETTERS && layout == Core.NUMBER -> listener.letters()
                k.page == Page.PAD && layout != Core.NUMBER -> listener.numbers()
                else -> {
                    page = if (k.page == Page.PAD) Page.LETTERS else k.page
                    rebuild()
                }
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
        touches.values.forEach {
            stop(it)
            if (it.marked > 0) listener.mark(0)
        }
        touches.clear()
        fading.clear()
        stripDown = -1
        aimed = null
        pressed = null
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAll()
        super.onDetachedFromWindow()
    }

    /** What a finger came down on in the strip. [act] finds it again, for the strip may have changed since. False if it is gone. */
    private class Aim(val place: RectF, val act: () -> Boolean)

    private fun aimStrip(x: Float, y: Float): Aim? {
        fun yes(act: () -> Unit) = true.also { act() }
        fun span(left: Float, right: Float) = RectF(left, 0f, right, strip)
        search?.let { s ->
            if (x < stripFrom + dp(36f)) return Aim(span(0f, stripFrom + dp(36f))) { search != null && yes(listener::closeSearch) }
            val n = ((x - resultsLeft()) / resultCell).toInt()
            val e = s.results.getOrNull(n).takeIf { x > resultsLeft() } ?: return null
            val left = resultsLeft() + resultCell * n
            return Aim(span(left, left + resultCell)) {
                val now = search?.results?.indexOfFirst { it.base == e.base } ?: -1
                now >= 0 && yes { listener.pick(now) }
            }
        }
        if (voice.hearing) return Aim(span(0f, width.toFloat())) { voice.hearing && yes(listener::voice) }
        val half = dp(TOOL) / 2
        shown.minByOrNull { abs(x - it.second) }?.takeIf { abs(x - it.second) < half }?.let { (t, at) ->
            return Aim(span(at - half, at + half)) { shown.any { it.first == t } && yes { tapTool(t) } }
        }
        if (freshShown && chip.contains(x, y)) {
            val what = fresh
            return Aim(RectF(chip)) { freshShown && fresh == what && yes(listener::pasteFresh) }
        }
        if (tooling) return null
        val i = edges.indexOfFirst { x < it } - 1
        val word = candidates.getOrNull(i) ?: return null
        return Aim(span(edges[i], edges[i + 1])) {
            val now = if (tooling || search != null) -1 else candidates.indexOf(word)
            now >= 0 && yes { listener.pick(now) }
        }
    }

    /** What was touched, not what is there now: words come and go while the finger is down. */
    private fun tapStrip(x: Float, y: Float) {
        val a = aimed
        val b = pressed
        stripDown = -1
        aimed = null
        pressed = null
        invalidate()
        if (b != null) {
            // Sliding onto the keys takes this one back too.
            if (abs(x - besideX) > beside / 2 + dp(SLACK)) return
            feedback.tap()
            return act(b)
        }
        // Sliding off takes the tap back.
        if (a == null || y > strip || x < a.place.left - dp(SLACK) || x > a.place.right + dp(SLACK)) return
        if (a.act()) feedback.tap()
    }

    private fun tapTool(t: Tool) {
        when (t) {
            Tool.MORE -> listener.openTools()
            Tool.CLIPS -> listener.openClips()
            Tool.AUTO -> listener.autocorrect()
            Tool.THEMES -> listener.openThemes()
            Tool.SETTINGS -> listener.menu(Menu.SETTINGS)
            Tool.VOICE -> listener.voice()
            Tool.GLOBE -> listener.nextKeyboard()
        }
    }

    /** In the room beside the narrow keys, from the top. */
    private enum class Beside(val title: Int) { WIDE(R.string.hand_both), OTHER(R.string.hand_other), SIZE(R.string.size) }
    private var pressed: Beside? = null

    private fun act(b: Beside) = when (b) {
        Beside.WIDE -> listener.hand(0)
        Beside.OTHER -> listener.hand(3 - hand)
        Beside.SIZE -> listener.openSize()
    }

    private val tooling get() = candidates.isEmpty() || offered
    private val freshShown get() = tooling && fresh != null && chip.width() > 0f

    /** Tools, or words between two tools, or words alone. Longer words get more room. */
    private fun layOut() {
        val cell = dp(TOOL)
        val tools = tooling
        val leading = when {
            // Something to paste needs the room more.
            tools -> listOfNotNull(Tool.MORE, Tool.CLIPS, Tool.AUTO.takeIf { fresh == null && corrects != null })
            guessing -> listOf(Tool.MORE)
            else -> emptyList()
        }
        val end = listOfNotNull(
            Tool.THEMES.takeIf { tools && fresh == null }, Tool.SETTINGS.takeIf { tools && fresh == null },
            Tool.VOICE.takeIf { hears && (tools || guessing) }, Tool.GLOBE.takeIf { switcher },
        )
        val edge = dp(2f)
        // On a very narrow screen the themes give way. They are in the settings too.
        val most = ((stripTo - stripFrom - 2 * edge) / cell).toInt()
        val trailing = if (width > 0 && leading.size + end.size > most) end - Tool.THEMES else end
        shown = leading.mapIndexed { i, t -> t to stripFrom + edge + cell * (i + .5f) } +
            trailing.mapIndexed { i, t -> t to stripTo - edge - cell * (trailing.size - i - .5f) }
        val left = stripFrom + if (leading.isEmpty()) 0f else edge + cell * leading.size
        val right = stripTo - if (trailing.isEmpty()) 0f else edge + cell * trailing.size
        middle.set(left, 0f, right, strip)
        val wide = candidates.mapIndexed { i, s ->
            face(s, i == 0 && !guessing).run {
                textSize = wordSize
                max(measureText(s), dp(18f)) + dp(18f)
            }
        }
        val room = right - left
        val sum = wide.sum()
        edges = FloatArray(candidates.size + 1)
        edges[0] = left
        wide.forEachIndexed { i, w ->
            edges[i + 1] = edges[i] + if (sum > room) w * room / sum else w + (room - sum) / wide.size
        }
    }

    // ---- Drawing ----

    override fun onDraw(c: Canvas) {
        skin.ground(c)
        drawStrip(c)
        drawBeside(c)
        val now = SystemClock.uptimeMillis()
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        val turn = now - turned
        fade = if (moving && turn < TURN) turn / TURN.toFloat() else 1f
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
        var again = fading.isNotEmpty() || fade < 1f
        for (t in touches.values) {
            val open = if (moving) min(1f, (now - t.since) / POP.toFloat()) else 1f
            again = again || open < 1f
            drawPopup(c, t, 1f - (1f - open) * (1f - open))
        }
        if (again && moving) postInvalidateOnAnimation()
    }

    /** Keys are rebuilt when shift or the page changes, so compare place and meaning. */
    private fun Key.sameAs(o: Key) = this === o || (kind == o.kind && code == o.code && page == o.page && hit == o.hit)

    private fun drawStrip(c: Canvas) {
        val y = strip / 2 + dp(2f)
        search?.let { return drawSearch(c, y, it) }
        if (voice != Voice.State.OFF) return drawVoice(c, y)
        said?.let { return word(c, it, (stripFrom + stripTo) / 2, y, dp(15.5f), above.ink, true, stripTo - stripFrom - dp(24f)) }
        if (!tooling) candidates.forEachIndexed { i, s ->
            val first = i == 0 && !guessing
            val x = (edges[i] + edges[i + 1]) / 2
            word(c, s, x, y, wordSize, if (first) above.accent else above.quiet, first, edges[i + 1] - edges[i] - dp(10f))
            if (i > 0) {
                fill.shader = null
                fill.color = above.hint
                fill.alpha = 70
                c.drawRect(edges[i] - density / 2, y - dp(9f), edges[i] + density / 2, y + dp(9f), fill)
            }
        }
        for ((t, x) in shown) {
            val icon = when (t) {
                Tool.MORE -> Icons.more
                Tool.CLIPS -> Icons.clipboard
                Tool.AUTO -> if (corrects == true) Icons.corrects else Icons.exact
                Tool.THEMES -> Icons.palette
                Tool.SETTINGS -> Icons.sliders
                Tool.VOICE -> Icons.microphone
                Tool.GLOBE -> Icons.globe
            }
            icons.draw(c, x, y, if (t == Tool.AUTO && corrects == true) above.accent else above.quiet, build = icon)
        }
        chip.setEmpty()
        if (tooling) fresh?.let { drawChip(c, y, it) }
    }

    /** The strip while the phone listens: what to do, how loud it hears, and a tap to stop. */
    private fun drawVoice(c: Canvas, y: Float) {
        val x = stripTo - dp(2f + TOOL / 2)
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        fill.shader = null
        if (voice.hearing) {
            // Rises at once, falls slowly, as a meter does.
            loud = max(level, loud - .04f)
            fill.color = above.accent
            fill.alpha = 60
            c.drawCircle(x, y, dp(16f) + dp(5f) * if (moving) loud else 0f, fill)
            fill.color = above.action
            c.drawCircle(x, y, dp(16f), fill)
            icons.draw(c, x, y, above.onAction, scale = .85f, build = Icons.microphone)
        } else {
            icons.draw(c, x, y, above.hint, build = Icons.microphone)
        }
        val left = stripFrom + dp(10f)
        val right = x - dp(30f)
        val text = resources.getString(
            when (voice) {
                Voice.State.STARTING -> R.string.voice_wait
                Voice.State.LISTENING -> if (layout == Core.ENGLISH) R.string.voice_english else R.string.voice_bangla
                Voice.State.SILENT -> R.string.voice_silent
                Voice.State.OFFLINE -> R.string.voice_offline
                Voice.State.NO_LANGUAGE -> R.string.voice_no_language
                Voice.State.NOT_ALLOWED -> R.string.voice_not_allowed
                else -> R.string.voice_failed
            },
        )
        if (voice != Voice.State.LISTENING) {
            word(c, text, (left + right) / 2, y, dp(15.5f), above.ink, false, right - left)
            return
        }
        // The words stand between two rows of bars that move with the voice.
        val room = (right - left) * .56f
        val wide = min(room, face(text, true).run { textSize = dp(15.5f); measureText(text) })
        val middle = (left + right) / 2
        word(c, text, middle, y, dp(15.5f), above.accent, true, room)
        fill.color = above.accent
        val time = (SystemClock.uptimeMillis() - voiceSince) / 1000f
        for (i in 0 until BARS) {
            val swing = if (moving) .5f + .5f * kotlin.math.sin(time * 9f + i * 1.3f) else .6f
            val h = dp(2f) + dp(9f) * loud * swing * (1f - i / (BARS + 1f))
            val off = wide / 2 + dp(12f) + dp(6f) * i
            for (at in floatArrayOf(middle - off, middle + off)) {
                if (at > left && at < right) c.drawRoundRect(at - dp(1.2f), y - h, at + dp(1.2f), y + h, dp(1.2f), dp(1.2f), fill)
            }
        }
        if (moving) postInvalidateOnAnimation()
    }

    /** Three round buttons in the room beside the keys. */
    private fun drawBeside(c: Canvas) {
        if (spare == 0f) return
        val each = area / Beside.entries.size
        val r = min(dp(21f), min(beside / 2 - dp(5f), each / 2 - dp(4f)))
        Beside.entries.forEachIndexed { i, b ->
            val y = strip + each * (i + .5f)
            rect.set(besideX - r, y - r, besideX + r, y + r)
            skin.round(c, rect, if (pressed == b) 1f else 0f)
            icons.draw(
                c, besideX, y, palette.quiet, scale = r / dp(21f),
                build = when (b) {
                    Beside.WIDE -> Icons.expand
                    Beside.OTHER -> if (hand == 2) Icons.back else Icons.forward
                    Beside.SIZE -> Icons.height
                },
            )
        }
    }

    private val boxWidth get() = min(dp(124f), (stripTo - stripFrom) * .36f)
    private fun resultsLeft() = stripFrom + dp(36f) + boxWidth + dp(6f)
    private val resultCell = dp(41f)
    private val searchHint = resources.getString(R.string.emoji_search)

    /** A way back, what is typed, and what it finds, best first. */
    private fun drawSearch(c: Canvas, y: Float, s: Search) {
        icons.draw(c, stripFrom + dp(18f), y, above.quiet, build = Icons.back)
        val left = stripFrom + dp(36f)
        val h = dp(17f)
        fill.shader = null
        fill.color = above.chosen
        c.drawRoundRect(left, y - h, left + boxWidth, y + h, h, h, fill)
        val empty = s.query.isEmpty()
        val text = if (empty) searchHint else s.query
        val p = face(text, false)
        p.textSize = dp(if (empty) 13f else 16f)
        p.color = if (empty) above.hint else above.ink
        val wide = p.measureText(text)
        val room = boxWidth - dp(24f)
        // A long search shows its end, where the typing is.
        val x = left + dp(12f) + if (!empty && wide > room) room - wide / 2 else wide / 2
        c.save()
        c.clipRect(left + dp(8f), y - h, left + boxWidth - dp(8f), y + h)
        c.drawText(text, x, y + p.textSize * .335f, p)
        c.restore()
        if (!empty) {
            fill.color = above.accent
            val at = left + dp(13f) + min(wide, room)
            c.drawRect(at, y - dp(9f), at + dp(1.5f), y + dp(9f), fill)
        }
        c.save()
        c.clipRect(resultsLeft(), 0f, stripTo, strip)
        pen.textSize = dp(27f)
        val drop = -(pen.fontMetrics.ascent + pen.fontMetrics.descent) / 2
        s.results.forEachIndexed { i, e ->
            val at = resultsLeft() + resultCell * (i + .5f)
            if (at < stripTo) c.drawText(e.base, at, y + drop, pen)
        }
        c.restore()
        if (!empty && s.results.isEmpty()) {
            word(c, "—", resultsLeft() + dp(24f), y, dp(16f), above.hint, false, dp(40f))
        }
    }

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    /** The words of it, or a small picture and what it is. */
    private fun drawChip(c: Canvas, y: Float, f: Fresh) {
        val s = f.words.take(60).replace('\n', ' ').trim()
        val p = face(s, false)
        p.textSize = dp(14.5f)
        val room = middle.width() - dp(8f)
        if (room < dp(56f)) return
        val before = if (f.picture != null || f.icon != null) dp(38f) else dp(14f)
        val shown = android.text.TextUtils.ellipsize(s, android.text.TextPaint(p), room - before - dp(14f), android.text.TextUtils.TruncateAt.END).toString()
        val wide = p.measureText(shown) + before + dp(14f)
        val left = middle.left + (room - wide) / 2 + dp(4f)
        val r = dp(16.5f)
        chip.set(left, y - r, left + wide, y + r)
        fill.shader = null
        fill.color = above.chosen
        c.drawRoundRect(chip, r, r, fill)
        if (f.picture != null) {
            rect.set(left + dp(6f), y - dp(12.5f), left + dp(31f), y + dp(12.5f))
            thumb.shader = shaded.takeIf { it.first === f.picture }?.second ?: BitmapShader(f.picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { shaded = f.picture to it }
            thumbAt.setScale(rect.width() / f.picture.width, rect.height() / f.picture.height)
            thumbAt.postTranslate(rect.left, rect.top)
            thumb.shader.setLocalMatrix(thumbAt)
            c.drawRoundRect(rect, dp(6f), dp(6f), thumb)
        } else if (f.icon != null) icons.draw(c, left + dp(20f), y, above.accent, scale = .85f, build = f.icon)
        word(c, shown, left + before + (wide - before - dp(14f)) / 2, y, dp(14.5f), above.ink, false, wide)
    }

    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val thumbAt = Matrix()
    private var shaded: Pair<Bitmap?, Shader?> = null to null

    private fun drawKey(c: Canvas, k: Key, glow: Float) {
        val b = k.box
        val surface = when {
            k.kind == Kind.ENTER -> Skin.Surface.ACTION
            k.kind != Kind.CHAR && k.kind != Kind.SPACE || k.code == Layouts.TAB -> Skin.Surface.QUIET
            k.kind == Kind.CHAR && rows.size == 5 && k.hit.top == strip -> Skin.Surface.NUMBER
            else -> Skin.Surface.KEY
        }
        c.save()
        if (glow > 0f) {
            skin.halo(c, b, glow)
            // The key gives a little under the finger.
            val s = 1f - .05f * glow
            c.scale(s, s, b.centerX(), b.centerY())
        }
        skin.key(c, b, surface, glow)
        val x = b.centerX()
        val y = b.centerY()
        val room = b.width() - dp(4f)
        when (k.kind) {
            Kind.CHAR -> drawLetter(c, k)
            Kind.SPACE -> drawSpace(c, k)
            Kind.PAGE -> {
                // The way out of the number pad is what people look for there.
                val out = layout == Core.NUMBER && k.page == Page.LETTERS
                word(c, pageName(k.page), x, y, dp(15.5f), if (out) palette.accent else palette.quiet, true, room)
            }
            Kind.SHIFT -> icons.draw(
                c, x, y, if (shift == Shift.OFF) palette.quiet else palette.accent, shift != Shift.OFF,
                build = if (shift == Shift.LOCKED) Icons.shiftLock else Icons.shift,
            )
            Kind.BACKSPACE -> icons.draw(c, x, y, palette.quiet, build = Icons.backspace)
            Kind.EMOJI -> icons.draw(c, x, y, palette.quiet, build = Icons.smile)
            Kind.LANGUAGE -> icons.draw(c, x, y, palette.quiet, build = Icons.globe)
            Kind.ENTER -> icons.draw(c, x, y, palette.onAction, build = Icons.enter(action))
            Kind.GAP -> Unit
        }
        c.restore()
    }

    /** The layout's name between two arrows, and which of the three it is. Sliding pulls the next name in. */
    private fun drawSpace(c: Canvas, k: Key) {
        val b = k.box
        val size = dp(15f)
        val name = LAYOUT_NAMES[layout.coerceAtMost(2)]
        val touch = touches.values.firstOrNull { it.key.sameAs(k) }
        if (touch?.steering == true) {
            val x = b.centerX()
            fill.color = palette.accent
            c.drawRoundRect(x - dp(1.2f), b.centerY() - dp(10f), x + dp(1.2f), b.centerY() + dp(10f), dp(1.2f), dp(1.2f), fill)
            icons.draw(c, x - dp(22f), b.centerY(), palette.accent, scale = .8f, build = Icons.back)
            icons.draw(c, x + dp(22f), b.centerY(), palette.accent, scale = .8f, build = Icons.forward)
            return
        }
        // Symbols beside the number pad belong to no language.
        if (layout == Core.NUMBER) return icons.draw(c, b.centerX(), b.centerY(), palette.hint, build = Icons.space)
        if (!slides) return word(c, name, b.centerX(), b.centerY(), size, palette.hint, false, b.width() - dp(8f))
        val slide = touch?.slide ?: 0f
        val y = b.centerY() - dp(3.5f)
        val dots = b.bottom - dp(8f)
        val going = if (abs(slide) > dp(Feel.slide.now.toFloat())) other(slide) else layout
        for (i in LAYOUT_NAMES.indices) {
            fill.color = if (i == going) palette.accent else palette.hint
            if (i != going) fill.alpha = 90
            c.drawCircle(b.centerX() + dp(8f) * (i - 1), dots, dp(1.7f), fill)
        }
        if (slide == 0f) {
            word(c, name, b.centerX(), y, size, faded(palette.hint), false, b.width() - dp(8f))
            icons.draw(c, b.left + dp(13f), b.centerY(), palette.hint, scale = .7f, build = Icons.back)
            icons.draw(c, b.right - dp(13f), b.centerY(), palette.hint, scale = .7f, build = Icons.forward)
            return
        }
        val far = b.width() * .62f
        // Halfway along the bar the new name stands in the middle.
        val at = (slide / dp(Feel.slide.now.toFloat())).coerceIn(-1f, 1f) * far
        c.save()
        c.clipRect(b.left + dp(6f), b.top, b.right - dp(6f), b.bottom)
        word(c, name, b.centerX() + at, y, size, palette.hint, false, b.width())
        val from = if (slide > 0) -far else far
        word(c, LAYOUT_NAMES[other(slide)], b.centerX() + at + from, y, size, palette.accent, true, b.width())
        c.restore()
    }

    /** The layout a slide leads to. The names follow the finger, so to the right is the one before. */
    private fun other(slide: Float) = Core.beside(layout, if (slide > 0) -1 else 1)

    private fun faded(color: Int) = color and 0xFFFFFF or ((color ushr 24) * fade).toInt().shl(24)

    private fun drawLetter(c: Canvas, k: Key) {
        val b = k.box
        val tall = b.height()
        val room = b.width() - dp(4f)
        val number = rows.size == 5 && k.hit.top == strip
        // Bangla letters need room above and below, and Probhat has a second one over each.
        val latin = k.label.all { it < '\u0100' }
        val most = tall * if (!large) .5f else if (latin) .68f else .58f
        val more = if (large) 1.25f else 1f
        val size = if (number) min(most, dp(19f) * more) else min(most, dp(if (k.shifts) 24f else 22f) * tallness.coerceIn(1f, 1.15f) * more)
        val small = min(tall * .27f, dp(12f)) * if (large) 1.15f else 1f
        val ink = faded(if (number) palette.quiet else palette.ink)
        if (living && layout == Core.PHONETIC && page == Page.LETTERS && k.shifts) {
            word(c, k.hint, b.centerX(), b.top + tall * .24f, small * 1.2f, palette.accent, true, room)
            word(c, k.label, b.centerX(), b.top + tall * .66f, size, ink, false, room)
            return
        }
        // Letters without a hint keep the same baseline as their neighbours.
        val low = page != Page.LETTERS || layout != Core.NUMBER && (k.hint.isNotEmpty() || k.shifts && !clean)
        val drawn = drawnFor(k.code)
        if (drawn != null) icons.draw(c, b.centerX(), b.top + tall * if (low) .56f else .5f, if (k.code == Layouts.TAB || k.code == ' ') palette.quiet else ink, build = drawn)
        else word(c, k.label, b.centerX(), b.top + tall * if (low) (if (large && !latin) .63f else .58f) else .5f, size, ink, false, room)
        val second = small * if (layout == Core.PROBHAT && k.shifts) 1.15f else 1f
        val y = b.top + tall * .2f
        val sign = if (number) palette.numberHint else palette.hint
        corner(c, k.hint, b.right - dp(5f), y, second, sign)
    }

    /** Two keys write what cannot be seen, so they are drawn. */
    private fun drawnFor(c: Char) = when (c) {
        Layouts.TAB -> Icons.tab
        Layouts.ZWNJ[0] -> Icons.split
        ' ' -> Icons.space
        else -> null
    }

    /** Ends at [x]. */
    private fun corner(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        if (s.isEmpty()) return
        val p = face(s, false)
        p.textSize = size
        p.color = faded(color)
        if (!s.startsWith(SEAT) && s != "৺") return c.drawText(s, x - p.measureText(s) / 2, y + size * .34f, p)
        // A lone sign may hang high or low: its ink goes where a letter would be.
        val at = x - ink(s, p).width() / 2f + off(s, p)
        c.drawText(s, at, y - ink(s, p).exactCenterY(), p)
    }

    /** Where a sign without a letter really is. Its empty seat takes room but shows nothing. */
    private fun ink(s: String, p: Paint) = inked.also { p.getTextBounds(s, 0, s.length, it) }
    private val inked = Rect()

    /** How far to move text so that its ink, not its room, is in the middle. */
    private fun off(s: String, p: Paint): Float {
        p.textAlign = Paint.Align.LEFT
        val b = ink(s, p)
        p.textAlign = Paint.Align.CENTER
        return p.measureText(s) / 2 - b.exactCenterX()
    }

    /** Our Latin face for Latin, the Bangla face for everything it does not have. */
    private fun face(s: String, bold: Boolean): Paint {
        val bengali = s.any { it in '\u0964'..'\u09ff' || it == SEAT[0] }
        return if (bengali) { if (bold) banglaBold else bangla } else { if (bold) latinBold else latin }
    }

    /** Text with its body, not its box, centred on [y]. */
    private fun word(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean, room: Float) {
        if (s.isEmpty()) return
        val p = face(s, bold)
        p.textSize = size
        p.color = color
        val wide = p.measureText(s)
        if (wide > room) p.textSize = size * room / wide
        c.drawText(s, if (s.startsWith(SEAT)) x + off(s, p) else x, y + p.textSize * .335f, p)
    }

    private fun pageName(p: Page) = when (p) {
        Page.LETTERS -> if ((if (layout == Core.NUMBER) home else layout) == Core.ENGLISH) "abc" else "কখগ"
        Page.SYMBOLS -> if (layout == Core.NUMBER) "!#=" else if (layout == Core.ENGLISH || field == Core.NUMBERS) "123" else "১২৩"
        Page.PAD -> "123"
        Page.MORE -> "=\\<"
    }

    private fun drawPopup(c: Canvas, t: Touch, open: Float) {
        val menu = t.menu
        if (menu.isEmpty() && (t.now.kind != Kind.CHAR || !t.flick && drawnFor(t.now.code) != null)) return
        val m = menuBounds(t, rect)
        val r = dp(14f)
        c.save()
        // Grows out of its key.
        c.scale(.82f + .18f * open, .82f + .18f * open, t.now.box.centerX(), m.bottom)
        fill.shader = null
        fill.color = palette.shadow
        c.drawRoundRect(m.left - dp(1f), m.top, m.right + dp(1f), m.bottom + dp(3f), r, r, fill)
        fill.color = palette.popup
        c.drawRoundRect(m, r, r, fill)
        if (menu.isEmpty()) {
            val second = (t.now.shifts && t.shift) != t.flick
            word(c, popupText(t.now, second, t.flick), m.centerX(), m.centerY(), dp(30f), palette.onPopup, false, m.width() - dp(8f))
        } else {
            val columns = menu.size / t.lines
            val cell = m.width() / columns
            val tall = m.height() / t.lines
            val i = t.picked
            fill.color = palette.action
            val pad = dp(3f)
            val x = m.left + cell * (i % columns)
            val y = m.top + tall * (i / columns)
            c.drawRoundRect(x + pad, y + pad, x + cell - pad, y + tall - pad, r - pad, r - pad, fill)
            menu.forEachIndexed { n, s ->
                val name = when (s) {
                    Layouts.ZWNJ -> "ZWNJ"
                    Layouts.ZWJ -> "ZWJ"
                    else -> visible(s)
                }
                val size = if (s.length > 4) dp(16f) else if (name.length > 2 && s.length == 1) dp(13f) else dp(if (t.lines > 1) 22f else 25f)
                val ink = if (n == i) palette.onAction else palette.onPopup
                word(c, name, m.left + cell * (n % columns + .5f), m.top + tall * (n / columns + .5f), size, ink, n == i, cell - dp(8f))
            }
        }
        c.restore()
    }

    private fun popupText(k: Key, second: Boolean, flick: Boolean): String {
        val c = if (second) k.up else k.code
        if (if (second) k.upLiteral else k.literal) return visible(k.upText?.takeIf { second } ?: c.toString())
        val s = visible(core.labels(layout, ascii(c).toString())[0])
        // On a flick show the Bangla too, as the finger covers the key.
        return if (flick && layout == Core.PHONETIC && k.shifts) "$s ${visible(core.hints(c.toString())[0])}" else s
    }

    private fun menuBounds(t: Touch, out: RectF): RectF {
        val b = t.now.box
        val columns = t.menu.size / t.lines
        val cell = if (t.lines > 1) min(dp(40f), (width - 2 * side - dp(8f)) / columns) else cellWidth(t.menu)
        val w = if (t.menu.isEmpty()) max(b.width() + dp(14f), dp(if (t.flick) 74f else 46f)) else columns * cell
        var left = if (t.menu.isEmpty()) b.centerX() - w / 2 else b.centerX() - cell * (t.slot + .5f)
        left = min(left, width - side - dp(4f) - w).coerceAtLeast(side + dp(4f))
        val bottom = b.top - dp(4f)
        val top = max(dp(1f), bottom - dp(52f) * t.lines)
        out.set(left, top, left + w, max(bottom, top + dp(42f) * t.lines))
        return out
    }

    companion object {
        /** The keys for one hand are no wider than this. */
        private const val HAND = 420f

        /** The room of one tool on the strip, in dp. */
        private const val TOOL = 42f
        /** How far beside a word in the strip the finger may lift. */
        private const val SLACK = 12f
        private const val BARS = 5
        /** How long the strip tells why it stopped listening. */
        private const val NOTICE = 3500L
        private const val SAID = 1600L
        /** This much around the middle of a key, of its width and height, is that key and no other. */
        private const val CORE = .3f
        /** No key counts as less likely than this. */
        private const val RAREST = 112
        private const val LN2 = .693f
        private const val NUMBER_ROW = .8f
        /** The size of a word on the strip, in dp. */
        private const val WORD = 18f
        private const val REPEAT_AFTER = 380L
        private const val REPEAT_SLOW = 70L
        private const val REPEAT_FAST = 35L
        private const val DOUBLE_TAP = 300L
        private const val NEVER = -DOUBLE_TAP
        private const val FADE = 130L
        private const val POP = 90L
        private const val TURN = 160L
        private val LAYOUT_NAMES = listOf("অভ্র", "প্রভাত", "English")

        /** An empty place for a sign to sit on. Without it the phone draws a dotted circle there. */
        const val SEAT = "\u00a0"

        /** Signs stand alone, as on every Bangla phone keyboard. */
        fun visible(s: String): String = when {
            s.isEmpty() -> s
            s[0] in '\u0981'..'\u0983' || s[0] in '\u09be'..'\u09cd' -> "$SEAT$s"
            else -> s
        }
    }
}
