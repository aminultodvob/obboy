package com.obboy.keyboard

import android.content.BroadcastReceiver
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputContentInfo
import android.widget.Toast

class ObboyService : InputMethodService(), KeyboardView.Listener, Panel.Host, Voice.Host {
    private val core by lazy { Core() }
    private val prefs by lazy { Prefs(this) }
    private val editor = Editor { panel?.box?.field ?: currentInputConnection }
    private var view: KeyboardView? = null
    private var info = EditorInfo()
    private var switcher = false
    private val words by lazy { Words(this, core, ::apply) }
    private val clips by lazy { ClipStore.of(this) }
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    private val copied = ClipboardManager.OnPrimaryClipChangedListener(::lookAtClipboard)
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = clips.load()
    }
    private val shots by lazy { Shots(this, ::offer) }
    private val speech by lazy { Voice(this, this) }
    private var panel: Panel? = null
    private var search: EmojiSearch? = null

    /** The app's own field, while the words for a picture are written in a line of ours. Otherwise null. */
    private var outside: EditorInfo? = null
    /** The layout on the screen. A field may ask for another than the person's own. */
    private var layout = Core.PHONETIC
    /** Chosen in this number or e-mail field, and gone with it. */
    private var here: Int? = null

    private val main = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        clips.changed = ::showClips
        clipboard.addPrimaryClipChangedListener(copied)
        // The phone has just started, perhaps, and forgot when a copied text is to be erased.
        clips.load()
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED))
    }

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(copied)
        unregisterReceiver(unlocked)
        clips.changed = {}
        shots.stop()
        words.close()
        speech.stop()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        search = null
        outside?.let { info = it }
        outside = null
        return Panel(this, clips, this) { KeyboardView(this, core, this, it).also(::prepare) }.also {
            panel = it
            colourSystemBar(it.palette)
        }
    }

    private fun prepare(it: KeyboardView) {
        view = it
        it.setLanguageMenu(
            listOf(R.string.phonetic, R.string.probhat, R.string.english, R.string.settings).map(::getString),
        )
        it.showSwitcher(switcher)
        settings(it)
    }

    /** Never where the words are secret: they may be heard by more than this phone. */
    private fun canHear() = prefs.voice && !Fields.isPrivate(info) && info.inputType != 0 &&
        (Fields.kind(info) != Core.NUMBERS || here != null) && Voice.available(this)

    private fun settings(it: KeyboardView) {
        it.numberRow = prefs.numberRow
        it.languageKey = prefs.languageKey
        it.tallness = prefs.heightNow / 100f
        it.large = prefs.large
        it.living = prefs.hints
        it.signs = prefs.signs
        it.hand = prefs.hand
        it.feedback.buzz = prefs.buzz
        it.feedback.sound = prefs.sound
        it.hears = canHear()
        it.corrects = corrects()
    }

    /** Null where there is nothing to correct. */
    private fun corrects() = prefs.smart.takeIf { prefs.suggest && Fields.wantsWords(info, layout) }

    private fun assist() {
        val r = core.assist(prefs.suggest && Fields.wantsWords(info, layout), prefs.smart, prefs.learn && Fields.isProse(info))
        // In the middle of a word its suggestions change too.
        if (r?.work == true) words.ask()
    }

    /** The system bar takes the keyboard's colour, so the keyboard reaches the edge of the screen. */
    private fun colourSystemBar(p: Palette) {
        val w = window?.window ?: return
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            w.navigationBarColor = p.ground
        }
        if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        val darkIcons = !p.dark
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
        // It is not being written in just now, and will be looked at again when it is.
        if (restarting && outside != null) outside = attribute
        else if (restarting && search == null && sameField(attribute)) goOn(attribute) else begin(attribute, restarting)
    }

    private fun sameField(a: EditorInfo) = a.inputType == info.inputType && a.imeOptions == info.imeOptions &&
        a.fieldId == info.fieldId && a.packageName == info.packageName && a.actionId == info.actionId &&
        (a.actionLabel == null) == (info.actionLabel == null)

    /**
     * Android starts a field again whenever its app sets the text, and some do that after every letter. The person
     * is still in the middle of a word, so the word, the page, Shift and the fingers all stay.
     */
    private fun goOn(attribute: EditorInfo) {
        info = attribute
        // A new line to the app, after one that was cut while the phone turned.
        if (unheard) return hearAgain()
        editor.loosen()
        doubt = !editor.isAt(attribute.initialSelStart, attribute.initialSelEnd)
        if (doubt || editor.loose) main.postDelayed({ if (info === attribute) lookAgain() }, LOOK_AGAIN)
    }

    /** The cursor was not where it should be when the field started again, and nothing was heard of it since. */
    private var doubt = false

    /** The app may have emptied the field, or changed what was being written. */
    private fun lookAgain() {
        if (editor.loose) return ready()
        if (!doubt) return
        doubt = false
        editor.begin(info.initialSelStart, info.initialSelEnd)
        lookAround()
    }

    /** Before anything is typed: is the open word still there? */
    private fun ready() {
        askAgain()
        if (!editor.loose) {
            // From here on the field itself says where the cursor is.
            doubt = false
            return
        }
        if (editor.holdOn()) {
            doubt = false
            return
        }
        editor.drop()
        if (doubt) editor.begin(info.initialSelStart, info.initialSelEnd)
        doubt = false
        lookAround()
    }

    /** The field did not say what is in it when it started. While the phone turns the line to the app may be cut. */
    private var unheard = false

    /** Asks once more. The page, Shift and the fingers stay as they are. */
    private fun askAgain() {
        if (!unheard) return
        unheard = false
        if (search != null || outside != null) return
        val r = tell(info)
        // Some fields never answer. Once a letter is written there is no more asking.
        unheard = false
        if (r != null && editor.answers) view?.update(r.layout, r.capital, r.candidates, r.next)
    }

    /** Not because a key was pressed: if there is still no answer, the first key asks too. */
    private fun hearAgain() {
        if (!unheard) return
        askAgain()
        unheard = !editor.answers
    }

    /** Tells the core of the field and what is in it. A word may still be open there. */
    private fun tell(field: EditorInfo): Core.Result? {
        val kind = Fields.kind(field)
        val selected = field.initialSelStart != field.initialSelEnd
        var r = core.field(kind, Fields.isPrivate(field), contextFor(field, selected), Fields.capitals(field))
        unheard = !selected && !Fields.isSecret(field) && field.inputType != 0 && !editor.answers
        here?.let { if (r?.layout != it) r = core.layout(it) }
        // The core may know the field again, and what was chosen in it.
        r?.let { layout = it.layout; choose(kind, layout) }
        // The phone was turned in the middle of a word, and it is still open. If nobody says where, it is not.
        if (r?.composing?.isNotEmpty() == true && !editor.resume(r.composing)) core.cursorMoved(contextFor(field, false))
        assist()
        return r
    }

    /** Asks the field what stands around the cursor. */
    private fun lookAround() {
        val before = contextFor(info, editor.hasSelection)
        apply(core.cursorMoved(before, if (before.isEmpty()) 0 else editor.after()))
    }

    private fun begin(attribute: EditorInfo, restarting: Boolean) {
        if (!restarting) {
            speech.stop()
            closePanels()
        }
        val kind = Fields.kind(attribute)
        // The keyboard was only away, or the phone was turned, if this is the same field told once more. And a search box
        // may turn from numbers into text while it is open.
        if (!restarting && attribute !== info || kind != Fields.kind(info)) here = null
        info = attribute
        // Whatever was composing belongs to the field that had it.
        currentInputConnection?.finishComposingText()
        editor.begin(attribute.initialSelStart, attribute.initialSelEnd)
        core.digits(prefs.digits)
        // Leave any forced layout first, so the user's own choice is what gets set.
        core.field(Core.TEXT, false, "")
        core.layout(prefs.layout)
        val r = tell(attribute)
        // Now, or when the next key comes.
        if (unheard) main.postDelayed({ if (info === attribute) hearAgain() }, ASK_AGAIN)
        offers()
        if (r != null && search == null) view?.let { show(it, r) }
    }

    override fun onStartInputView(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInputView(attribute, restarting)
        // Settings may have changed while the keyboard was hidden.
        if (!restarting) {
            Feel.load(prefs)
            Themes.current(this).let { if (it !== panel?.palette) panel?.dress(it) }
            panel?.palette?.let(::colourSystemBar)
            view?.let(::settings)
            clips.load()
            words.load()
            // Copied while the keyboard was not running.
            lookAtClipboard()
            showClips()
            begin(attribute, false)
            open = true
            Pictures.arrived()?.let(::openPictures)
            // The keys come first.
            main.post(::watchScreen)
        }
    }

    /** Pictures of the screen are looked for only while the keyboard is open, where one could be sent. */
    private fun watchScreen() {
        if (open && !Fields.isPrivate(info) && takes(Pictures.PNG)) shots.start() else shots.stop()
        Pictures.clean(this)
    }

    /** The keys are there. */
    private var open = false

    private fun show(v: KeyboardView, r: Core.Result) {
        v.slides = Fields.takesLayouts(info)
        v.home = prefs.layout
        v.startField(r.layout, Fields.kind(info), Fields.action(info), r.capital)
    }

    /** What the strip has for this field and layout. */
    private fun offers() {
        view?.hears = canHear()
        view?.corrects = corrects()
    }

    /** Text of password fields is never read. */
    private fun contextFor(i: EditorInfo, selected: Boolean): CharSequence =
        if (Fields.isSecret(i) || selected) "" else editor.textBefore()

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // When the phone is turned, or the keyboard was away, Android tells once more how the field began. So that is kept true.
        (outside ?: info).run {
            initialSelStart = newSelStart
            initialSelEnd = newSelEnd
        }
        if (editor.writing || outside != null) return
        doubt = false
        if (editor.loose) {
            if (newSelStart == newSelEnd && editor.holdOn(newSelStart)) return
            editor.drop()
            editor.begin(newSelStart, newSelEnd)
        } else if (!editor.selectionChanged(oldSelStart, oldSelEnd, newSelStart, newSelEnd)) return
        speech.stop()
        lookAround()
        selected()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        view?.cancelAll()
        speech.stop()
        open = false
        shots.stop()
        words.save()
        super.onFinishInputView(finishingInput)
    }

    private fun apply(r: Core.Result?) {
        r ?: return
        editor.apply(r)
        layout = r.layout
        if (r.work) words.ask()
        if (search == null) view?.update(r.layout, r.capital, r.candidates, r.next)
    }

    // ---- From the keys ----

    override fun key(code: Char) = search?.key(code) ?: typing { core.key(code) }

    override fun text(s: String) = search?.text(s) ?: typing { core.text(s) }

    override fun space() = search?.space() ?: typing { core.space() }

    /** Typing ends listening, and what was heard so far stays. */
    private inline fun typing(act: () -> Core.Result?) {
        speech.stop()
        if (panel?.box?.full == true) return
        ready()
        apply(act())
    }

    override fun pick(index: Int) {
        search?.let { return emoji(it.results[index].base) }
        ready()
        apply(core.pick(index))
    }

    override fun enter() {
        if (search != null) return openEmoji()
        if (outside != null) return wordsReady()
        speech.stop()
        val action = Fields.action(info)
        val line = action == KeyboardView.Action.NEW_LINE && Fields.hasLines(info)
        ready()
        apply(core.enter(newline = line))
        if (action != KeyboardView.Action.NEW_LINE && info.inputType != 0) currentInputConnection?.performEditorAction(Fields.actionId(info))
        else if (!line) editor.sendKey(KeyEvent.KEYCODE_ENTER)
    }

    override fun backspace() {
        if (search?.backspace() == false) return openEmoji()
        if (search != null) return
        if (panel?.box?.empty == true) return leaveWords()
        speech.stop()
        if (info.inputType == 0) return editor.sendKey(KeyEvent.KEYCODE_DEL)
        ready()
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

    override fun language(step: Int) = switchTo(Core.beside(layout, step))

    override fun moveCursor(forward: Boolean): Boolean {
        if (search != null) return false
        if (info.inputType == 0) {
            editor.sendKey(if (forward) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
            return true
        }
        // The text of password fields is never read, so there is no telling where to stop.
        if (Fields.isSecret(info)) return false
        ready()
        if (!editor.step(forward) { core.step(it, back = !forward) }) return false
        apply(core.cursorMoved(editor.textBefore(), editor.after()))
        return true
    }

    private var marking = false

    override fun mark(words: Int): Boolean {
        // The text of password fields is never read.
        if (search != null || info.inputType == 0 || Fields.isSecret(info)) return false
        if (!marking) {
            ready()
            if (editor.hasSelection) return false
            // The letter that went when the finger came down is part of the first word.
            apply(core.restore())
            marking = true
        }
        return editor.mark { core.words(it, words) }
    }

    override fun wipe() {
        marking = false
        editor.endMark()
        if (editor.hasSelection) apply(core.backspace(true))
        apply(core.cursorMoved(editor.textBefore(), editor.after()))
    }

    override fun hand(which: Int) {
        prefs.hand = which
        if (which != 0) prefs.thumb = which
        view?.hand = which
    }

    // ---- The tools ----

    override fun openTools() {
        speech.stop()
        panel?.show(Panel.Layer.TOOLS)
    }

    override fun isOn(t: ToolsView.Tool): Boolean? = when (t) {
        ToolsView.Tool.HAND -> prefs.hand != 0
        ToolsView.Tool.NUMBERS -> prefs.numberRow
        ToolsView.Tool.CORRECTS -> prefs.smart
        ToolsView.Tool.SHOTS -> Shots.isOn(this)
        else -> null
    }

    override fun isHere(t: ToolsView.Tool) = when (t) {
        ToolsView.Tool.HAND, ToolsView.Tool.NUMBERS -> !resources.low
        ToolsView.Tool.CORRECTS -> corrects() != null
        ToolsView.Tool.VOICE -> canHear()
        // What stands in a password field is nobody's business, not even ours. The words for a picture are out of sight here.
        ToolsView.Tool.EDIT -> !Fields.isSecret(info) && outside == null
        ToolsView.Tool.GIFS, ToolsView.Tool.STICKERS -> !Fields.isSecret(info)
        else -> true
    }

    override fun use(t: ToolsView.Tool) {
        when (t) {
            ToolsView.Tool.CLIPS -> openClips()
            ToolsView.Tool.EDIT -> {
                panel?.show(Panel.Layer.EDIT)
                selected()
            }
            ToolsView.Tool.GIFS -> openPictures(true)
            ToolsView.Tool.STICKERS -> openPictures(false)
            ToolsView.Tool.THEMES -> openThemes()
            ToolsView.Tool.HAND -> {
                hand(if (prefs.hand == 0) prefs.thumb else 0)
                closeSheet()
            }
            ToolsView.Tool.SIZE -> openSize()
            ToolsView.Tool.NUMBERS -> {
                prefs.numberRow = !prefs.numberRow
                view?.numberRow = prefs.numberRow
                closeSheet()
            }
            ToolsView.Tool.CORRECTS -> {
                closeSheet()
                autocorrect()
            }
            ToolsView.Tool.SHOTS -> page(ShotsActivity::class.java)
            ToolsView.Tool.VOICE -> {
                closeSheet()
                voice()
            }
            ToolsView.Tool.SETTINGS -> menu(KeyboardView.Menu.SETTINGS)
        }
    }

    /** A page of the app, in place of the keyboard. */
    private fun page(p: Class<*>) {
        requestHideSelf(0)
        startActivity(Intent(this, p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---- Working on what is written ----

    override fun go(way: EditView.Way, marking: Boolean) {
        val forward = way == EditView.Way.RIGHT || way == EditView.Way.DOWN || way == EditView.Way.END
        if (info.inputType == 0) return editor.sendKey(
            when (way) {
                EditView.Way.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                EditView.Way.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                EditView.Way.UP -> KeyEvent.KEYCODE_DPAD_UP
                EditView.Way.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                EditView.Way.START -> KeyEvent.KEYCODE_MOVE_HOME
                EditView.Way.END -> KeyEvent.KEYCODE_MOVE_END
            },
        )
        ready()
        val moved = when (way) {
            EditView.Way.START, EditView.Way.END -> editor.edge(forward, marking)
            else if editor.hasSelection && !marking -> true.also { editor.release(atEnd = forward) }
            EditView.Way.UP, EditView.Way.DOWN -> editor.line(forward, marking)
            else if marking -> editor.stretch(forward) { core.step(it, back = !forward) }
            else -> editor.step(forward) { core.step(it, back = !forward) }
        }
        if (!moved) return
        lookAround()
        selected()
    }

    override fun edit(deed: EditView.Deed) {
        ready()
        editor.menu(deed.action)
        if (deed == EditView.Deed.COPY || deed == EditView.Deed.CUT) panel?.edit?.say(R.string.edit_copied)
        lookAround()
    }

    private fun selected() {
        panel?.run { if (front == Panel.Layer.EDIT) edit.selected(editor.hasSelection) }
    }

    // ---- Voice ----

    override fun voice() {
        if (speech.on) return speech.stop()
        if (!Voice.allowed(this)) return page(VoiceActivity::class.java)
        speech.start(Voice.language(layout))
    }

    override fun heard(words: String, done: Boolean) = apply(core.heard(words, done))

    override fun voice(state: Voice.State, level: Float) {
        view?.hear(state, level)
    }

    override fun menu(choice: Int) {
        if (choice == KeyboardView.Menu.SETTINGS) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        switchTo(choice)
    }

    override fun letters() = switchTo(prefs.layout)

    override fun numbers() = switchTo(Core.NUMBER)

    override fun autocorrect() {
        prefs.smart = !prefs.smart
        assist()
        view?.corrects = corrects()
        view?.say(if (prefs.smart) R.string.smart_on else R.string.smart_off)
    }

    private fun choose(kind: Int, layout: Int) {
        if (kind == Core.EMAIL || kind == Core.NUMBERS) here = layout.takeIf { it != Core.NUMBER }
    }

    private fun switchTo(layout: Int) {
        val kind = if (search == null) Fields.kind(info) else Core.TEXT
        choose(kind, layout)
        // An e-mail address in English says nothing about the next message.
        if (kind != Core.EMAIL && layout != Core.NUMBER) prefs.layout = layout
        val listening = speech.on
        speech.stop()
        view?.home = prefs.layout
        ready()
        apply(core.layout(layout))
        // Only now, for the word before still belonged to the old layout.
        assist()
        offers()
        // The other language, without another tap.
        if (listening && layout != Core.NUMBER) speech.start(Voice.language(layout))
        search?.let { view?.update(it.core.layout(layout)!!.layout, false, emptyList(), false) }
    }

    // ---- Clipboard ----

    private fun lookAtClipboard() {
        // What is copied inside an incognito or password field stays out, also when we look again later.
        if (inPrivate()) return clips.ignore(clipboard.primaryClipDescription)
        if (prefs.clips) clips.add(clipboard.primaryClip)
    }

    /** Also with the keyboard put away, as long as the field is still the one in use. A page has no field. */
    private fun inPrivate() = Fields.isPrivate(info) && (isInputViewShown || currentInputStarted && info.inputType != 0)

    private fun showClips() {
        offer()
        panel?.run { if (front == Panel.Layer.CLIPS) clips.refresh() }
    }

    /** What a tap on the thing offered above the keys does with it. */
    private var take: () -> Unit = {}

    /** What was copied, or the picture of the screen that was taken, whichever came last. Pictures only where they can be sent. */
    private fun offer() {
        val v = view ?: return
        val shot = shots.fresh?.takeIf { takes(it.type) }
        val clip = clips.fresh()
        v.fresh = when {
            Fields.isPrivate(info) -> null
            // Some phones copy each picture of the screen by themselves. It is one and the same.
            shot != null && (clip == null || clip.at < shot.at + SAME) -> {
                take = { hand(shot) }
                KeyboardView.Fresh(getString(R.string.shots), shot.small)
            }
            shots.asks && (clip == null || clip.picture != null) -> {
                take = { page(ShotsActivity::class.java) }
                KeyboardView.Fresh(getString(R.string.shots_offer), icon = Icons.shot)
            }
            clip == null || clip.picture != null && !takes(clip.type) -> null
            else -> {
                take = { paste(clip) }
                if (clip.picture == null) KeyboardView.Fresh(clip.text.take(FRESH_WORDS)) else KeyboardView.Fresh(getString(R.string.picture), clip.small, Icons.picture)
            }
        }
    }

    private fun hand(shot: Shot) {
        shots.used(shot.at)
        clips.fresh()?.let { if (it.picture != null && it.at in shot.at - SAME..shot.at + SAME) clips.used(it) }
        send(shot.uri, shot.type)
    }

    /** Whether the field takes a picture of this kind, as it is or changed into another. */
    private fun takes(type: String) = Pictures.kind((outside ?: info).contentMimeTypes, type) != null

    override fun openClips() {
        speech.stop()
        panel?.show(Panel.Layer.CLIPS)
    }

    override fun closeSheet() {
        panel?.show(Panel.Layer.KEYS)
    }

    override fun openSize() {
        speech.stop()
        panel?.show(Panel.Layer.SIZE)
    }

    override fun resize(percent: Int, settled: Boolean) {
        view?.tallness = percent / 100f
        if (settled) prefs.heightNow = percent
    }

    // ---- Themes ----

    override fun openThemes() {
        speech.stop()
        panel?.show(Panel.Layer.THEMES)
    }

    override fun makeTheme() {
        page(MakerActivity::class.java)
    }

    override fun choose(p: Palette) {
        Themes.choose(this, p)
        dress()
    }

    override fun follow(on: Boolean) {
        Themes.follow(this, on)
        dress()
    }

    /** New views, same field. */
    private fun dress() {
        speech.stop()
        endWriting()
        val p = Themes.current(this)
        panel?.dress(p)
        colourSystemBar(p)
        begin(info, true)
        showClips()
    }

    // ---- Clipboard, pasting ----

    override fun pasteFresh() = take()

    override fun paste(c: Clip) {
        if (c.picture != null) {
            clips.used(c)
            // The same picture as a file, if the phone copied it by itself. What is taken from now on is another one.
            shots.used(minOf(c.at + SAME, System.currentTimeMillis()))
            closeSheet()
            return send(Uri.fromFile(clips.file(c)), c.type)
        }
        ready()
        // The words for a picture stand on one line, and there are few of them.
        editor.paste(if (outside == null) c.text else c.text.take(WordBox.MOST).replace('\n', ' '))
        apply(core.cursorMoved(if (Fields.isSecret(info)) "" else editor.textBefore()))
        clips.used(c)
        closeSheet()
    }

    // ---- Emoji ----

    override fun openEmoji() {
        speech.stop()
        if (search != null) endSearch()
        panel?.openDrawer(Drawer.Part.EMOJI)
    }

    override fun closeSearch() = openEmoji()

    override fun emoji(s: String) {
        ready()
        apply(core.text(s))
        if (!Fields.isPrivate(info)) EmojiStore.remember(this, s)
    }

    override fun face(s: String) {
        ready()
        apply(core.text(s))
        if (!Fields.isPrivate(info)) EmojiStore.rememberFace(this, s)
    }

    override fun searchEmoji() {
        val v = view ?: return
        // Never the number pad: it has no emoji.
        search = EmojiSearch(layout) { v.search = it }
        v.slides = true
        v.startField(layout, Core.TEXT, KeyboardView.Action.DONE, false)
        v.search = KeyboardView.Search("", emptyList())
        panel?.show(Panel.Layer.KEYS)
    }

    /** Back to the text, looking at it afresh. */
    private fun endSearch() {
        search?.close()
        search = null
        view?.search = null
        again(info)
    }

    private fun closePanels() {
        search?.close()
        search = null
        view?.search = null
        outside = null
        panel?.written()
        panel?.show(Panel.Layer.KEYS)
    }

    /** The field is written in again after something else had the keys. Its cursor may have moved since it began. */
    private fun again(field: EditorInfo) {
        begin(field, true)
        if (!Fields.isSecret(field)) editor.find()
    }

    // ---- GIFs and stickers ----

    private fun openPictures(moving: Boolean, words: String = "") {
        speech.stop()
        panel?.openDrawer(if (moving) Drawer.Part.GIFS else Drawer.Part.STICKERS, words)
    }

    private fun typeFor(moving: Boolean) = Pictures.type((outside ?: info).contentMimeTypes, moving)
    override fun takesPictures(moving: Boolean) = typeFor(moving) != null

    override fun wordsHere(): String {
        // The pictures were opened with their tab. What has been written for them is wanted all the same.
        panel?.box?.let { return it.words.also { endWriting() } }
        if (Fields.isPrivate(info) || Fields.kind(info) != Core.TEXT || editor.hasSelection) return ""
        val line = editor.textBefore().toString().substringAfterLast('\n').trim()
        return if (line.length <= MOST_WORDS) line else ""
    }

    override fun writeWords(moving: Boolean) {
        val here = info
        val box = panel?.write(moving) ?: return
        outside = here
        begin(box.info(Fields.isPrivate(here)), true)
    }

    override fun leaveWords() {
        val moving = panel?.box?.moving ?: return
        endWriting()
        openPictures(moving)
    }

    override fun wordsReady() {
        val box = panel?.box ?: return
        ready()
        val words = box.words
        endWriting()
        openPictures(box.moving, words)
    }

    override fun wordsTouched() {
        speech.stop()
        editor.drop()
        editor.find()
        lookAround()
    }

    /** Back to the app's own field. */
    private fun endWriting() {
        val field = outside ?: return
        outside = null
        panel?.written()
        again(field)
    }

    override fun picture(what: Thing, moving: Boolean, share: Boolean, done: () -> Unit) {
        val taken = typeFor(moving).takeUnless { share }
        val type = taken ?: if (moving) Pictures.GIF else Pictures.WEBP
        val field = info
        Pictures.make(this, what, type) { made ->
            done()
            if (handOver(made, type, field, taken == null) && !Fields.isPrivate(field)) Pictures.remember(this, what, moving)
        }
    }

    /** A picture that is there already: copied, or taken of the screen. It is for the app, whatever is being written here. */
    private fun send(from: Uri, has: String) {
        endWriting()
        val type = Pictures.kind(info.contentMimeTypes, has)
        val field = info
        Pictures.copy(this, from, has, type ?: has) { handOver(it, type ?: has, field, type == null) }
    }

    /** The app gets the picture at [made], or if it takes none the person says where it goes. False if nothing came of it. */
    private fun handOver(made: Uri?, type: String, field: EditorInfo, share: Boolean): Boolean {
        when {
            made == null -> Toast.makeText(this, R.string.picture_failed, Toast.LENGTH_SHORT).show()
            // The person has gone somewhere else meanwhile.
            !sameField(field) || !currentInputStarted -> Unit
            !share && give(made, type) -> return true
            else -> {
                requestHideSelf(0)
                startActivity(Pictures.share(made, type))
                return true
            }
        }
        return false
    }

    private fun give(made: Uri, type: String): Boolean {
        ready()
        val taken = editor.picture(InputContentInfo(made, ClipDescription(getString(R.string.app_name), arrayOf(type))))
        lookAround()
        return taken
    }

    override fun bringPictures(moving: Boolean) {
        requestHideSelf(0)
        startActivity(BringActivity.ask(this, moving))
    }

    override fun nextKeyboard() {
        if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false)
    }

    /** Android 16 asks for this button when the system does not draw its own. */
    override fun onCustomImeSwitcherButtonRequestedVisible(visible: Boolean) {
        switcher = visible
        view?.showSwitcher(visible)
    }

    private companion object {
        /** Long enough for an app to put the cursor back after setting its text. */
        const val LOOK_AGAIN = 80L
        const val ASK_AGAIN = 500L

        /** A picture that was copied and one that was taken so close together are the same. */
        const val SAME = 6_000L

        /** More of a copied text is not shown. */
        const val FRESH_WORDS = 60

        /** Longer lines would be too small on a picture. */
        const val MOST_WORDS = 48
    }
}
