package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Path
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** Moves the cursor and works on what is written, with keys large enough for a thumb. */
@SuppressLint("ViewConstructor")
class EditView(context: Context, worn: Palette, private val listener: Listener) : Sheet(context, worn) {
    interface Listener : Sheet.Listener {
        /** Moves the cursor. When [marking] everything on its way is selected. */
        fun go(way: Way, marking: Boolean)
        fun edit(deed: Deed)
    }

    enum class Way(val icon: Path.() -> Unit, val title: Int) {
        LEFT(Icons.back, R.string.edit_left),
        RIGHT(Icons.forward, R.string.edit_right),
        UP(Icons.up, R.string.edit_up),
        DOWN(Icons.down, R.string.edit_down),
        START(Icons.start, R.string.edit_start),
        END(Icons.end, R.string.edit_end),
    }

    enum class Deed(val icon: Path.() -> Unit, val title: Int, val action: Int) {
        ALL(Icons.all, R.string.edit_all, android.R.id.selectAll),
        COPY(Icons.copy, R.string.edit_copy, android.R.id.copy),
        CUT(Icons.cut, R.string.edit_cut, android.R.id.cut),
        PASTE(Icons.clipboard, R.string.edit_paste, android.R.id.paste),
    }

    private var marking = false
    private val mark = button(card(text(15.5f, palette.ink, 600)).apply { setText(R.string.edit_select) }) { turn(!marking) }
    private val deeds = Deed.entries.associateWith { d ->
        button(Labelled(d.icon, d.title)) {
            listener.edit(d)
            if (d != Deed.ALL) turn(false)
        }
    }

    init {
        header(R.string.edit) { listener.closeSheet() }
        val gap = dp(3)
        fun room(weight: Float) = LayoutParams(0, MATCH, weight).apply { setMargins(gap, gap, gap, gap) }
        fun arrow(w: Way) = repeating(card(IconView(w.icon, palette.ink, 1.15f))) { listener.go(w, marking) }.apply { contentDescription = context.getString(w.title) }
        fun jump(w: Way) = button(Labelled(w.icon, w.title)) { listener.go(w, marking) }
        fun column(vararg views: View) = LinearLayout(context).apply {
            orientation = VERTICAL
            views.forEach { addView(it, LayoutParams(MATCH, 0, 1f).apply { setMargins(gap, gap, gap, gap) }) }
        }
        addView(
            row(
                arrow(Way.LEFT) to room(2f),
                column(arrow(Way.UP), mark, arrow(Way.DOWN)) to LayoutParams(0, MATCH, 3f),
                arrow(Way.RIGHT) to room(2f),
                column(jump(Way.START), deeds.getValue(Deed.ALL), deeds.getValue(Deed.CUT)) to LayoutParams(0, MATCH, 2.6f),
                column(jump(Way.END), deeds.getValue(Deed.COPY), deeds.getValue(Deed.PASTE)) to LayoutParams(0, MATCH, 2.6f),
            ).apply {
                setPadding(gap, 0, gap, 0)
            },
            LayoutParams(MATCH, 0, 1f),
        )
    }

    private val note = footer(R.string.edit_note, listener)

    fun open() {
        turn(false)
        note.setText(R.string.edit_note)
    }

    /** Whether the arrows select. */
    private fun turn(on: Boolean) {
        marking = on
        mark.setTextColor(if (on) palette.onAction else palette.ink)
        mark.background = pressable(if (on) palette.action else palette.chosen, 14)
        mark.contentDescription = "${mark.text}, ${context.getString(if (on) R.string.active else R.string.off)}"
    }

    /** Only what is selected can be copied or cut. */
    fun selected(any: Boolean) {
        for (d in listOf(Deed.COPY, Deed.CUT)) deeds.getValue(d).run {
            isEnabled = any
            alpha = if (any) 1f else .4f
        }
    }

    fun say(what: Int) = note.setText(what)

    /** An icon with its name below, or beside it where there is little height. */
    @SuppressLint("ViewConstructor")
    private inner class Labelled(icon: Path.() -> Unit, title: Int) : LinearLayout(context) {
        init {
            orientation = if (low) HORIZONTAL else VERTICAL
            gravity = Gravity.CENTER
            card(this)
            val name = text(12.5f, palette.ink, 500).apply {
                setText(title)
                gravity = Gravity.CENTER
            }
            if (low) {
                addView(IconView(icon, palette.quiet, .8f), LayoutParams(dp(26), MATCH))
                addView(name.apply { setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f) }, LayoutParams(WRAP, WRAP))
            } else {
                addView(IconView(icon, palette.quiet, .92f), LayoutParams(MATCH, dp(24)))
                addView(name.apply { fit(12f) }, LayoutParams(MATCH, dp(17)))
            }
            contentDescription = context.getString(title)
        }
    }
}
