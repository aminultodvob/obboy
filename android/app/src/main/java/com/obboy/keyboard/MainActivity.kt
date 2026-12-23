package com.obboy.keyboard

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.NumberFormat

/** Turning the keyboard on, and the few settings that exist so far. */
class MainActivity : PageActivity() {
    private val input by lazy { getSystemService(InputMethodManager::class.java) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)
        val root = findViewById<View>(R.id.root)
        val pad = root.paddingLeft
        spread { l, t, r, b -> root.setPadding(pad + l, pad + t, pad + r, pad + b) }

        findViewById<Button>(R.id.enable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.choose).setOnClickListener { input.showInputMethodPicker() }

        val prefs = Prefs(this)
        findViewById<View>(R.id.themes_all).setOnClickListener { startActivity(Intent(this, ThemesActivity::class.java)) }
        findViewById<Switch>(R.id.theme_auto).setOnCheckedChangeListener { _, on ->
            if (on != Prefs(this).autoTheme) Themes.follow(this, on)
            dress()
        }
        switch(R.id.key_shapes, R.string.key_shapes, R.string.key_shapes_note, prefs.keyShapes) { prefs.keyShapes = it }
        switch(R.id.number_row, R.string.number_row, R.string.number_row_note, prefs.numberRow) { prefs.numberRow = it }
        switch(R.id.language_key, R.string.language_key, R.string.language_key_note, prefs.languageKey) { prefs.languageKey = it }
        switch(R.id.hints, R.string.hints, R.string.hints_note, prefs.hints) { prefs.hints = it }
        switch(R.id.clips, R.string.clips_keep, R.string.clips_keep_note, prefs.clips) { prefs.clips = it }
        switch(R.id.voice, R.string.voice, R.string.voice_note, prefs.voice) { prefs.voice = it }
        switch(R.id.suggest, R.string.suggest, R.string.suggest_note, prefs.suggest) { prefs.suggest = it }
        switch(R.id.smart, R.string.smart, R.string.smart_note, prefs.smart) { prefs.smart = it }
        switch(R.id.learn, R.string.learn, R.string.learn_note, prefs.learn) { prefs.learn = it }
        findViewById<View>(R.id.forget).setOnClickListener { askToForget() }
        findViewById<View>(R.id.licences).setOnClickListener { showLicences() }
        showHeight(prefs)
        level(R.id.buzz, R.id.buzz_label, BUZZ.size - 1, prefs.buzz, { getString(R.string.buzz, getString(BUZZ[it])) }) {
            prefs.buzz = it
            Feedback(root).apply { buzz = it }.tap()
        }
        level(R.id.sound, R.id.sound_label, 10, prefs.sound / 10, { getString(R.string.sound, if (it == 0) getString(R.string.off) else percent(it * 10)) }) {
            prefs.sound = it * 10
            Feedback(root).apply { buzz = 0; sound = it * 10 }.key(Kind.CHAR)
        }
        var taps = 0
        findViewById<View>(R.id.name).setOnClickListener { if (++taps % 7 == 0) showFeel(prefs) }
        stickPreview(root as ScrollView)
        val digits = listOf(R.id.digits_auto, R.id.digits_bangla, R.id.digits_english)
        findViewById<RadioGroup>(R.id.digits).apply {
            check(digits[prefs.digits])
            setOnCheckedChangeListener { _, id ->
                prefs.digits = digits.indexOf(id)
                preview.refresh()
            }
        }
    }

    private val preview by lazy { findViewById<Preview>(R.id.preview) }

    /** A name, a line on what it does, and the preview shows it at once. */
    private fun switch(id: Int, name: Int, note: Int, on: Boolean, set: (Boolean) -> Unit) = findViewById<Switch>(id).run {
        val title = getString(name)
        text = SpannableString("$title\n${getString(note)}").apply {
            setSpan(RelativeSizeSpan(.82f), title.length, length, 0)
        }
        isChecked = on
        setOnCheckedChangeListener { _, now ->
            set(now)
            preview.refresh()
            dress()
        }
    }

    private fun askToForget() {
        AlertDialog.Builder(this)
            .setMessage(R.string.forget_ask)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.forget_yes) { _, _ ->
                Words.forget(this)
                Toast.makeText(this, R.string.forgotten, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showLicences() {
        val text = assets.open("licences.txt").bufferedReader().use { it.readText() }
        AlertDialog.Builder(this).setTitle(R.string.licences).setMessage(text).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun percent(n: Int) = NumberFormat.getPercentInstance(resources.configuration.locales[0]).format(n / 100.0)

    /** A slider that says its value above it, and lets it be felt at once. */
    private fun level(id: Int, label: Int, top: Int, now: Int, name: (Int) -> String, set: (Int) -> Unit) {
        val text = findViewById<TextView>(label)
        val bar = findViewById<SeekBar>(id)
        fun show(v: Int) {
            text.text = name(v)
            bar.contentDescription = name(v)
        }
        bar.max = top
        bar.progress = now
        show(now)
        bar.setOnSeekBarChangeListener(slid { show(it); set(it) })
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

    private fun showHeight(prefs: Prefs) {
        val label = findViewById<TextView>(R.id.height_label)
        fun name() {
            label.text = getString(R.string.height, percent(prefs.height))
            findViewById<SeekBar>(R.id.height).contentDescription = label.text
        }
        findViewById<SeekBar>(R.id.height).run {
            max = (TALLEST - LOWEST) / STEP
            progress = (prefs.height - LOWEST) / STEP
            setOnSeekBarChangeListener(slid {
                prefs.height = LOWEST + it * STEP
                name()
                preview.refresh()
            })
        }
        name()
    }

    /** While its settings scroll by, the preview stays in sight. */
    private fun stickPreview(page: ScrollView) {
        val last = findViewById<View>(R.id.digits)
        page.setOnScrollChangeListener { _, _, y, _, _ ->
            val room = (last.top - preview.bottom).coerceAtLeast(0)
            preview.translationY = (y - preview.top).coerceIn(0, room).toFloat()
        }
    }

    /** One to make, and then every theme in a row. */
    private fun showThemes() {
        val own = Recipes.own(this)
        if (shown === own) return
        shown = own
        val row = findViewById<LinearLayout>(R.id.themes)
        row.removeAllViews()
        cards = Themes.all(this).map { theme ->
            ThemeCard(this).apply {
                this.theme = theme
                setOnClickListener {
                    Themes.choose(context, theme)
                    dress()
                }
            }
        }
        val views = listOf(newCard { startActivity(Intent(this, MakerActivity::class.java)) }) + cards
        views.forEach { row.addView(it, LinearLayout.LayoutParams(dp(132), LinearLayout.LayoutParams.WRAP_CONTENT)) }
        cards.forEach { it.on(worn ?: Themes.current(this).page) }
    }

    /** The one in use may be further along. */
    private fun findChosen() {
        val strip = findViewById<HorizontalScrollView>(R.id.themes_strip)
        strip.post { cards.firstOrNull { it.chosen }?.let { strip.scrollTo(it.left - (strip.width - it.width) / 2, 0) } }
    }

    private var shown: List<Recipe>? = null
    private var cards: List<ThemeCard> = emptyList()

    /** The page wears the keyboard's theme. */
    private fun dress() {
        findViewById<Switch>(R.id.theme_auto).isChecked = Prefs(this).autoTheme
        if (!wear()) return
        cards.forEach { it.on(worn!!) }
        findViewById<View>(R.id.themes).let { (it as LinearLayout).getChildAt(0)?.let { v -> (v as android.view.ViewGroup).getChildAt(0).invalidate() } }
        preview.refresh()
        showSteps()
    }

    override fun onResume() {
        super.onResume()
        showThemes()
        dress()
        findChosen()
        showSteps()
    }

    /** The system's keyboard chooser is a window over ours, so this runs when it closes. */
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) {
            showSteps()
            // It may have been changed from the keyboard.
            dress()
        }
    }

    private fun showSteps() {
        val enabled = input.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val chosen = current?.startsWith("$packageName/") == true
        // Once it is on there is nothing left to do here.
        val on = enabled && chosen
        for (id in listOf(R.id.enable, R.id.choose)) findViewById<Button>(id).run {
            visibility = if (on) View.GONE else View.VISIBLE
            isEnabled = id == R.id.enable || enabled
        }
        findViewById<View>(R.id.active).visibility = if (on) View.VISIBLE else View.GONE
        step(R.id.enable, R.string.step_enable, enabled)
        step(R.id.choose, R.string.step_choose, chosen)
    }

    /** What is still to do is lit up like the keyboard's own action key. */
    private fun step(id: Int, text: Int, done: Boolean) = findViewById<Button>(id).run {
        val p = worn ?: return
        val next = !done && isEnabled
        setText(text)
        setTextColor(if (next) p.onAction else if (done) p.ink else p.hint)
        background = card(if (next) p.action else p.chosen)
        val tick = if (done) getDrawable(R.drawable.tick)!!.mutate().apply { setTint(p.accent) } else null
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, tick, null)
        contentDescription = if (done) "${getString(text)}. ${getString(R.string.done)}" else getString(text)
    }

    private companion object {
        const val LOWEST = 80
        const val TALLEST = 130
        const val STEP = 5
        val BUZZ = listOf(R.string.off, R.string.buzz_light, R.string.buzz_phone, R.string.buzz_strong)
    }
}
