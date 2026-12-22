package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.widget.FrameLayout

/** The keys and the emoji, one in front of the other, always the same size. */
@SuppressLint("ViewConstructor")
class Panel(context: Context, val keys: KeyboardView, listener: EmojiView.Listener) : FrameLayout(context) {
    val emoji = EmojiView(context, keys.palette, listener)

    init {
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(emoji, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        emoji.visibility = INVISIBLE
        // Ready before the first tap on the emoji key.
        EmojiStore.load { }
    }

    /** As tall as the keys. The emoji would take the whole screen if asked. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        keys.measure(widthSpec, heightSpec)
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(keys.measuredHeight, MeasureSpec.EXACTLY))
    }

    val showsEmoji get() = emoji.visibility == VISIBLE

    fun show(emojis: Boolean) {
        if (emojis == showsEmoji) return
        keys.cancelAll()
        if (emojis) emoji.open()
        emoji.visibility = if (emojis) VISIBLE else INVISIBLE
        keys.visibility = if (emojis) INVISIBLE else VISIBLE
    }
}
