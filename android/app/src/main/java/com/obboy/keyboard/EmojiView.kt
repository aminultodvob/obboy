package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/** Every emoji this phone can draw. Holding a hand or a person offers its skin tones. */
@SuppressLint("ViewConstructor")
class EmojiView(context: Context, worn: Palette, private val listener: Listener) : Shelf<Emoji>(context, worn) {
    interface Listener {
        fun emoji(s: String)
        fun searchEmoji()
    }

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val names = resources.getStringArray(R.array.emoji_groups)
    override val lead = Lead(Icons.search, resources.getString(R.string.emoji_search), act = listener::searchEmoji)

    /** Fresh each time it opens, so recents do not shuffle under the finger. */
    fun open() {
        rest()
        val recent = EmojiStore.recent(context).map { Emoji(it, emptyList()) }
        EmojiStore.load {
            put((listOf(recent) + EmojiStore.groups).mapIndexed { i, all -> Part(names[i], Icons.TABS[i], all) })
        }
    }

    override fun lay(part: Part<Emoji>, wide: Float): List<Line<Emoji>> {
        val columns = max(6, (wide / dp(43f)).toInt())
        return grid(part.things, columns, wide, min(wide / columns, dp(46f)))
    }

    private val triangle = Path()

    override fun paint(c: Canvas, thing: Emoji, box: RectF, down: Boolean) {
        if (down) {
            fill.color = palette.pressed
            c.drawRoundRect(box.left + density, box.top + density, box.right - density, box.bottom - density, dp(12f), dp(12f), fill)
        }
        pen.textSize = min(box.width(), box.height()) * .68f
        c.drawText(thing.base, box.centerX(), box.centerY() - (pen.fontMetrics.ascent + pen.fontMetrics.descent) / 2, pen)
        if (thing.tones.isEmpty()) return
        // A small corner says: hold for skin tones.
        val r = dp(3.5f)
        val x = box.centerX() + box.width() * .4f
        val y = box.top + box.height() * .88f
        triangle.rewind()
        triangle.moveTo(x, y - r)
        triangle.lineTo(x, y)
        triangle.lineTo(x - r, y)
        triangle.close()
        fill.color = palette.hint
        fill.alpha = 130
        c.drawPath(triangle, fill)
    }

    override fun name(thing: Emoji) = thing.base
    override fun pick(thing: Emoji) = listener.emoji(thing.base)
    override fun choices(thing: Emoji) = if (thing.tones.isEmpty()) emptyList() else listOf(thing.base) + thing.tones
    override fun choose(thing: Emoji, choice: Int) = listener.emoji(choices(thing)[choice])

    /** For tests: where the first emoji whose text is [s] is on screen, if it is. */
    fun find(s: String) = place { it.base == s }
}
