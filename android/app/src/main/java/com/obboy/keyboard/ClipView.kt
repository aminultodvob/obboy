package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView

/** Everything copied lately, as cards. Tap one to paste it. */
@SuppressLint("ViewConstructor")
class ClipView(context: Context, private val palette: Palette, private val store: ClipStore, private val listener: Listener) :
    LinearLayout(context) {

    interface Listener {
        fun paste(c: Clip)
        fun closeClips()
        fun backspace()
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private var clips: List<Clip> = emptyList()
    private val empty = text(15f, palette.quiet).apply {
        setText(R.string.clips_empty)
        gravity = Gravity.CENTER
        setPadding(dp(32), 0, dp(32), dp(12))
    }
    private val clear = button(text(14f, palette.accent, 600).apply { setText(R.string.clips_clear) }) { store.clear() }

    private val cards = object : BaseAdapter() {
        override fun getCount() = clips.size
        override fun getItem(i: Int) = clips[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View =
            ((old as? Card) ?: Card()).also { it.show(clips[i]) }
    }

    init {
        orientation = VERTICAL
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(palette.groundTop, palette.ground))
        val title = text(16f, palette.ink, 600).apply {
            setText(R.string.clips)
            gravity = Gravity.CENTER_VERTICAL
        }
        addView(
            row(
                icon(Icons.back, palette.quiet, R.string.back) { listener.closeClips() } to LayoutParams(dp(46), MATCH),
                title to LayoutParams(0, MATCH, 1f),
                clear to LayoutParams(WRAP, MATCH),
            ),
            LayoutParams(MATCH, dp(46)),
        )
        val grid = GridView(context).apply {
            numColumns = 2
            horizontalSpacing = dp(7)
            verticalSpacing = dp(7)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            setPadding(dp(8), dp(2), dp(8), dp(8))
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            selector = android.graphics.drawable.ColorDrawable(0)
            adapter = cards
        }
        val middle = FrameLayout(context)
        middle.addView(grid)
        middle.addView(empty, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(middle, LayoutParams(MATCH, 0, 1f))
        val note = text(12.5f, palette.hint).apply {
            setText(R.string.clips_note)
            gravity = Gravity.CENTER
        }
        addView(
            row(
                button(key(text(15.5f, palette.quiet, 600).apply { setText(R.string.letters) })) { listener.closeClips() }
                    to LayoutParams(dp(64), dp(40)),
                note to LayoutParams(0, MATCH, 1f),
                key(icon(Icons.backspace, palette.quiet, R.string.erase) { listener.backspace() }) to LayoutParams(dp(64), dp(40)),
            ).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), 0, dp(6), 0)
            },
            LayoutParams(MATCH, dp(50)),
        )
        // Touches on the gaps must not reach the keys behind.
        isClickable = true
    }

    fun refresh() {
        clips = store.all
        empty.visibility = if (clips.isEmpty()) VISIBLE else GONE
        clear.visibility = if (clips.any { !it.pinned }) VISIBLE else INVISIBLE
        cards.notifyDataSetChanged()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val (bottom, side) = Insets.of(insets)
        setPadding(side.toInt(), 0, side.toInt(), bottom.toInt())
        return insets
    }

    private inner class Card : LinearLayout(context) {
        private var clip: Clip? = null
        private val body = text(14.5f, palette.ink).apply {
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        private val pin = icon(Icons.pin, palette.hint, R.string.pin) { clip?.let(store::pin) }

        init {
            background = pressable(palette.key, 12)
            layoutParams = android.widget.AbsListView.LayoutParams(MATCH, dp(84))
            addView(body, LayoutParams(0, MATCH, 1f))
            val side = LinearLayout(context).apply { orientation = VERTICAL }
            side.addView(pin, LayoutParams(dp(38), 0, 1f))
            side.addView(icon(Icons.cross, palette.hint, R.string.remove, .7f) { clip?.let(store::remove) }, LayoutParams(dp(38), 0, 1f))
            addView(side, LayoutParams(WRAP, MATCH))
            button(this) { clip?.let(listener::paste) }
        }

        fun show(c: Clip) {
            clip = c
            body.text = c.text.take(200)
            pin.colour = if (c.pinned) palette.accent else palette.hint
            pin.filled = c.pinned
            pin.contentDescription = context.getString(if (c.pinned) R.string.unpin else R.string.pin)
            pin.invalidate()
        }
    }

    private fun row(vararg views: Pair<View, LayoutParams>) = LinearLayout(context).apply {
        views.forEach { addView(it.first, it.second) }
    }

    private fun text(size: Float, color: Int, weight: Int = 450) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        typeface = Fonts.get(context, Fonts.BANGLA, weight.coerceAtLeast(500))
        includeFontPadding = false
    }

    private fun pressable(color: Int, radius: Int) = RippleDrawable(
        ColorStateList.valueOf(palette.pressed),
        GradientDrawable().apply { setColor(color); cornerRadius = radius * density }, null,
    )

    private fun <V : View> key(v: V): V = v.apply {
        background = pressable(palette.quietKey, 10)
        if (this is TextView) gravity = Gravity.CENTER
    }

    private fun <V : View> button(v: V, act: () -> Unit): V = v.apply {
        if (this is TextView && background == null) {
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
        }
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            act()
        }
    }

    private inner class IconView(val build: Path.() -> Unit, var colour: Int, val scale: Float) : View(context) {
        var filled = false
        private val icons = Icons(density)
        override fun onDraw(c: Canvas) =
            icons.draw(c, width / 2f, height / 2f, colour, filled, scale * .92f, build)
    }

    private fun icon(build: Path.() -> Unit, color: Int, name: Int, scale: Float = 1f, act: () -> Unit) =
        button(IconView(build, color, scale), act).apply { contentDescription = context.getString(name) }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
