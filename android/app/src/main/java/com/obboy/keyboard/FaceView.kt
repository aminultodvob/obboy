package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Faces made of ordinary signs. They go anywhere text goes, also where no emoji do. */
@SuppressLint("ViewConstructor")
class FaceView(context: Context, worn: Palette, private val listener: Listener) : Shelf<String>(context, worn) {
    interface Listener {
        fun face(s: String)
    }

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = palette.ink
    }
    private val names = resources.getStringArray(R.array.face_groups)

    fun open() {
        rest()
        val recent = EmojiStore.recentFaces(context)
        EmojiStore.load {
            put(listOf(Part(names[0], Icons.TABS[0], recent)) + EmojiStore.faces.mapIndexed { i, all -> Part(names[i + 1], null, all) })
        }
    }

    /** Four in a row on most phones. A long face takes the room of two or more, and shorter ones fill the gaps. */
    override fun lay(part: Part<String>, wide: Float): List<Line<String>> {
        val columns = max(3, (wide / dp(84f)).toInt())
        val cell = wide / columns
        pen.textSize = dp(SIZE)
        val waiting = part.things.map { it to ceil((pen.measureText(it) + dp(14f)) / cell).toInt().coerceIn(1, columns) }.toMutableList()
        val lines = ArrayList<Line<String>>()
        while (waiting.isNotEmpty()) {
            var room = columns
            val row = ArrayList<Pair<String, Int>>()
            while (room > 0) {
                val next = waiting.firstOrNull { it.second <= room } ?: break
                waiting.remove(next)
                row += next
                room -= next.second
            }
            var at = dp(EDGE)
            lines += Line(dp(43f), row.mapIndexed { i, (s, n) ->
                // The last one in a line takes what is left over.
                val more = if (i == row.lastIndex && waiting.isNotEmpty()) room else 0
                Spot(s, at, at + cell * (n + more)).also { at = it.right }
            })
        }
        return lines
    }

    override fun paint(c: Canvas, thing: String, box: RectF, down: Boolean) {
        val gap = dp(2.5f)
        fill.color = if (down) palette.pressed else palette.chosen
        c.drawRoundRect(box.left + gap, box.top + gap, box.right - gap, box.bottom - gap, dp(11f), dp(11f), fill)
        pen.textSize = dp(SIZE)
        val wide = pen.measureText(thing)
        val room = box.width() - dp(12f)
        if (wide > room) pen.textSize = dp(SIZE) * min(1f, room / wide)
        c.drawText(thing, box.centerX(), box.centerY() - (pen.fontMetrics.ascent + pen.fontMetrics.descent) / 2, pen)
    }

    override fun name(thing: String) = thing
    override fun pick(thing: String) = listener.face(thing)

    private companion object {
        const val SIZE = 15.5f
    }
}
