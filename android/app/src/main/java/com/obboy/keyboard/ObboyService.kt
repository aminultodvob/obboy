package com.obboy.keyboard

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo

class ObboyService : InputMethodService(), KeyboardView.Listener, EmojiView.Listener, ClipView.Listener {
    private val core by lazy { Core() }
    private val prefs by lazy { Prefs(this) }
    private val editor = Editor { currentInputConnection }
    private var view: KeyboardView? = null
    private var info = EditorInfo()
    private var switcher = false
    private val clips by lazy { ClipStore(this) }
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    private val copied = ClipboardManager.OnPrimaryClipChangedListener(::lookAtClipboard)
    private var panel: Panel? = null
    private var search: EmojiSearch? = null

    override fun onCreate() {
        super.onCreate()
        clips.changed = ::showClips
        clipboard.addPrimaryClipChangedListener(copied)
    }

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(copied)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val keys = KeyboardView(this, core, this).also(::prepare)
        search = null
        return Panel(this, keys, this, clips, this).also { panel = it }
    }

    private fun prepare(it: KeyboardView) {
        view = it
        it.setLanguageMenu(
            listOf(R.string.phonetic, R.string.probhat, R.string.english, R.string.settings).map(::getString),
        )
        it.showSwitcher(switcher)
        it.numberRow = prefs.numberRow
        it.living = prefs.hints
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
        begin(attribute, restarting)
    }

    private fun begin(attribute: EditorInfo, restarting: Boolean) {
        if (!restarting) closePanels()
        info = attribute
        // Whatever was composing belongs to the field that had it.
        currentInputConnection?.finishComposingText()
        editor.begin(attribute.initialSelStart, attribute.initialSelEnd)
        core.digits(prefs.digits)
        // Leave any forced layout first, so the user's own choice is what gets set.
        core.field(Core.TEXT, false, "")
        core.layout(prefs.layout)
        val r = core.field(Fields.kind(attribute), Fields.isPrivate(attribute), contextFor(attribute))
        if (r != null && search == null) view?.let { show(it, r) }
    }

    override fun onStartInputView(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInputView(attribute, restarting)
        // Settings may have changed while the keyboard was hidden.
        if (!restarting) {
            view?.numberRow = prefs.numberRow
            clips.load()
            // Copied while the keyboard was not running.
            lookAtClipboard()
            showClips()
            view?.living = prefs.hints
            begin(attribute, false)
        }
    }

    private fun show(v: KeyboardView, r: Core.Result) {
        v.nextLayout = if (Fields.kind(info) == Core.TEXT) nextLayout() else null
        v.startField(r.layout, Fields.kind(info), Fields.action(info), r.capital && Fields.wantsCapitals(info))
    }

    private fun nextLayout() = if (prefs.layout == Core.ENGLISH) prefs.bangla else Core.ENGLISH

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
        if (search == null) view?.update(r.layout, r.capital && Fields.wantsCapitals(info), r.candidates)
    }

    // ---- From the keys ----

    override fun key(code: Char) = search?.key(code) ?: apply(core.key(code))

    override fun text(s: String) = search?.text(s) ?: apply(core.text(s))

    override fun space() = search?.space() ?: apply(core.space())

    override fun pick(index: Int) = search?.let { emoji(it.results[index].base) } ?: apply(core.pick(index))

    override fun enter() {
        if (search != null) return openEmoji()
        val action = Fields.action(info)
        apply(core.enter(newline = action == KeyboardView.Action.NEW_LINE && info.inputType != 0))
        if (info.inputType == 0) {
            editor.sendKey(KeyEvent.KEYCODE_ENTER)
        } else if (action != KeyboardView.Action.NEW_LINE) {
            currentInputConnection?.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
        }
    }

    override fun backspace() {
        if (search?.backspace() == false) return openEmoji()
        if (search != null) return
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
        switchTo(nextLayout())
    }

    override fun menu(choice: Int) {
        if (choice == KeyboardView.Menu.SETTINGS) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (choice != Core.ENGLISH) prefs.bangla = choice
        switchTo(choice)
    }

    private fun switchTo(layout: Int) {
        prefs.layout = layout
        view?.nextLayout = nextLayout()
        apply(core.layout(layout))
        search?.let { view?.update(it.core.layout(layout)!!.layout, false, emptyList()) }
    }

    // ---- Clipboard ----

    private fun lookAtClipboard() {
        if (!prefs.clips) return
        // What is copied inside an incognito or password field stays out.
        if (isInputViewShown && Fields.isPrivate(info)) return
        clips.add(clipboard.primaryClip)
    }

    private fun showClips() {
        view?.fresh = if (Fields.isPrivate(info)) null else clips.fresh()?.text
        panel?.run { if (clips.visibility == View.VISIBLE) clips.refresh() }
    }

    override fun openClips() {
        panel?.run { show(clips) }
    }

    override fun closeClips() {
        panel?.run { show(keys) }
    }

    override fun pasteFresh() {
        clips.fresh()?.let(::paste)
    }

    override fun paste(c: Clip) {
        editor.paste(c.text)
        apply(core.cursorMoved(if (Fields.isSecret(info)) "" else editor.textBefore()))
        clips.used(c)
        closeClips()
    }

    // ---- Emoji ----

    override fun openEmoji() {
        if (search != null) endSearch()
        panel?.run { show(emoji) }
    }

    override fun closeEmoji() {
        panel?.run { show(keys) }
    }

    override fun closeSearch() = openEmoji()

    override fun emoji(s: String) {
        apply(core.text(s))
        if (!Fields.isPrivate(info)) EmojiStore.remember(this, s)
    }

    override fun searchEmoji() {
        val v = view ?: return
        search = EmojiSearch(prefs.layout) { v.search = it }
        v.startField(prefs.layout, Core.TEXT, KeyboardView.Action.DONE, false)
        v.search = KeyboardView.Search("", emptyList())
        panel?.run { show(keys) }
    }

    /** Back to the app's own text, looking at it afresh. */
    private fun endSearch() {
        search?.close()
        search = null
        view?.search = null
        begin(info, true)
    }

    private fun closePanels() {
        search?.close()
        search = null
        view?.search = null
        panel?.run { show(keys) }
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
