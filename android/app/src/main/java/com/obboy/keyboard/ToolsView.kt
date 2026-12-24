package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Path
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** Everything the keyboard can do besides typing, each with its name, so that nobody has to know the icons above the keys. */
@SuppressLint("ViewConstructor")
class ToolsView(context: Context, worn: Palette, private val listener: Listener) : Sheet(context, worn) {
    interface Listener : Sheet.Listener {
        fun use(t: Tool)

        /** Null for what is not a matter of on and off. */
        fun isOn(t: Tool): Boolean?

        /** Some things make no sense in every field, or with the phone on its side. */
        fun isHere(t: Tool): Boolean
    }

    /** In the order they stand. What goes into the text comes first, then how the keyboard looks, then how it works. */
    enum class Tool(val icon: Path.() -> Unit, val title: Int) {
        CLIPS(Icons.clipboard, R.string.clips),
        EDIT(Icons.edit, R.string.edit),
        GIFS(Icons.gif, R.string.gifs),
        STICKERS(Icons.sticker, R.string.stickers),
        THEMES(Icons.palette, R.string.themes),
        HAND(Icons.hand, R.string.tool_hand),
        SIZE(Icons.height, R.string.tool_size),
        NUMBERS(Icons.numbers, R.string.tool_numbers),
        CORRECTS(Icons.corrects, R.string.smart),
        SHOTS(Icons.shot, R.string.shots),
        VOICE(Icons.microphone, R.string.voice),
        SETTINGS(Icons.sliders, R.string.settings),
    }

    /** On a small screen, or one on its side, a little less room for each makes room for all. */
    private val tight = resources.configuration.screenHeightDp < 570
    private val tiles = Tool.entries.map(::Tile)

    init {
        header(R.string.tools) { listener.closeSheet() }
        val gap = dp(if (tight) 2 else 3)
        val grid = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(6), 0, dp(6), 2 * gap)
        }
        // Twelve go evenly into either.
        val columns = if (resources.configuration.screenWidthDp >= 520) 6 else 4
        for (line in tiles.chunked(columns)) grid.addView(
            row(*line.map { it to LayoutParams(0, MATCH, 1f).apply { setMargins(dp(3), gap, dp(3), gap) } }.toTypedArray()),
            LayoutParams(MATCH, 0, 1f),
        )
        addView(
            ScrollView(context).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                addView(grid)
            },
            LayoutParams(MATCH, 0, 1f),
        )
    }

    fun refresh() = tiles.forEach(Tile::refresh)

    /** An icon, its name, and whether it is on. */
    @SuppressLint("ViewConstructor")
    private inner class Tile(private val tool: Tool) : LinearLayout(context) {
        private val icon = IconView(tool.icon, palette.quiet, 1.1f)
        private val name = text(13f, palette.ink, 500).apply {
            setText(tool.title)
            gravity = Gravity.CENTER
            fit(13f)
        }
        private val state = text(11f, palette.hint).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f * resources.grown)
            gravity = Gravity.CENTER
            maxLines = 1
        }

        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            // As much as the icon, the name and the state take, so that all are alike.
            minimumHeight = dp(if (tight) 61 else 71)
            val edge = dp(if (tight) 2 else 5)
            setPadding(dp(3), edge, dp(3), edge)
            card(this)
            addView(icon, LayoutParams(MATCH, dp(if (tight) 24 else 28)))
            addView(name, LayoutParams(MATCH, dp(18)))
            addView(state, LayoutParams(MATCH, WRAP))
            button(this) { listener.use(tool) }
        }

        fun refresh() {
            val on = listener.isOn(tool)
            val here = listener.isHere(tool)
            isEnabled = here
            alpha = if (here) 1f else .38f
            icon.colour = if (on == true) palette.accent else palette.quiet
            icon.invalidate()
            state.visibility = if (on == null) GONE else VISIBLE
            state.setTextColor(if (on == true) palette.accent else palette.hint)
            if (on != null) state.setText(if (on) R.string.active else R.string.off)
            contentDescription = if (on == null) name.text else "${name.text}, ${state.text}"
        }
    }
}
