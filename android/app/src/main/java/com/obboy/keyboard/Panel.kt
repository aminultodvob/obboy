package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView

/** The keys, the emoji, the clipboard, the themes and the height, one in front of the others, always the same size. */
@SuppressLint("ViewConstructor")
class Panel(
    context: Context,
    private val clipStore: ClipStore,
    private val host: Host,
    private val makeKeys: (Palette) -> KeyboardView,
) : FrameLayout(context) {
    interface Host : EmojiView.Listener, ClipView.Listener, ThemeView.Listener, SizeView.Listener

    lateinit var palette: Palette
        private set
    lateinit var keys: KeyboardView
        private set
    lateinit var emoji: EmojiView
        private set
    lateinit var clips: ClipView
        private set
    lateinit var themes: ThemeView
        private set
    lateinit var size: SizeView
        private set
    private val layers get() = listOf(keys, emoji, clips, themes, size)
    private var insets: WindowInsets? = null

    init {
        dress(Themes.current(context))
        show(keys)
        // Ready before the first tap on the emoji key.
        EmojiStore.load { }
    }

    /** Puts on a theme. The old look fades away over the new one, and whatever was open stays open. */
    fun dress(p: Palette) {
        val before = if (isLaidOut && width > 0) picture() else null
        val front = if (childCount == 0) 0 else layers.indexOfLast { it.visibility == VISIBLE }
        val scroll = if (childCount == 0) null else themes.scroll
        if (childCount > 0) keys.cancelAll()
        removeAllViews()
        palette = p
        keys = makeKeys(p)
        emoji = EmojiView(context, p, host)
        clips = ClipView(context, p, clipStore, host)
        themes = ThemeView(context, p, host)
        size = SizeView(context, p, host) { keys }
        emoji.feedback = keys.feedback
        for (v in listOf(clips, themes, size)) v.feedback = keys.feedback
        for (v in layers) addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        insets?.let { i -> layers.forEach { it.dispatchApplyWindowInsets(i) } }
        show(layers[front])
        scroll?.let { themes.scroll = it }
        if (before == null) return
        val old = ImageView(context).apply { setImageBitmap(before) }
        addView(old, LayoutParams(width, height))
        old.animate().alpha(0f).setDuration(240).withEndAction { removeView(old) }
    }

    private fun picture() = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        this.insets = insets
        return super.dispatchApplyWindowInsets(insets)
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
        if (front === size) size.open()
        // The keys stay in sight while their size is changed, but only to the eye.
        for (v in layers) v.visibility = if (v === front || front === size && v === keys) VISIBLE else INVISIBLE
        keys.importantForAccessibility = if (front === size) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_YES
    }
}
