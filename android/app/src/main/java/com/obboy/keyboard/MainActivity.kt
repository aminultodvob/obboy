package com.obboy.keyboard

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.text.NumberFormat

/** Turning the keyboard on, and the few settings that exist so far. */
class MainActivity : Activity() {
    private val input by lazy { getSystemService(InputMethodManager::class.java) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)
        val root = findViewById<View>(R.id.root)
        val pad = root.paddingLeft
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
                val i = insets.getInsets(types)
                v.setPadding(pad + i.left, pad + i.top, pad + i.right, pad + i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(pad, pad + insets.systemWindowInsetTop, pad, pad + insets.systemWindowInsetBottom)
            }
            // Taken care of here, so the preview below does not make room for the system's bars again.
            if (Build.VERSION.SDK_INT >= 30) WindowInsets.CONSUMED
            else @Suppress("DEPRECATION") insets.consumeSystemWindowInsets()
        }
        if (Build.VERSION.SDK_INT in 30..34) {
            @Suppress("DEPRECATION") // From 35 on this is always so.
            window.setDecorFitsSystemWindows(false)
        }
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
        }

        findViewById<Button>(R.id.enable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.choose).setOnClickListener { input.showInputMethodPicker() }

        val prefs = Prefs(this)
        showThemes()
        switch(R.id.number_row, R.string.number_row, R.string.number_row_note, prefs.numberRow) { prefs.numberRow = it }
        switch(R.id.language_key, R.string.language_key, R.string.language_key_note, prefs.languageKey) { prefs.languageKey = it }
        switch(R.id.hints, R.string.hints, R.string.hints_note, prefs.hints) { prefs.hints = it }
        switch(R.id.clips, R.string.clips_keep, R.string.clips_keep_note, prefs.clips) { prefs.clips = it }
        showHeight(prefs)
        stickPreview(root as ScrollView)
        val digits = listOf(R.id.digits_auto, R.id.digits_bangla, R.id.digits_english)
        findViewById<RadioGroup>(R.id.digits).apply {
            check(digits[prefs.digits])
            setOnCheckedChangeListener { _, id ->
                prefs.digits = digits.indexOf(id)
                preview.refresh()
            }
        }
        showSteps()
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
        }
    }

    private fun showHeight(prefs: Prefs) {
        val label = findViewById<TextView>(R.id.height_label)
        fun name() {
            label.text = getString(R.string.height, NumberFormat.getPercentInstance(resources.configuration.locales[0]).format(prefs.height / 100.0))
            findViewById<SeekBar>(R.id.height).contentDescription = label.text
        }
        findViewById<SeekBar>(R.id.height).run {
            max = (TALLEST - LOWEST) / STEP
            progress = (prefs.height - LOWEST) / STEP
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, byUser: Boolean) {
                    prefs.height = LOWEST + value * STEP
                    name()
                    preview.refresh()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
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

    private fun showThemes() {
        val row = findViewById<LinearLayout>(R.id.themes)
        val density = resources.displayMetrics.density
        cards = Themes.ALL.map { theme ->
            ThemeCard(this).apply {
                this.theme = theme
                setOnClickListener {
                    Themes.choose(context, theme)
                    wear()
                }
            }
        }
        cards.forEach { row.addView(it, LinearLayout.LayoutParams((132 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)) }
        findViewById<Switch>(R.id.theme_auto).setOnCheckedChangeListener { _, on ->
            if (on != Prefs(this).autoTheme) Themes.follow(this, on)
            wear()
        }
        wear()
        // The one in use may be further along.
        val strip = row.parent as HorizontalScrollView
        strip.post { cards.firstOrNull { it.chosen }?.let { strip.scrollTo(it.left - (strip.width - it.width) / 2, 0) } }
    }

    private var cards: List<ThemeCard> = emptyList()

    /** The page wears the keyboard's theme. */
    private fun wear() {
        val p = Themes.current(this)
        findViewById<Switch>(R.id.theme_auto).isChecked = Prefs(this).autoTheme
        if (p === worn) return
        worn = p
        val density = resources.displayMetrics.density
        window.setBackgroundDrawable(Skin(p, density).drawable())
        barIcons(dark = !p.dark)
        cards.forEach { it.on(p) }
        preview.refresh()
        colour(findViewById(R.id.root), p, density)
        showSteps()
    }

    private var worn: Palette? = null

    private fun colour(v: View, p: Palette, density: Float) {
        if (v is Preview) return
        if (v is ViewGroup) for (i in 0 until v.childCount) colour(v.getChildAt(i), p, density)
        if (v is ThemeCard) return
        if (v is SeekBar) {
            v.thumbTintList = ColorStateList.valueOf(p.accent)
            v.progressTintList = ColorStateList.valueOf(p.accent)
            v.progressBackgroundTintList = ColorStateList.valueOf(p.hint)
        }
        if (v.background != null && v.tag == CARD) v.background = card(p.chosen, p, density)
        if (v is TextView) {
            v.setTextColor(p.ink)
            v.setHintTextColor(p.hint)
        }
        val ticks = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(p.accent, p.hint))
        if (v is RadioButton) v.buttonTintList = ticks
        if (v is Switch) {
            v.thumbTintList = ticks
            v.trackTintList = ticks.withAlpha(90)
        }
    }

    private fun card(color: Int, p: Palette, density: Float) = RippleDrawable(
        ColorStateList.valueOf(p.pressed),
        GradientDrawable().apply { setColor(color); cornerRadius = 18 * density }, null,
    )

    private fun barIcons(dark: Boolean) {
        val w = window
        if (Build.VERSION.SDK_INT >= 30) {
            val bits = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            w.insetsController?.setSystemBarsAppearance(if (dark) bits else 0, bits)
        } else {
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                if (dark) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0
        }
    }

    /** The system's keyboard chooser is a window over ours, so this runs when it closes. */
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) {
            showSteps()
            // It may have been changed from the keyboard.
            wear()
        }
    }

    private fun showSteps() {
        val enabled = input.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val chosen = current?.startsWith("$packageName/") == true
        findViewById<Button>(R.id.choose).isEnabled = enabled
        step(R.id.enable, R.string.step_enable, enabled)
        step(R.id.choose, R.string.step_choose, chosen)
    }

    /** What is still to do is lit up like the keyboard's own action key. */
    private fun step(id: Int, text: Int, done: Boolean) = findViewById<Button>(id).run {
        val p = worn ?: return
        val next = !done && isEnabled
        setText(text)
        setTextColor(if (next) p.onAction else if (done) p.ink else p.hint)
        background = card(if (next) p.action else p.chosen, p, resources.displayMetrics.density)
        val tick = if (done) getDrawable(R.drawable.tick)!!.mutate().apply { setTint(p.accent) } else null
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, tick, null)
        contentDescription = if (done) "${getString(text)}. ${getString(R.string.done)}" else getString(text)
    }

    private companion object {
        const val CARD = "card"
        const val LOWEST = 80
        const val TALLEST = 130
        const val STEP = 5
    }
}
