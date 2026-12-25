package com.obboy.keyboard

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Path
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** The front page: turning the keyboard on, how it looks now, and a door to everything else. */
class MainActivity : PageActivity() {
    private val prefs by lazy { Prefs(this) }
    private val preview by lazy { Preview(this, null) }
    private lateinit var state: TextView
    private lateinit var enable: TextView
    private lateinit var choose: TextView
    private lateinit var theme: TextView
    private lateinit var layout: TextView

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        // Someone who already types with it knows the way.
        if (prefs.welcome == Prefs.NEVER && chosen) prefs.welcome = Prefs.DONE
        if (saved == null && prefs.welcome != Prefs.DONE) open(WelcomeActivity::class.java)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val page = PageScroll(this).apply { addView(list) }
        val root = FrameLayout(this).apply { addView(page) }

        state = text(14f, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
        }
        var taps = 0
        list.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(logo().apply { setOnClickListener { if (++taps % 7 == 0) showFeel(prefs) } }, LinearLayout.LayoutParams(WRAP_CONTENT, dp(42)))
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(state, LinearLayout.LayoutParams(WRAP_CONTENT, dp(34)))
        }, wide(top = 16, bottom = 8))

        enable = button(R.string.step_enable) { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        choose = button(R.string.step_choose) { input.showInputMethodPicker() }
        list.addView(enable, wide(top = 4))
        list.addView(choose, wide(top = 8))

        list.addView(TryBox(this).apply {
            id = R.id.try_here
            tag = CARD
            background = card(0)
            setHint(R.string.try_here)
            defaultFocusHighlightEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minHeight = dp(56)
            textSize = 18f
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }, wide(top = 8))

        theme = text(16f, bold = true)
        layout = text(16f, bold = true)
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = CARD
            background = card(0)
            addView(FrameLayout(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                setPadding(dp(8), dp(8), dp(8), 0)
                clipToPadding = false
                addView(preview)
                setOnClickListener { open(ThemesActivity::class.java) }
            })
            addView(LinearLayout(context).apply {
                addView(now(Icons.palette, R.string.theme, theme) { open(ThemesActivity::class.java) }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
                addView(now(Icons.keyboard, R.string.layout, layout) { chooseLayout() }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }, wide(top = 12))

        list.addView(LinearLayout(this).apply {
            tag = CARD
            background = card(0)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(Glyph(Icons.pen, 1.1f), LinearLayout.LayoutParams(dp(34), dp(36)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                addView(text(16f, R.string.practice, bold = true))
                addView(text(14f, R.string.practice_note).apply { tag = NOTE })
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            setOnClickListener { open(PracticeActivity::class.java) }
        }, wide(top = 12))

        val doors = listOf(
            door(Icons.palette, R.string.themes) { open(ThemesActivity::class.java) },
            door(Icons.keyboard, R.string.keys) { open(SettingsActivity.Part.KEYS) },
            door(Icons.words, R.string.words) { open(SettingsActivity.Part.WORDS) },
            door(Icons.microphone, R.string.voice) { open(SettingsActivity.Part.VOICE) },
            door(Icons.buzz, R.string.touch) { open(SettingsActivity.Part.TOUCH) },
            door(Icons.clipboard, R.string.clips) { open(SettingsActivity.Part.CLIPS) },
        )
        // Three in a row, all six where there is room, and two where large letters need more of it.
        val room = resources.configuration.run { screenWidthDp / fontScale }
        val columns = if (room >= 600) 6 else if (room >= 290) 3 else 2
        for ((i, line) in doors.chunked(columns).withIndex()) list.addView(LinearLayout(this).apply {
            line.forEachIndexed { j, v ->
                addView(v, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { if (j > 0) marginStart = dp(8) })
            }
        }, wide(top = if (i == 0) 12 else 8))

        list.addView(text(14f, R.string.privacy).apply {
            tag = NOTE
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(20), dp(12), 0)
        }, wide())
        fun link(name: Int, act: () -> Unit) = list.addView(text(14f, name, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setOnClickListener { act() }
        }, wide())
        link(R.string.privacy_title) { open(PrivacyActivity::class.java) }
        link(R.string.other_language) { Languages.choose(this, getString(R.string.other_language_tag)) }
        link(R.string.licences) { showLicences() }

        setContentView(root)
        spread { l, t, r, b ->
            root.setPadding(0, t, 0, 0)
            page.setPadding(dp(16) + l, 0, dp(16) + r, dp(8) + b)
        }
    }

    private fun open(page: Class<*>) = startActivity(Intent(this, page))
    private fun open(part: SettingsActivity.Part) =
        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.PART, part.ordinal))

    /** What is in use now. A tap changes it. */
    private fun now(icon: Path.() -> Unit, name: Int, value: TextView, act: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(8), dp(12))
        addView(Glyph(icon), LinearLayout.LayoutParams(dp(30), dp(30)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), 0, 0, 0)
            addView(text(13f, name).apply { tag = NOTE })
            addView(value.apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        foreground = card(0)
        setOnClickListener { act() }
    }

    private fun door(icon: Path.() -> Unit, name: Int, act: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        tag = CARD
        background = card(0)
        minimumHeight = dp(96)
        setPadding(dp(6), dp(14), dp(6), dp(10))
        addView(Glyph(icon, 1.25f), LinearLayout.LayoutParams(dp(40), dp(36)))
        addView(text(14f, name, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setOnClickListener { act() }
    }

    /** One of our line icons, in the theme's accent. */
    @SuppressLint("ViewConstructor")
    private inner class Glyph(private val icon: Path.() -> Unit, private val scale: Float = 1f) : View(this) {
        private val icons = Icons(density)
        override fun onDraw(c: Canvas) = icons.draw(c, width / 2f, height / 2f, worn?.accent ?: 0, scale = scale, build = icon)
    }

    private fun chooseLayout() {
        val names = LAYOUTS.map(::getString).toTypedArray()
        AlertDialog.Builder(this).setTitle(R.string.layout_choose)
            .setSingleChoiceItems(names, prefs.layout.coerceIn(LAYOUTS.indices)) { d, i ->
                prefs.layout = i
                d.dismiss()
                dress()
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun showLicences() {
        val text = assets.open("licences.txt").bufferedReader().use { it.readText() }
        AlertDialog.Builder(this).setTitle(R.string.licences).setMessage(text).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun slid(act: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, byUser: Boolean) = act(value)
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    }

    /** Behind seven taps on the name: the numbers of [Feel], to try on a real phone. Not for users, so not translated. */
    @android.annotation.SuppressLint("SetTextI18n")
    private fun showFeel(prefs: Prefs) {
        Feel.load(prefs)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), 0) }
        for (k in Feel.ALL) {
            val name = text(15f)
            fun show() { name.text = "${k.name}: ${k.now} (${k.usual})" }
            show()
            list.addView(name)
            list.addView(SeekBar(this).apply {
                max = k.high - k.low
                progress = k.now - k.low
                contentDescription = k.name
                setOnSeekBarChangeListener(slid { Feel.set(prefs, k, k.low + it); show() })
            })
        }
        AlertDialog.Builder(this).setTitle("Feel").setView(ScrollView(this).apply { addView(list) })
            .setNeutralButton("Reset") { _, _ -> Feel.ALL.forEach { Feel.set(prefs, it, it.usual) } }
            .setPositiveButton(android.R.string.ok, null).show()
    }

    /** The page wears the keyboard's theme, and says what is in use. */
    private fun dress() {
        wear()
        theme.text = Themes.current(this).title(this)
        layout.setText(LAYOUTS[prefs.layout.coerceIn(LAYOUTS.indices)])
        preview.refresh()
        showSteps()
    }

    private val again = Runnable { dress() }
    /** The keyboard changes themes and layouts too, while this page is open above it. Not in the middle of its work. */
    private val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        preview.removeCallbacks(again)
        preview.post(again)
    }

    override fun onResume() {
        super.onResume()
        dress()
        prefs.store.registerOnSharedPreferenceChangeListener(changed)
    }

    override fun onPause() {
        prefs.store.unregisterOnSharedPreferenceChangeListener(changed)
        super.onPause()
    }

    /** The system's keyboard chooser is a window over ours, so this runs when it closes. */
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        // The theme may have been changed from the keyboard.
        if (focused) dress()
    }

    private fun showSteps() {
        val p = worn ?: return
        // Once it is on there is nothing left to do here.
        val chosen = chosen
        enable.visibility = if (chosen) View.GONE else View.VISIBLE
        choose.visibility = enable.visibility
        choose.isEnabled = enabled
        step(enable, R.string.step_enable, enabled)
        step(choose, R.string.step_choose, chosen)
        state.setText(if (chosen) R.string.active else R.string.not_active)
        state.setTextColor(if (chosen) p.onAction else p.ink)
        state.background = card(if (chosen) p.action else p.chosen, 17)
    }

    private companion object {
        val LAYOUTS = listOf(R.string.phonetic, R.string.probhat, R.string.english)
    }
}
