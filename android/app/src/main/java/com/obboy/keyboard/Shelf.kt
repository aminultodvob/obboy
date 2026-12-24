package com.obboy.keyboard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A long scroll in parts, with a tab on top for each part. Everything is drawn by hand, and only the rows in
 * sight, so that thousands of things open at once and glide.
 */
@SuppressLint("ViewConstructor")
abstract class Shelf<T : Any>(context: Context, worn: Palette) : View(context) {
    /** One part. Its tab shows the [icon], or the name where there is none. */
    class Part<T>(val name: String, val icon: (Path.() -> Unit)?, val things: List<T>)

    /** Where a thing lies in its line. */
    class Spot<T>(val thing: T, val left: Float, val right: Float)
    class Line<T>(val tall: Float, val spots: List<Spot<T>>)
    private class Row<T>(val top: Float, val tall: Float, val part: Int, val title: String?, val spots: List<Spot<T>>)
    private class Tab(val left: Float, val right: Float) {
        val middle get() = (left + right) / 2
    }

    /** Something to do that stands before the tabs, with a [word] beside its icon where that makes it clearer. */
    protected class Lead(val icon: Path.() -> Unit, val name: String, val word: String = "", val act: () -> Unit)

    protected val palette = worn.page

    /** The keys' own, once the panel is put together, so that the person's setting holds here too. */
    var feedback = Feedback(this)

    protected val density = resources.unit
    protected fun dp(v: Float) = v * density

    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val icons = Icons(density)
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.get(context, Fonts.BANGLA, 600) }
    private val sign = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    protected open val lead: Lead? = null

    /** The rows of one part. [wide] is the room between the edges, and [EDGE] is where it begins. */
    protected abstract fun lay(part: Part<T>, wide: Float): List<Line<T>>
    protected abstract fun paint(c: Canvas, thing: T, box: RectF, down: Boolean)
    protected abstract fun pick(thing: T)

    /** For TalkBack. */
    protected abstract fun name(thing: T): String

    /** What holding a thing offers. The first is picked when the finger does not move. */
    protected open fun choices(thing: T): List<String> = emptyList()
    protected open fun choose(thing: T, choice: Int) = Unit

    /** Things that move by themselves are drawn again after so many milliseconds, for as long as they are in sight. */
    protected open val beat = 0L

    /** A line above everything, for what has to be known first. */
    protected open val note = ""

    private val bar = dp(BAR)
    private val titleTall = dp(30f)
    private var parts: List<Part<T>> = emptyList()
    private var rows: List<Row<T>> = emptyList()
    private var tabs: List<Tab> = emptyList()

    private val along = Glide()
    private val across = Glide()

    /** One direction to scroll in. */
    private inner class Glide {
        private val by = OverScroller(context)
        var at = 0f
        var limit = 0f
            set(v) {
                field = max(0f, v)
                at = at.coerceIn(0f, field)
            }

        val gliding get() = !by.isFinished

        /** True if it was still moving. */
        fun stop(): Boolean = !by.isFinished.also { by.forceFinished(true) }
        fun drag(d: Float) { at = (at + d).coerceIn(0f, limit) }
        fun fling(v: Float) = by.fling(at.toInt(), 0, v.toInt(), 0, 0, limit.toInt(), 0, 0)
        fun to(x: Float) {
            by.forceFinished(true)
            if (moves()) by.startScroll(at.toInt(), 0, (x.coerceIn(0f, limit) - at).toInt(), 0, 260) else at = x.coerceIn(0f, limit)
        }
        fun step(): Boolean = by.computeScrollOffset().also { if (it) at = by.currX.toFloat().coerceIn(0f, limit) }
    }

    protected fun moves() = ValueAnimator.areAnimatorsEnabled()

    /** The list is on its way, or under a finger that moves it. */
    protected val gliding get() = dragging || along.gliding

    /** What is on the shelf. Parts with nothing in them get no tab. */
    protected fun put(all: List<Part<T>>) {
        parts = all.filter { it.things.isNotEmpty() }
        layOut()
    }

    /** Back to the top. */
    protected fun rest() {
        along.stop()
        across.stop()
        along.at = 0f
        across.at = 0f
        aimed = -1
        mark = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = layOut()

    /** Puts everything in its place again. */
    protected fun layOut() {
        if (width == 0) return
        val out = ArrayList<Row<T>>()
        var y = 0f
        if (note.isNotEmpty()) {
            out += Row(y, titleTall, 0, note, emptyList())
            y += titleTall
        }
        parts.forEachIndexed { i, p ->
            out += Row(y, titleTall, i, p.name, emptyList())
            y += titleTall
            for (l in lay(p, width - 2 * dp(EDGE))) {
                out += Row(y, l.tall, i, null, l.spots)
                y += l.tall
            }
        }
        rows = out
        along.limit = y + dp(8f) - (height - bar)
        layTabs()
        invalidate()
    }

    /** What others have put on the bar, at its left and right end. */
    private var before = 0f
    private var after = 0f

    fun share(before: Float, after: Float) {
        this.before = before
        this.after = after
        layOut()
    }

    private val leadWide by lazy {
        words.textSize = dp(TAB_WORD)
        lead?.word?.takeIf { it.isNotEmpty() }?.let { dp(LEAD + 8f) + words.measureText(it) } ?: dp(LEAD)
    }
    private val barLeft get() = before + if (lead == null) dp(4f) else leadWide + dp(10f)
    private val barRight get() = width - after

    private fun layTabs() {
        words.textSize = dp(TAB_WORD)
        val room = barRight - barLeft - dp(4f)
        val own = parts.map { if (it.icon != null) dp(29f) else words.measureText(it.name) + dp(24f) }
        // Icons share what is left over. Names stand as wide as they are.
        val more = if (parts.all { it.icon != null }) max(0f, room - own.sum()) / max(1, own.size) else 0f
        var x = 0f
        tabs = own.map { w -> Tab(x, x + w + more).also { x += w + more } }
        across.limit = x - room
    }

    /** The first row that ends below [y] in the long list. */
    private fun rowAt(y: Float): Int {
        val i = rows.binarySearchBy(y) { it.top }
        return if (i >= 0) i else max(0, -i - 2)
    }

    // ---- Drawing ----

    override fun computeScroll() {
        val a = along.step()
        val b = across.step()
        if (a || b) postInvalidateOnAnimation()
    }

    private val box = RectF()

    override fun onDraw(c: Canvas) {
        c.save()
        c.clipRect(0f, bar, width.toFloat(), height.toFloat())
        var i = rowAt(along.at)
        while (i < rows.size) {
            val row = rows[i++]
            val y = bar + row.top - along.at
            if (y > height) break
            if (row.title != null) {
                words.color = palette.hint
                words.textSize = dp(12.5f)
                words.textAlign = Paint.Align.LEFT
                c.drawText(row.title, dp(EDGE + 6f), y + titleTall - dp(9f), words)
                continue
            }
            for (s in row.spots) {
                box.set(s.left, y, s.right, y + row.tall)
                paint(c, s.thing, box, s === pressed && offered.isEmpty())
            }
        }
        c.restore()
        drawTabs(c)
        drawChoices(c)
        if (beat > 0 && moves() && isShown) postInvalidateDelayed(beat)
    }

    /** The part a tab was tapped for, until the list is moved by hand. The last ones may not reach the top. */
    private var aimed = -1
    private var shownPart = -1
    private fun here() = if (aimed in parts.indices) aimed else rows.getOrNull(rowAt(along.at + dp(8f)))?.part ?: 0

    /** Where the light behind the open tab is. It slides to the next one. */
    private var mark: Pair<Float, Float>? = null

    private fun drawTabs(c: Canvas) {
        val here = here()
        val now = tabs.getOrNull(here) ?: return
        if (here != shownPart) {
            shownPart = here
            if (across.limit > 0f) across.to(now.middle - (barRight - barLeft) / 2)
        }
        val half = if (parts[here].icon != null) min((now.right - now.left) / 2 - dp(1f), dp(20f)) else (now.right - now.left) / 2 - dp(2f)
        val goal = now.middle - half to now.middle + half
        val old = mark
        val next = if (old == null || !moves() || abs(old.first - goal.first) < 1f && abs(old.second - goal.second) < 1f) goal
        else old.first + (goal.first - old.first) * .35f to old.second + (goal.second - old.second) * .35f
        mark = next
        val y = bar / 2 + dp(1f)
        val r = dp(16f)
        c.save()
        if (across.limit > 0f) c.clipRect(barLeft, 0f, barRight, bar)
        c.translate(barLeft - across.at, 0f)
        fill.color = palette.chosen
        c.drawRoundRect(next.first, y - r, next.second, y + r, r, r, fill)
        words.textAlign = Paint.Align.CENTER
        words.textSize = dp(TAB_WORD)
        tabs.forEachIndexed { i, t ->
            val color = if (i == here) palette.accent else palette.hint
            val icon = parts[i].icon
            if (icon != null) return@forEachIndexed icons.draw(c, t.middle, y, color, build = icon)
            words.color = if (i == here) palette.accent else palette.quiet
            c.drawText(parts[i].name, t.middle, y + dp(TAB_WORD) * .335f, words)
        }
        c.restore()
        lead?.let {
            fill.color = palette.action
            c.drawRoundRect(before + dp(6f), y - r, before + dp(6f) + leadWide, y + r, r, r, fill)
            icons.draw(c, before + dp(6f + LEAD / 2), y, palette.onAction, scale = .86f, build = it.icon)
            words.color = palette.onAction
            words.textAlign = Paint.Align.LEFT
            if (it.word.isNotEmpty()) c.drawText(it.word, before + dp(LEAD - 1f), y + dp(TAB_WORD) * .335f, words)
        }
        if (next != goal) postInvalidateOnAnimation()
    }

    // ---- What holding offers ----

    private var offered: List<String> = emptyList()
    private var choice = 0
    private var cells = FloatArray(1)

    private fun offer(all: List<String>) {
        sign.textSize = signSize(all)
        // Skin tones get equal room, words as much as they need.
        cells = FloatArray(all.size + 1)
        all.forEachIndexed { i, s -> cells[i + 1] = cells[i] + max(dp(46f), sign.measureText(s) + dp(26f)) }
        offered = all
        choice = 0
    }

    private fun signSize(all: List<String>) = if (all.any { it.codePointCount(0, it.length) > 6 || it[0] in '\u0980'..'\u09ff' }) dp(15.5f) else dp(29f)

    private fun choicesBox() = box.apply {
        val w = cells.last() + dp(8f)
        val l = (pressedAt.centerX() - w / 2).coerceIn(dp(4f), max(dp(4f), width - dp(4f) - w))
        val b = max(pressedAt.top - dp(4f), dp(58f))
        set(l, b - dp(54f), l + w, b)
    }

    private fun drawChoices(c: Canvas) {
        if (offered.isEmpty()) return
        val m = choicesBox()
        val r = dp(14f)
        fill.color = palette.shadow
        c.drawRoundRect(m.left - dp(1f), m.top, m.right + dp(1f), m.bottom + dp(3f), r, r, fill)
        fill.color = palette.popup
        c.drawRoundRect(m, r, r, fill)
        sign.textSize = signSize(offered)
        val y = m.centerY() - (sign.fontMetrics.ascent + sign.fontMetrics.descent) / 2
        val l = m.left + dp(4f)
        offered.forEachIndexed { i, s ->
            if (i == choice) {
                fill.color = palette.action
                c.drawRoundRect(l + cells[i], m.top + dp(4f), l + cells[i + 1], m.bottom - dp(4f), dp(11f), dp(11f), fill)
            }
            sign.color = if (i == choice) palette.onAction else palette.onPopup
            c.drawText(s, l + (cells[i] + cells[i + 1]) / 2, y, sign)
        }
    }

    // ---- Touch ----

    private enum class Zone { NONE, LEAD, BAR, LIST }

    private val config = ViewConfiguration.get(context)
    private var tracker: VelocityTracker? = null
    private var zone = Zone.NONE
    private var downX = 0f
    private var downY = 0f
    private var last = 0f
    private var dragging = false
    private var pressed: Spot<T>? = null
    private val pressedAt = RectF()
    private var hold: Runnable? = null

    private fun spotAt(x: Float, y: Float): Spot<T>? {
        if (y < bar || y > height) return null
        val row = rows.getOrNull(rowAt(y - bar + along.at)) ?: return null
        val top = bar + row.top - along.at
        if (y > top + row.tall) return null
        return row.spots.firstOrNull { x >= it.left && x < it.right }?.also { pressedAt.set(it.left, top, it.right, top + row.tall) }
    }

    @SuppressLint("ClickableViewAccessibility") // TalkBack taps through KeyNodes.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val track = tracker ?: VelocityTracker.obtain().also { tracker = it }
        track.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(e.x, e.y)
            MotionEvent.ACTION_MOVE -> move(e.x, e.y)
            MotionEvent.ACTION_UP -> {
                // A quick flick may end before any move is reported.
                move(e.x, e.y)
                up(e.x, track)
            }
            MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private fun down(x: Float, y: Float) {
        downX = x
        downY = y
        zone = if (y >= bar) Zone.LIST else if (lead != null && x < barLeft) Zone.LEAD else Zone.BAR
        last = if (zone == Zone.BAR) x else y
        val gliding = if (zone == Zone.BAR) across.stop() else along.stop()
        // Touching a moving list only stops it.
        pressed = if (gliding || zone != Zone.LIST) null else spotAt(x, y)
        val s = pressed
        if (s != null && choices(s.thing).isNotEmpty()) {
            hold = Runnable {
                offer(choices(s.thing))
                feedback.hold()
                invalidate()
            }.also { postDelayed(it, HOLD) }
        }
        invalidate()
    }

    private fun move(x: Float, y: Float) {
        if (offered.isNotEmpty()) {
            if (abs(x - downX) > dp(10f) || choice != 0) {
                val at = x - choicesBox().left - dp(4f)
                val now = (1..offered.size).firstOrNull { at < cells[it] }?.minus(1) ?: offered.lastIndex
                if (now != choice) feedback.tick()
                choice = now
                invalidate()
            }
            return
        }
        if (zone != Zone.BAR && zone != Zone.LIST) return
        val at = if (zone == Zone.BAR) x else y
        if (!dragging && abs(at - if (zone == Zone.BAR) downX else downY) > config.scaledTouchSlop) {
            dragging = true
            pressed = null
            cancelHold()
            last = at
            if (zone == Zone.LIST) aimed = -1
        }
        if (dragging) {
            (if (zone == Zone.BAR) across else along).drag(last - at)
            last = at
            invalidate()
        }
    }

    private fun up(x: Float, track: VelocityTracker) {
        val s = pressed
        when {
            offered.isNotEmpty() -> if (s != null) {
                feedback.tap()
                choose(s.thing, choice)
            }
            dragging -> {
                track.computeCurrentVelocity(1000, config.scaledMaximumFlingVelocity.toFloat())
                val v = if (zone == Zone.BAR) -track.xVelocity else -track.yVelocity
                if (abs(v) > config.scaledMinimumFlingVelocity) (if (zone == Zone.BAR) across else along).fling(v)
            }
            zone == Zone.LEAD -> lead?.let { feedback.tap(); it.act() }
            zone == Zone.BAR -> tabs.indexOfFirst { x - barLeft + across.at in it.left..it.right }.takeIf { it >= 0 }?.let { feedback.tap(); go(it) }
            s != null -> {
                feedback.tap()
                pick(s.thing)
            }
        }
        release()
    }

    private fun go(part: Int) {
        aimed = part
        along.stop()
        along.at = (rows.firstOrNull { it.part == part } ?: return).top.coerceAtMost(along.limit)
        invalidate()
        if (reader.isEnabled) nodes.changed()
    }

    private fun cancelHold() {
        hold?.let(::removeCallbacks)
        hold = null
    }

    private fun release() {
        cancelHold()
        pressed = null
        offered = emptyList()
        dragging = false
        zone = Zone.NONE
        tracker?.recycle()
        tracker = null
        invalidate()
    }

    override fun onVisibilityChanged(changed: View, visibility: Int) {
        super.onVisibilityChanged(changed, visibility)
        if (visibility != VISIBLE) release()
    }

    // ---- TalkBack ----

    private val reader by lazy { context.getSystemService(AccessibilityManager::class.java) }
    private val nodes by lazy { KeyNodes(this, ::items) }

    override fun getAccessibilityNodeProvider() = nodes

    private fun items(): List<KeyNodes.Item> {
        val all = ArrayList<KeyNodes.Item>()
        lead?.let { all += KeyNodes.Item(1, it.name, RectF(before, 0f, barLeft, bar), false, emptyList()) { _ -> it.act() } }
        tabs.forEachIndexed { i, t ->
            val place = RectF(barLeft + t.left - across.at, 0f, barLeft + t.right - across.at, bar)
            if (place.right > barLeft && place.left < barRight) all += KeyNodes.Item(10 + i, parts[i].name, place, false, emptyList()) { go(i) }
        }
        val from = rowAt(along.at)
        for (n in from until rows.size) {
            val row = rows[n]
            val y = bar + row.top - along.at
            if (y > height) break
            row.spots.forEachIndexed { i, s ->
                val place = RectF(s.left, max(bar, y), s.right, min(height.toFloat(), y + row.tall))
                val more = choices(s.thing)
                all += KeyNodes.Item(THINGS + n * 32 + i, name(s.thing), place, false, more) { m -> if (m == null) pick(s.thing) else choose(s.thing, more.indexOf(m)) }
            }
        }
        return all
    }

    override fun dispatchHoverEvent(e: MotionEvent): Boolean {
        if (!reader.isTouchExplorationEnabled) return super.dispatchHoverEvent(e)
        val leaving = e.actionMasked == MotionEvent.ACTION_HOVER_EXIT
        nodes.hover(if (leaving) NO_ID else items().firstOrNull { it.place.contains(e.x, e.y) }?.id ?: NO_ID)
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isScrollable = along.limit > 0f
        if (along.at < along.limit) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        if (along.at > 0f) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, args: Bundle?): Boolean {
        val page = when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 1
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -1
            else -> return super.performAccessibilityAction(action, args)
        }
        val before = along.at
        aimed = -1
        along.drag(page * (height - bar) * .8f)
        invalidate()
        nodes.changed()
        return along.at != before
    }

    // ---- For tests ----

    /** The middle of the first thing that [match]es, if it is in sight. */
    fun place(match: (T) -> Boolean): Pair<Float, Float>? {
        for (row in rows) {
            val s = row.spots.firstOrNull { match(it.thing) } ?: continue
            val y = bar + row.top - along.at + row.tall / 2
            return if (y in bar..height.toFloat()) (s.left + s.right) / 2 to y else null
        }
        return null
    }

    /** The middle of the tab with this name. */
    fun tab(name: String): Pair<Float, Float>? = tabs.getOrNull(parts.indexOfFirst { it.name == name })?.let { barLeft + it.middle - across.at to bar / 2 }

    /** The middle of the button before the tabs. */
    fun leadPlace() = before + dp(6f) + leadWide / 2 to bar / 2

    protected fun grid(things: List<T>, columns: Int, wide: Float, tall: Float): List<Line<T>> {
        val cell = wide / columns
        return things.chunked(columns).map { row -> Line(tall, row.mapIndexed { i, t -> Spot(t, dp(EDGE) + cell * i, dp(EDGE) + cell * (i + 1)) }) }
    }

    protected companion object {
        const val EDGE = 6f
        const val BAR = 46f
        private const val LEAD = 40f
        private const val TAB_WORD = 14f
        private const val HOLD = 340L
        /** Where the numbers of the things begin for TalkBack. No row holds more than 32. */
        private const val THINGS = 1000
    }
}
