package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The first run: turn it on, say how you type, write a line. */
class WelcomeActivity : PageActivity() {
    private val prefs by lazy { Prefs(this) }
    private val body by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private val dots by lazy { Dots() }
    private val main = Handler(Looper.getMainLooper())
    private lateinit var back: View
    private lateinit var language: TextView
    private lateinit var scroll: ScrollView
    private var at = TURN_ON
    private var enable: TextView? = null
    private var choose: TextView? = null
    /** Only the step at hand is explained. */
    private var notes: List<TextView> = emptyList()
    private var drill: Drill? = null
    /** Where the writing goes on. */
    private var line = 0
    private var begin: TextView? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (prefs.welcome == Prefs.NEVER) prefs.welcome = Prefs.STARTED
        at = state?.getInt(AT) ?: if (chosen) HOW else TURN_ON
        line = state?.getInt(LINE) ?: 0
        back = IconButton(this, Icons.back, R.string.go_back) { if (at == TURN_ON) finish() else go(at - 1) }
        language = text(16f, R.string.other_language, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { Languages.choose(this@WelcomeActivity, getString(R.string.other_language_tag)) }
        }
        scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(back, LinearLayout.LayoutParams(dp(52), dp(52)))
            addView(dots, LinearLayout.LayoutParams(0, dp(52), 1f))
            addView(language, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar)
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        spread { l, t, r, b ->
            root.setPadding(l, t, r, b)
            scroll.setPadding(dp(20), 0, dp(20), 0)
            bar.visibility = if (cramped(b)) View.GONE else View.VISIBLE
        }
        go(at)
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putInt(AT, at)
        out.putInt(LINE, drill?.at ?: 0)
        super.onSaveInstanceState(out)
    }

    private fun go(to: Int) {
        at = to
        main.removeCallbacksAndMessages(null)
        body.removeAllViews()
        scroll.scrollTo(0, 0)
        enable = null
        choose = null
        drill = null
        begin = null
        when (at) {
            TURN_ON -> turnOn()
            HOW -> how()
            WRITE -> write()
            else -> ready()
        }
        if (at != WRITE) input.hideSoftInputFromWindow(body.windowToken, 0)
        dots.contentDescription = getString(R.string.step_of, step + 1, WRITE + 1)
        dots.invalidate()
        colour(body)
        dress()
        showKeyboard()
    }

    /** What comes after the writing belongs to it. */
    private val step get() = minOf(at, WRITE)

    // ---- 1. Turn it on ----

    private fun turnOn() = body.run {
        addView(logo(), LinearLayout.LayoutParams(WRAP_CONTENT, dp(60)).apply { gravity = Gravity.CENTER; topMargin = dp(14) })
        addView(text(16f, R.string.welcome_line).apply { gravity = Gravity.CENTER }, wide(top = 12, bottom = 22))
        enable = button(R.string.step_enable) { openSettings() }.also { addView(it, wide()) }
        notes = listOf(R.string.step_enable_note, R.string.step_choose_note).map {
            text(15f, it).apply { tag = NOTE; setLineSpacing(0f, 1.12f); setPadding(dp(18), dp(8), dp(18), dp(8)) }
        }
        addView(notes[0], wide())
        choose = button(R.string.step_choose) { input.showInputMethodPicker() }.also { addView(it, wide(top = 10)) }
        addView(notes[1], wide(bottom = 18))
    }

    private fun openSettings() {
        startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        // Come back by ourselves once it is on, so nobody has to find the way. Where the phone forbids that, Back works.
        val end = SystemClock.uptimeMillis() + PATIENCE
        main.post(object : Runnable {
            override fun run() {
                if (enabled) startActivity(Intent(this@WelcomeActivity, WelcomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                else if (SystemClock.uptimeMillis() < end) main.postDelayed(this, 400)
            }
        })
    }

    // ---- 2. How do you type now? ----

    private fun how() = body.run {
        addView(text(26f, R.string.how, bold = true), wide(top = 10, bottom = 4))
        addView(text(15f, R.string.how_note).apply { tag = NOTE }, wide(bottom = 14))
        for (h in How.entries) addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = CARD
            background = card(0)
            minimumHeight = dp(68)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            addView(text(18f, h.title, bold = true))
            addView(text(15f, h.note).apply { tag = NOTE }, wide(top = 2))
            setOnClickListener {
                h.set(prefs)
                go(WRITE)
            }
        }, wide(bottom = 10))
    }

    enum class How(val title: Int, val note: Int, private val layout: Int, private val smart: Boolean, private val hints: Boolean) {
        LOOSE(R.string.how_loose, R.string.how_loose_note, Core.PHONETIC, true, false),
        EXACT(R.string.how_exact, R.string.how_exact_note, Core.PHONETIC, false, false),
        PROBHAT(R.string.how_probhat, R.string.how_probhat_note, Core.PROBHAT, true, false),
        /** Each key shows the letter it writes next. */
        NEW(R.string.how_new, R.string.how_new_note, Core.PHONETIC, true, true);

        fun set(p: Prefs) {
            p.layout = layout
            p.smart = smart
            p.hints = hints
        }
    }

    // ---- 3. Write ----

    private fun write() = body.run {
        val layout = if (prefs.layout == Core.PROBHAT) Core.PROBHAT else Core.PHONETIC
        drill = Drill(this@WelcomeActivity, Lessons.of(layout)[0], layout, line, ::finished).also { addView(it, wide(top = 2)) }
        line = 0
        addView(text(15f, R.string.later, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setOnClickListener { leave() }
        }, wide(top = 4))
    }

    private fun showKeyboard() {
        if (at == WRITE && hasWindowFocus()) drill?.start()
    }

    private fun finished() {
        val layout = if (prefs.layout == Core.PROBHAT) Core.PROBHAT else Core.PHONETIC
        prefs.lessons += "$layout-0"
        prefs.welcome = Prefs.DONE
        go(READY)
    }

    private fun ready() = body.run {
        addView(text(28f, R.string.well_done, bold = true).apply { gravity = Gravity.CENTER }, wide(top = 40))
        addView(text(17f, R.string.ready).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.12f) }, wide(top = 8, bottom = 28))
        begin = button(R.string.begin) { leave() }.apply { gravity = Gravity.CENTER }.also { addView(it, wide()) }
        addView(text(16f, R.string.more_practice, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
            minHeight = dp(56)
            setOnClickListener {
                startActivity(Intent(context, PracticeActivity::class.java))
                leave()
            }
        }, wide(top = 6))
    }

    private fun leave() {
        prefs.welcome = Prefs.DONE
        finish()
    }

    // ---- All ----

    private fun dress() {
        wear()
        language.text = getString(R.string.other_language)
        val done = chosen
        enable?.let { step(it, R.string.step_enable, enabled) }
        choose?.let {
            it.isEnabled = enabled
            step(it, R.string.step_choose, done)
        }
        notes.forEachIndexed { i, v -> v.visibility = if ((i == 1) == enabled && !done) View.VISIBLE else View.GONE }
        drill?.show()
        begin?.let(::lit)
        // Long enough to see the second tick.
        if (at == TURN_ON && done) main.postDelayed({ if (at == TURN_ON) go(HOW) }, 600)
        if (at != TURN_ON && !done) go(TURN_ON)
    }

    override fun onResume() {
        super.onResume()
        dress()
    }

    /** The system's list of keyboards is a window over ours, so this runs when it closes. */
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (!focused) return
        dress()
        showKeyboard()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** Which of the three steps this is. */
    @SuppressLint("ViewConstructor")
    private inner class Dots : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val p = worn ?: return
            val gap = 10 * density
            var x = (width - (28 + 8 + 8) * density - 2 * gap) / 2
            for (i in TURN_ON..WRITE) {
                val w = (if (i == step) 28 else 8) * density
                paint.color = if (i <= at) p.accent else p.hint
                paint.alpha = if (i <= at) 255 else 90
                c.drawRoundRect(x, height / 2f - 4 * density, x + w, height / 2f + 4 * density, 4 * density, 4 * density, paint)
                x += w + gap
            }
        }
    }

    private companion object {
        const val AT = "at"
        const val LINE = "line"
        const val TURN_ON = 0
        const val HOW = 1
        const val WRITE = 2
        const val READY = 3
        const val PATIENCE = 120_000L
    }
}
