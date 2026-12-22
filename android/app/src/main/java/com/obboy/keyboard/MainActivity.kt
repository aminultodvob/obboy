package com.obboy.keyboard

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.RadioGroup
import android.widget.Switch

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
            insets
        }
        if (Build.VERSION.SDK_INT in 30..34) {
            @Suppress("DEPRECATION") // From 35 on this is always so.
            window.setDecorFitsSystemWindows(false)
        }

        findViewById<Button>(R.id.enable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.choose).setOnClickListener { input.showInputMethodPicker() }

        val prefs = Prefs(this)
        findViewById<RadioGroup>(R.id.layouts).apply {
            check(if (prefs.bangla == Core.PROBHAT) R.id.probhat else R.id.phonetic)
            setOnCheckedChangeListener { _, id ->
                prefs.bangla = if (id == R.id.probhat) Core.PROBHAT else Core.PHONETIC
                prefs.layout = prefs.bangla
            }
        }
        findViewById<Switch>(R.id.number_row).apply {
            isChecked = prefs.numberRow
            setOnCheckedChangeListener { _, on -> prefs.numberRow = on }
        }
        findViewById<Switch>(R.id.hints).apply {
            isChecked = prefs.hints
            setOnCheckedChangeListener { _, on -> prefs.hints = on }
        }
        findViewById<Switch>(R.id.clips).apply {
            isChecked = prefs.clips
            setOnCheckedChangeListener { _, on -> prefs.clips = on }
        }
        val digits = listOf(R.id.digits_auto, R.id.digits_bangla, R.id.digits_english)
        findViewById<RadioGroup>(R.id.digits).apply {
            check(digits[prefs.digits])
            setOnCheckedChangeListener { _, id -> prefs.digits = digits.indexOf(id) }
        }
        showSteps()
    }

    /** The system's keyboard chooser is a window over ours, so this runs when it closes. */
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) showSteps()
    }

    private fun showSteps() {
        val enabled = input.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val chosen = current?.startsWith("$packageName/") == true
        step(R.id.enable, R.string.step_enable, enabled)
        step(R.id.choose, R.string.step_choose, chosen)
        findViewById<Button>(R.id.choose).isEnabled = enabled
    }

    private fun step(id: Int, text: Int, done: Boolean) = findViewById<Button>(id).run {
        setText(text)
        isActivated = done
        val tick = if (done) R.drawable.tick else 0
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, tick, 0)
        contentDescription = if (done) "${getString(text)}. ${getString(R.string.done)}" else getString(text)
    }
}
