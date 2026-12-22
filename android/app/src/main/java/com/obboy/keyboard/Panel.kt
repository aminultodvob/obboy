package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.widget.FrameLayout

/** The keys, the emoji and the clipboard, one in front of the others, always the same size. */
@SuppressLint("ViewConstructor")
class Panel(
    context: Context,
    val keys: KeyboardView,
    listener: EmojiView.Listener,
    clipStore: ClipStore,
    clipListener: ClipView.Listener,
) : FrameLayout(context) {
    val emoji = EmojiView(context, keys.palette, listener)
    val clips = ClipView(context, keys.palette, clipStore, clipListener)

    init {
        for (v in listOf(keys, emoji, clips)) addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        show(keys)
        // Ready before the first tap on the emoji key.
        EmojiStore.load { }
    }

    /** As tall as the keys. The others would take the whole screen if asked. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        keys.measure(widthSpec, heightSpec)
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(keys.measuredHeight, MeasureSpec.EXACTLY))
    }

    fun show(front: View) {
        if (front !== keys) keys.cancelAll()
        if (front === emoji && emoji.visibility != VISIBLE) emoji.open()
        if (front === clips) clips.refresh()
        for (v in listOf(keys, emoji, clips)) v.visibility = if (v === front) VISIBLE else INVISIBLE
    }
}
