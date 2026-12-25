package com.obboy.keyboard

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowClipboardManager
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.util.concurrent.TimeUnit

/** Another app copies this. A phone notes the time of day; Robolectric would note how long the phone has been on. */
internal fun copied(clip: ClipData, at: Long = System.currentTimeMillis()) {
    ReflectionHelpers.setField(clip.description, "mTimeStamp", at)
    val board = ShadowClipboardManager::class.java
    ReflectionHelpers.setStaticField(board, "clip", clip)
    ReflectionHelpers.getStaticField<Collection<ClipboardManager.OnPrimaryClipChangedListener>>(board, "listeners").toList().forEach { it.onPrimaryClipChanged() }
}

/** Our keyboard is switched on in the phone's settings. */
internal fun turnedOn(app: Application) {
    val service = ServiceInfo().apply {
        packageName = app.packageName
        name = "com.obboy.keyboard.ObboyService"
        applicationInfo = ApplicationInfo().apply { packageName = app.packageName }
    }
    val info = InputMethodInfo(app.packageName, service.name, "Obboy", null)
    shadowOf(app.getSystemService(InputMethodManager::class.java)).setEnabledInputMethodInfoList(listOf(info))
}

/** And it is the one that opens. */
internal fun chosen(app: Application) {
    Settings.Secure.putString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD, "${app.packageName}/.ObboyService")
}

/** The real service and its real keys, on a field like the one an app has. */
internal class Phone {
    private val window = Robolectric.buildActivity(Activity::class.java).setup()
    val activity: Activity = window.get()
    val service: ObboyService = Robolectric.buildService(ObboyService::class.java).create().get()
    val panel = service.onCreateInputView() as Panel
    val keys get() = panel.keys
    lateinit var edit: EditText

    /** Where the app has its fields, above the keyboard. */
    private val fields = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    init {
        activity.setContentView(FrameLayout(activity).apply {
            addView(fields)
            addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM))
        })
    }

    /** The field that is written in stands on the screen, with another one below it. */
    fun show() = apply {
        fields.addView(edit)
        fields.addView(EditText(activity))
        edit.requestFocus()
        window.windowFocusChanged(true)
        settle()
        told = edit.selectionStart to edit.selectionEnd
    }

    private var told = 0 to 0

    /** Android tells the keyboard where the cursor went. */
    fun tell() = apply {
        settle()
        val now = edit.selectionStart to edit.selectionEnd
        if (now != told) service.onUpdateSelection(told.first, told.second, now.first, now.second, -1, -1)
        told = now
        settle()
    }

    /** What kinds of pictures the app takes, and those it was given. */
    var takes: Array<String>? = null
    val given = ArrayList<InputContentInfo>()

    /** A field, and what stands in it already, all of it selected as in the address bar of a browser. */
    fun open(type: Int, options: Int = EditorInfo.IME_ACTION_GO, selected: String = "") = apply {
        edit = EditText(activity).apply { inputType = type; imeOptions = options; setText(selected); selectAll() }
        val info = EditorInfo()
        connect(info)
        began = info
        ReflectionHelpers.setField(InputMethodService::class.java, service, "mInputStarted", true)
        service.onStartInput(info, false)
        service.onStartInputView(info, false)
        settle()
    }

    /** The box takes everything, whatever kind it says it is, as the one to search in WhatsApp. */
    fun anything() = apply {
        edit.keyListener = null
        edit.filters = emptyArray()
    }

    /** What the app said of its field at first, and where the cursor was then. */
    private lateinit var began: EditorInfo

    /**
     * The phone is turned. Where the app only draws itself anew the field stays, and Android tells once more how it
     * began. Most apps build a [newPage]: for a moment there is no field, and then one with the same text.
     */
    fun rotate(newPage: Boolean) = apply {
        service.onStartInput(began, true)
        service.onStartInputView(began, false)
        if (newPage) {
            settle()
            val (old, first) = edit to began
            cut()
            service.onFinishInputView(true)
            service.onFinishInput()
            service.onStartInput(EditorInfo(), false)
            edit = EditText(activity).apply { inputType = first.inputType; imeOptions = old.imeOptions }
            began = EditorInfo().also(::connect)
            if (old.keyListener == null) anything()
            edit.setText(old.text.toString())
            edit.setSelection(old.selectionEnd)
            told = edit.selectionStart to edit.selectionEnd
            began.initialSelStart = told.first
            began.initialSelEnd = told.second
            service.onStartInput(began, false)
            service.onStartInputView(began, false)
        }
        settle()
    }

    /** The keyboard goes away and comes back, and the field stays. Android tells once more how it began. */
    fun reopen() = apply {
        service.onFinishInputView(false)
        settle()
        service.onStartInputView(began, false)
        settle()
    }

    /** Keys and actions that reached the app. */
    val sent = ArrayList<String>()

    /** As Android does it: once the app sets its text, the connection of before does nothing any more. */
    private inner class Line(info: EditorInfo) : InputConnectionWrapper(edit.onCreateInputConnection(info) ?: BaseInputConnection(edit, false), false) {
        var cut = false
        override fun sendKeyEvent(e: KeyEvent): Boolean {
            if (cut) return false
            if (e.action == 0) sent += "key ${e.keyCode}"
            if (!edit.isAttachedToWindow) return super.sendKeyEvent(e)
            // The way a key takes from a keyboard through the window to its views.
            ReflectionHelpers.callInstanceMethod<Any>(ReflectionHelpers.callInstanceMethod<Any>(edit, "getViewRootImpl"), "dispatchKeyFromIme", ClassParameter.from(KeyEvent::class.java, e))
            return true
        }
        override fun performEditorAction(id: Int) = !cut && super.performEditorAction(id).also { sent += "action $id" }
        override fun commitText(t: CharSequence?, at: Int) = !cut && super.commitText(t, at)
        override fun setComposingText(t: CharSequence?, at: Int) = !cut && super.setComposingText(t, at)
        override fun setComposingRegion(a: Int, b: Int) = !cut && super.setComposingRegion(a, b)
        override fun finishComposingText() = !cut && super.finishComposingText()
        override fun deleteSurroundingText(a: Int, b: Int) = !cut && super.deleteSurroundingText(a, b)
        override fun setSelection(a: Int, b: Int) = !cut && super.setSelection(a, b)
        override fun getTextBeforeCursor(n: Int, f: Int) = if (cut || mute) null else super.getTextBeforeCursor(n, f).also { if (n > 0) read++ }
        override fun getTextAfterCursor(n: Int, f: Int) = if (cut || mute) null else super.getTextAfterCursor(n, f).also { if (n > 0) read++ }
        override fun commitContent(content: InputContentInfo, flags: Int, options: Bundle?): Boolean {
            if (cut || takes == null) return false
            given += content
            return true
        }
        override fun getExtractedText(r: ExtractedTextRequest?, f: Int) = if (cut || mute || placeless) null else super.getExtractedText(r, f).also { read++ }
    }

    private var line: Line? = null

    /** An app that never says what is in its field. */
    var mute = false

    /** An app that does not say where the cursor is. */
    var placeless = false

    /** How often the text was looked at. */
    var read = 0

    fun cut() {
        line?.cut = true
    }

    private fun connect(info: EditorInfo) {
        val c = Line(info)
        info.contentMimeTypes = takes
        line = c
        for (f in listOf("mInputConnection", "mStartedInputConnection")) ReflectionHelpers.setField(InputMethodService::class.java, service, f, c)
    }

    fun settle() = repeat(3) {
        Words.settle()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
    }

    fun touch(action: Int, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        MotionEvent.obtain(t, t, action, x, y, 0).let { keys.dispatchTouchEvent(it); it.recycle() }
    }

    fun type(s: String) = apply {
        for (c in s) {
            val b = keys.findKey { it.kind == Kind.SPACE && c == ' ' || it.kind == Kind.CHAR && it.code == c }!!.box
            touch(MotionEvent.ACTION_DOWN, b.centerX(), b.centerY())
            touch(MotionEvent.ACTION_UP, b.centerX(), b.centerY())
            settle()
        }
    }

    fun slide() {
        val b = keys.findKey { it.kind == Kind.SPACE }!!.box
        touch(MotionEvent.ACTION_DOWN, b.centerX(), b.centerY())
        for (i in 1..8) touch(MotionEvent.ACTION_MOVE, b.centerX() - i * b.width() / 16, b.centerY())
        touch(MotionEvent.ACTION_UP, b.centerX() - b.width() / 2, b.centerY())
        settle()
    }

    /** To another page: letters, symbols or the number pad. */
    fun turn(to: Page) = apply {
        val b = keys.findKey { it.kind == Kind.PAGE && it.page == to }!!.box
        touch(MotionEvent.ACTION_DOWN, b.centerX(), b.centerY())
        touch(MotionEvent.ACTION_UP, b.centerX(), b.centerY())
        settle()
    }

    fun has(to: Page) = keys.findKey { it.kind == Kind.PAGE && it.page == to } != null

    fun press(wait: Boolean = true, match: (Key) -> Boolean) {
        val b = keys.findKey(match)!!.box
        touch(MotionEvent.ACTION_DOWN, b.centerX(), b.centerY())
        touch(MotionEvent.ACTION_UP, b.centerX(), b.centerY())
        if (wait) settle()
    }

    fun erase() = press { it.kind == Kind.BACKSPACE }

    /** The same field once more, as after any setText. */
    fun again() {
        val info = EditorInfo()
        connect(info)
        service.onStartInput(info, true)
        service.onStartInputView(info, true)
    }

    /** What an app's own "numbers or letters" button does: the same field, asked for anew. */
    fun become(type: Int) = apply {
        edit.inputType = type
        val info = EditorInfo()
        connect(info)
        service.onStartInput(info, true)
        service.onStartInputView(info, true)
        settle()
    }

    /** The person puts the cursor here, or marks this. */
    fun select(from: Int, to: Int) = apply {
        val (a, b) = edit.selectionStart to edit.selectionEnd
        edit.setSelection(from, to)
        service.onUpdateSelection(a, b, from, to, -1, -1)
        settle()
    }

    val text get() = edit.text.toString()

    /** The layout on the keys. */
    val layout: Int get() = ReflectionHelpers.getField(keys, "layout")

    /** The words in the strip. */
    val offers: List<String> get() = ReflectionHelpers.getField(keys, "candidates")
}
