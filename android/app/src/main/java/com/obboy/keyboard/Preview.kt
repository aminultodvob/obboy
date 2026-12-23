package com.obboy.keyboard

import android.content.Context
import android.graphics.Outline
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

/** The real keyboard, a little smaller, with the settings as they are now. It only shows, and types nothing. */
class Preview(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    private val core = Core()
    private var keys: KeyboardView? = null
    private var worn: Palette? = null

    init {
        clipToOutline = true
        elevation = 6 * resources.displayMetrics.density
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, 18 * resources.displayMetrics.density)
        }
    }

    fun refresh(p: Palette = Themes.current(context)) {
        if (p !== worn) {
            worn = p
            removeAllViews()
            keys = KeyboardView(context, core, Nobody, p).also {
                it.pivotX = 0f
                it.pivotY = 0f
                it.slides = true
                addView(it)
            }
        }
        val prefs = Prefs(context)
        core.digits(prefs.digits)
        core.layout(prefs.layout)
        keys?.run {
            numberRow = prefs.numberRow
            languageKey = prefs.languageKey
            living = prefs.hints
            signs = prefs.signs
            hand = prefs.hand
            hears = prefs.voice
            tallness = prefs.heightNow / 100f
            large = prefs.large
            startField(prefs.layout, Core.TEXT, KeyboardView.Action.SEND, false)
        }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val wide = MeasureSpec.getSize(widthSpec)
        val screen = resources.displayMetrics.widthPixels
        val scale = wide / screen.toFloat()
        val child = keys ?: return setMeasuredDimension(wide, 0)
        child.measure(MeasureSpec.makeMeasureSpec(screen, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        child.scaleX = scale
        child.scaleY = scale
        setMeasuredDimension(wide, (child.measuredHeight * scale).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        keys?.run { layout(0, 0, measuredWidth, measuredHeight) }
    }

    override fun onInterceptTouchEvent(e: MotionEvent) = true

    private object Nobody : KeyboardView.Listener {
        override fun key(code: Char) = Unit
        override fun text(s: String) = Unit
        override fun space() = Unit
        override fun enter() = Unit
        override fun backspace() = Unit
        override fun moveCursor(forward: Boolean) = false
        override fun language(step: Int) = Unit
        override fun pick(index: Int) = Unit
        override fun openEmoji() = Unit
        override fun openClips() = Unit
        override fun openThemes() = Unit
        override fun pasteFresh() = Unit
        override fun closeSearch() = Unit
        override fun menu(choice: Int) = Unit
        override fun nextKeyboard() = Unit
    }
}
