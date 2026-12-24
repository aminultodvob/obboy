package com.obboy.keyboard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView

/** A panel that stands where the keys are: a title, its contents, and the way back. */
@SuppressLint("ViewConstructor")
abstract class Sheet(context: Context, worn: Palette) : LinearLayout(context) {
    protected val palette = worn.page

    /** The keys' own, once the panel is put together, so that the person's setting holds here too. */
    var feedback = Feedback(this)

    interface Listener {
        fun closeSheet()
        fun backspace()
    }

    private val density = resources.displayMetrics.density
    protected fun dp(v: Int) = (v * density).toInt()

    init {
        orientation = VERTICAL
        background = Skin(palette, density).drawable()
        // Touches on the gaps must not reach the keys behind.
        isClickable = true
    }

    protected fun header(title: Int, action: View, close: () -> Unit) = addView(
        row(
            icon(Icons.back, palette.quiet, R.string.back, act = close) to LayoutParams(dp(46), MATCH),
            text(16f, palette.ink, 600).apply {
                setText(title)
                gravity = Gravity.CENTER_VERTICAL
            } to LayoutParams(0, MATCH, 1f),
            action to LayoutParams(WRAP, MATCH),
        ),
        LayoutParams(MATCH, dp(46)),
    )

    protected fun footer(note: Int, listener: Listener) = addView(
        row(
            button(key(text(15.5f, palette.quiet, 600).apply { setText(R.string.letters) })) { listener.closeSheet() }
                to LayoutParams(dp(64), dp(40)),
            text(12.5f, palette.hint).apply {
                setText(note)
                gravity = Gravity.CENTER
                setPadding(dp(6), 0, dp(6), 0)
            } to LayoutParams(0, MATCH, 1f),
            eraser(listener) to LayoutParams(dp(64), dp(40)),
        ).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), 0)
        },
        LayoutParams(MATCH, dp(50)),
    )

    /** Erases as soon as it is touched, and goes on for as long as it is held, like the one among the keys. */
    @SuppressLint("ClickableViewAccessibility") // A click without a finger erases once.
    protected fun eraser(listener: Listener): View = key(IconView(Icons.backspace, palette.quiet, 1f)).apply {
        contentDescription = context.getString(R.string.erase)
        val again = object : Runnable {
            override fun run() {
                listener.backspace()
                postDelayed(this, AGAIN)
            }
        }
        setOnClickListener { listener.backspace() }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    feedback.tap()
                    listener.backspace()
                    v.postDelayed(again, HELD)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    v.removeCallbacks(again)
                }
            }
            true
        }
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) { v.removeCallbacks(again) }
        })
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val (bottom, side) = Insets.of(insets)
        setPadding(side.toInt(), 0, side.toInt(), bottom.toInt())
        return insets
    }

    protected fun row(vararg views: Pair<View, LayoutParams>) = LinearLayout(context).apply {
        views.forEach { addView(it.first, it.second) }
    }

    protected fun text(size: Float, color: Int, weight: Int = 450) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        typeface = Fonts.get(context, Fonts.BANGLA, weight.coerceAtLeast(500))
        includeFontPadding = false
    }

    protected fun pressable(color: Int, radius: Int) = RippleDrawable(
        ColorStateList.valueOf(palette.pressed),
        GradientDrawable().apply { setColor(color); cornerRadius = radius * density }, null,
    )

    protected fun <V : View> key(v: V): V = v.apply {
        background = pressable(palette.quietKey, 10)
        if (this is TextView) gravity = Gravity.CENTER
    }

    protected fun <V : View> button(v: V, act: () -> Unit): V = v.apply {
        if (this is TextView && background == null) {
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
        }
        setOnClickListener {
            feedback.tap()
            act()
        }
    }

    protected inner class IconView(val build: Path.() -> Unit, var colour: Int, val scale: Float) : View(context) {
        var filled = false
        private val icons = Icons(density)
        override fun onDraw(c: Canvas) =
            icons.draw(c, width / 2f, height / 2f, colour, filled, scale * .92f, build)
    }

    protected fun icon(build: Path.() -> Unit, color: Int, name: Int, scale: Float = 1f, act: () -> Unit) =
        button(IconView(build, color, scale), act).apply { contentDescription = context.getString(name) }

    companion object {
        @JvmStatic protected val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        @JvmStatic protected val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val HELD = 340L
        private const val AGAIN = 60L

        /** Comes in softly over what was there, and then calls [done]. */
        fun appear(v: View, done: () -> Unit = {}) {
            v.animate().cancel()
            v.alpha = 1f
            if (!ValueAnimator.areAnimatorsEnabled() || !v.isAttachedToWindow) return done()
            v.alpha = 0f
            v.animate().alpha(1f).setDuration(110).withEndAction(done).start()
        }
    }
}
