package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView

/** Every theme as a small keyboard. Tap one and the real one wears it at once. */
@SuppressLint("ViewConstructor")
class ThemeView(context: Context, palette: Palette, private val listener: Listener) : Sheet(context, palette) {

    interface Listener : Sheet.Listener {
        fun choose(p: Palette)
        fun follow(on: Boolean)
        /** Opens the page where one can be made. */
        fun makeTheme()
    }

    private val auto = Prefs(context).autoTheme
    private val all = Themes.all(context)

    private val grid = GridView(context).apply {
        numColumns = 3
        horizontalSpacing = dp(2)
        stretchMode = GridView.STRETCH_COLUMN_WIDTH
        setPadding(dp(6), dp(2), dp(6), dp(6))
        clipToPadding = false
        isVerticalScrollBarEnabled = false
        selector = ColorDrawable(0)
        adapter = object : BaseAdapter() {
            override fun getCount() = all.size
            override fun getItem(i: Int) = all[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, old: View?, parent: ViewGroup): View =
                ((old as? ThemeCard) ?: ThemeCard(context)).also { card ->
                    card.theme = all[i]
                    card.on(palette)
                    button(card) { listener.choose(card.theme) }
                }
        }
    }

    /** Kept when the keyboard changes its clothes, so the list stays where it was. */
    var scroll: Pair<Int, Int>
        get() = grid.firstVisiblePosition to (grid.getChildAt(0)?.top ?: 0)
        set(v) = grid.setSelectionFromTop(v.first, v.second)

    init {
        // A pill that is lit while the keyboard goes light and dark with the phone.
        val follow = text(13.5f, if (auto) palette.onAction else palette.quiet, 600).apply {
            setText(R.string.theme_auto)
            gravity = Gravity.CENTER
            background = pressable(if (auto) palette.action else palette.chosen, 16)
            setPadding(dp(14), 0, dp(14), 0)
        }
        val pill = FrameLayout(context).apply {
            setPadding(0, dp(7), dp(10), dp(7))
            addView(button(follow) { listener.follow(!auto) }, FrameLayout.LayoutParams(WRAP, MATCH))
        }
        val plus = icon(Icons.plus, palette.quiet, R.string.theme_new, .95f) { listener.makeTheme() }
        header(R.string.themes, row(plus to LayoutParams(dp(46), MATCH), pill to LayoutParams(WRAP, MATCH))) { listener.closeSheet() }
        addView(grid, LayoutParams(MATCH, 0, 1f))
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        super.onSizeChanged(w, h, oldW, oldH)
        val columns = ThemeCard.columns(w / resources.displayMetrics.density, 112)
        if (columns != grid.numColumns) post { grid.numColumns = columns }
    }
}
