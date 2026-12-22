package com.obboy.keyboard

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo

class ObboyService : InputMethodService(), KeyboardView.Listener {
    private val core by lazy { Core() }
    private val prefs by lazy { Prefs(this) }
    private val editor = Editor { currentInputConnection }
    private var view: KeyboardView? = null
    private var info = EditorInfo()
    private var switcher = false

    override fun onCreateInputView(): View = KeyboardView(this, core, this).also {
        view = it
        it.setLanguageMenu(listOf(getString(R.string.phonetic), getString(R.string.probhat), getString(R.string.settings)))
        it.showSwitcher(switcher)
        it.numberRow = prefs.numberRow
        colourSystemBar(it.palette)
    }

    /** The system bar takes the keyboard's colour, so the keyboard reaches the edge of the screen. */
    private fun colourSystemBar(p: Palette) {
        val w = window?.window ?: return
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            w.navigationBarColor = p.ground
        }
        if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        val darkIcons = p === Palette.LIGHT
        if (Build.VERSION.SDK_INT >= 30) {
            val bit = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            w.insetsController?.setSystemBarsAppearance(if (darkIcons) bit else 0, bit)
        } else {
            val d = w.decorView
            @Suppress("DEPRECATION")
            d.systemUiVisibility = if (darkIcons) d.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else d.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }
    }

    /** The app stays visible when the phone is on its side. */
    override fun onEvaluateFullscreenMode() = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        view?.cancelAll()
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        begin(attribute)
    }

    private fun begin(attribute: EditorInfo) {
        info = attribute
        // Whatever was composing belongs to the field that had it.
        currentInputConnection?.finishComposingText()
        editor.begin(attribute.initialSelStart, attribute.initialSelEnd)
        core.digits(prefs.digits)
        // Leave any forced layout first, so the user's own choice is what gets set.
        core.field(Core.TEXT, false, "")
        core.layout(prefs.layout)
        val r = core.field(Fields.kind(attribute), Fields.isPrivate(attribute), contextFor(attribute))
        if (r != null) view?.let { show(it, r) }
    }

    override fun onStartInputView(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInputView(attribute, restarting)
        // Settings may have changed while the keyboard was hidden.
        if (!restarting) {
            view?.numberRow = prefs.numberRow
            begin(attribute)
        }
    }

    private fun show(v: KeyboardView, r: Core.Result) =
        v.startField(r.layout, Fields.kind(info), Fields.action(info), r.capital && Fields.wantsCapitals(info))

    /** Text of password fields is never read. */
    private fun contextFor(i: EditorInfo): CharSequence =
        if (Fields.isSecret(i) || i.initialSelStart != i.initialSelEnd) "" else editor.textBefore()

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (!editor.selectionChanged(oldSelStart, oldSelEnd, newSelStart, newSelEnd)) return
        val before = if (Fields.isSecret(info) || newSelStart != newSelEnd) "" else editor.textBefore()
        apply(core.cursorMoved(before))
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        view?.cancelAll()
        super.onFinishInputView(finishingInput)
    }

    private fun apply(r: Core.Result?) {
        r ?: return
        editor.apply(r)
        view?.update(r.layout, r.capital && Fields.wantsCapitals(info), r.candidates)
    }

    // ---- From the keys ----

    override fun key(code: Char) = apply(core.key(code))

    override fun text(s: String) = apply(core.text(s))

    override fun space() = apply(core.space())

    override fun pick(index: Int) = apply(core.pick(index))

    override fun enter() {
        val action = Fields.action(info)
        apply(core.enter(newline = action == KeyboardView.Action.NEW_LINE && info.inputType != 0))
        if (info.inputType == 0) {
            editor.sendKey(KeyEvent.KEYCODE_ENTER)
        } else if (action != KeyboardView.Action.NEW_LINE) {
            currentInputConnection?.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
        }
    }

    override fun backspace() {
        if (info.inputType == 0) return editor.sendKey(KeyEvent.KEYCODE_DEL)
        var r = core.backspace(editor.hasSelection) ?: return
        if (r.deleteKey) {
            // The core has forgotten what is here. Look, then ask again.
            val before = if (Fields.isSecret(info)) "" else editor.textBefore()
            if (before.isEmpty()) return editor.sendKey(KeyEvent.KEYCODE_DEL)
            core.cursorMoved(before)
            r = core.backspace(false) ?: return
        }
        apply(r)
    }

    override fun language() {
        val next = if (prefs.layout == Core.ENGLISH) prefs.bangla else Core.ENGLISH
        prefs.layout = next
        apply(core.layout(next))
    }

    override fun menu(index: Int) {
        if (index == 2) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        prefs.bangla = if (index == 1) Core.PROBHAT else Core.PHONETIC
        prefs.layout = prefs.bangla
        apply(core.layout(prefs.layout))
    }

    override fun nextKeyboard() {
        if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false)
    }

    /** Android 16 asks for this button when the system does not draw its own. */
    override fun onCustomImeSwitcherButtonRequestedVisible(visible: Boolean) {
        switcher = visible
        view?.showSwitcher(visible)
    }
}
