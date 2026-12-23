package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt

/** Lies over the keys like tracing paper: drag anywhere, and the keyboard follows the finger. */
@SuppressLint("ViewConstructor")
class SizeView(context: Context, palette: Palette, private val listener: Listener, private val keys: () -> KeyboardView) :
    Sheet(context, palette) {

    interface Listener : Sheet.Listener {
        /** The keys' height in percent of the usual. Not [settled] while the finger is still down. */
        fun resize(percent: Int, settled: Boolean)
    }

    private val number = text(26f, this.palette.ink, 600).apply { gravity = Gravity.CENTER }
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var percent = 100
    private var from = 0f
    private var began = 0
    private var dragging = false

    init {
        // The keys show through, so that their size can be seen.
        setBackgroundColor(this.palette.ground and 0xFFFFFF or (0x80 shl 24))
        gravity = Gravity.CENTER
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(10), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(this@SizeView.palette.key)
                cornerRadius = dp(22).toFloat()
            }
            elevation = dp(6).toFloat()
        }
        addView(card, LayoutParams(WRAP, WRAP))
        val handle = View(context).apply {
            background = GradientDrawable().apply { setColor(this@SizeView.palette.accent); cornerRadius = dp(3).toFloat() }
        }
        card.addView(handle, LayoutParams(dp(40), dp(4)))
        card.addView(
            row(
                button(round("−", R.string.size_less)) { step(-STEP) } to LayoutParams(dp(44), dp(44)),
                number to LayoutParams(dp(108), MATCH),
                button(round("+", R.string.size_more)) { step(STEP) } to LayoutParams(dp(44), dp(44)),
            ),
            LayoutParams(WRAP, dp(44)).apply { topMargin = dp(8) },
        )
        card.addView(text(13f, this.palette.quiet).apply { setText(R.string.size_note) }, LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        card.addView(
            row(
                button(pill(R.string.size_usual, this.palette.quiet, this.palette.ground)) { set(100, true) } to LayoutParams(WRAP, dp(40)),
                button(pill(R.string.done, this.palette.onAction, this.palette.action)) { listener.closeSheet() }
                    to LayoutParams(WRAP, dp(40)).apply { marginStart = dp(10) },
            ),
            LayoutParams(WRAP, WRAP).apply { topMargin = dp(8) },
        )
    }

    private fun round(sign: String, name: Int) = text(24f, palette.ink, 600).apply {
        text = sign
        gravity = Gravity.CENTER
        background = pressable(palette.ground, 22)
        contentDescription = context.getString(name)
    }

    private fun pill(name: Int, ink: Int, ground: Int) = text(15f, ink, 600).apply {
        setText(name)
        gravity = Gravity.CENTER
        setPadding(dp(20), 0, dp(20), 0)
        background = pressable(ground, 20)
    }

    fun open() = tell((keys().tallness * 100).roundToInt())

    private fun tell(p: Int) {
        percent = p
        number.text = NumberFormat.getPercentInstance(resources.configuration.locales[0]).format(p / 100.0)
    }

    private fun step(by: Int) = set(percent + by, true)

    private fun set(to: Int, settled: Boolean) {
        val now = to.coerceIn(LOWEST, keys().tallest)
        if (now != percent) {
            // The usual height can be felt in passing.
            if (now == 100 || (now > 100) != (percent > 100)) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            tell(now)
        } else if (!settled) return
        listener.resize(now, settled)
    }

    /** Buttons get taps, everything that moves is ours. */
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        follow(e)
        return dragging
    }

    @SuppressLint("ClickableViewAccessibility") // The two buttons do the same without a drag.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        follow(e)
        return true
    }

    /** By the place on the screen: the view itself moves under the finger. */
    private fun follow(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                from = e.rawY
                began = percent
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.rawY - from) > slop) {
                    dragging = true
                    from = e.rawY
                }
                if (dragging) set(began + ((from - e.rawY) / keys().usual * 100).roundToInt(), false)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) set(percent, true)
        }
    }

    companion object {
        const val LOWEST = 80
        const val TALLEST = 130
        const val STEP = 5
    }
}
