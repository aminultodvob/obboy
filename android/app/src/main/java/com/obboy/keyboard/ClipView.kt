package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout

/** Everything copied lately, as cards. Tap one to paste it. */
@SuppressLint("ViewConstructor")
class ClipView(
    context: Context, palette: Palette, private val store: ClipStore, private val listener: Listener,
) :
    Sheet(context, palette) {

    interface Listener : Sheet.Listener {
        fun paste(c: Clip)
    }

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
        header(R.string.clips, clear) { listener.closeSheet() }
        val grid = GridView(context).apply {
            // Two on most phones. In any of them a phone number stays in one piece.
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(150)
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
        footer(R.string.clips_note, listener)
    }

    /** The pictures among them, for as long as somebody looks. */
    private val pictures = HashMap<String, Bitmap?>()

    override fun onVisibilityChanged(changed: View, visibility: Int) {
        super.onVisibilityChanged(changed, visibility)
        if (visibility != VISIBLE) pictures.clear()
    }

    fun refresh() {
        clips = store.all
        empty.visibility = if (clips.isEmpty()) VISIBLE else GONE
        clear.visibility = if (clips.any { !it.pinned }) VISIBLE else INVISIBLE
        cards.notifyDataSetChanged()
    }

    private inner class Card : LinearLayout(context) {
        private var clip: Clip? = null
        private val body = text(14.5f, palette.ink).apply {
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        private val image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { setColor(palette.ground); cornerRadius = dp(10).toFloat() }
            clipToOutline = true
            contentDescription = context.getString(R.string.picture)
        }
        private val pin = icon(Icons.pin, palette.hint, R.string.pin) { clip?.let(store::pin) }

        init {
            background = pressable(palette.chosen, 14)
            layoutParams = android.widget.AbsListView.LayoutParams(MATCH, dp(84))
            addView(body, LayoutParams(0, MATCH, 1f))
            addView(image, LayoutParams(0, MATCH, 1f).apply { setMargins(dp(6), dp(6), 0, dp(6)) })
            val side = LinearLayout(context).apply { orientation = VERTICAL }
            side.addView(pin, LayoutParams(dp(38), 0, 1f))
            side.addView(icon(Icons.cross, palette.hint, R.string.remove, .7f) { clip?.let(store::remove) }, LayoutParams(dp(38), 0, 1f))
            addView(side, LayoutParams(WRAP, MATCH))
            button(this) { clip?.let(listener::paste) }
        }

        fun show(c: Clip) {
            clip = c
            body.text = c.text.take(200)
            body.visibility = if (c.picture == null) VISIBLE else GONE
            image.visibility = if (c.picture == null) GONE else VISIBLE
            image.setImageBitmap(c.picture?.let(pictures::get))
            if (c.picture != null && c.picture !in pictures) {
                pictures[c.picture] = null
                store.look(c, dp(84)) {
                    pictures[c.picture] = it
                    if (clip === c) image.setImageBitmap(it)
                }
            }
            pin.colour = if (c.pinned) palette.accent else palette.hint
            pin.filled = c.pinned
            pin.contentDescription = context.getString(if (c.pinned) R.string.unpin else R.string.pin)
            pin.invalidate()
        }
    }
}
