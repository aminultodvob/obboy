package com.obboy.keyboard

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.inputmethodservice.InputMethodService
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.util.concurrent.TimeUnit

/** The person's own layout in address bars too, and autocorrect that can be turned off from the keys. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class EverywhereTest {
    private val prefs get() = Prefs(RuntimeEnvironment.getApplication())
    private val bar = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    private val mail = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
    private val password = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

    /** The real service and its real keys, on a field like the one an app has. */
    private inner class Rig {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val service: ObboyService = Robolectric.buildService(ObboyService::class.java).create().get()
        val panel = service.onCreateInputView() as Panel
        val keys get() = panel.keys
        lateinit var edit: EditText

        init {
            activity.setContentView(FrameLayout(activity).apply { addView(panel) })
        }

        fun open(type: Int, options: Int = EditorInfo.IME_ACTION_GO) = apply {
            edit = EditText(activity).apply { inputType = type; imeOptions = options }
            val info = EditorInfo()
            connect(info)
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            settle()
        }

        /** Keys and actions that reached the app. */
        val sent = ArrayList<String>()

        /** As Android does it: once the app sets its text, the connection of before does nothing any more. */
        private inner class Line(info: EditorInfo) : android.view.inputmethod.InputConnectionWrapper(edit.onCreateInputConnection(info), false) {
            var cut = false
            override fun sendKeyEvent(e: android.view.KeyEvent) = !cut && super.sendKeyEvent(e).also { if (e.action == 0) sent += "key ${e.keyCode}" }
            override fun performEditorAction(id: Int) = !cut && super.performEditorAction(id).also { sent += "action $id" }
            override fun commitText(t: CharSequence?, at: Int) = !cut && super.commitText(t, at)
            override fun setComposingText(t: CharSequence?, at: Int) = !cut && super.setComposingText(t, at)
            override fun setComposingRegion(a: Int, b: Int) = !cut && super.setComposingRegion(a, b)
            override fun finishComposingText() = !cut && super.finishComposingText()
            override fun deleteSurroundingText(a: Int, b: Int) = !cut && super.deleteSurroundingText(a, b)
            override fun setSelection(a: Int, b: Int) = !cut && super.setSelection(a, b)
            override fun getTextBeforeCursor(n: Int, f: Int) = if (cut || mute) null else super.getTextBeforeCursor(n, f).also { if (n > 0) read++ }
            override fun getTextAfterCursor(n: Int, f: Int) = if (cut || mute) null else super.getTextAfterCursor(n, f).also { if (n > 0) read++ }
            override fun getExtractedText(r: android.view.inputmethod.ExtractedTextRequest?, f: Int) = if (cut || mute) null else super.getExtractedText(r, f).also { read++ }
        }

        private var line: Line? = null

        /** An app that never says what is in its field. */
        var mute = false

        /** How often the text was looked at. */
        var read = 0

        fun cut() {
            line?.cut = true
        }

        private fun connect(info: EditorInfo) {
            val c = Line(info)
            line = c
            for (f in listOf("mInputConnection", "mStartedInputConnection")) ReflectionHelpers.setField(InputMethodService::class.java, service, f, c)
        }

        fun settle() = repeat(3) {
            Words.settle()
            shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
        }

        private fun touch(action: Int, x: Float, y: Float) {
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
    }

    private fun save(name: String, v: View) {
        val dir = File(System.getProperty("shots")!!).apply { mkdirs() }
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aBrowsersAddressBarTakesAvro() {
        prefs.layout = Core.PHONETIC
        val r = Rig().open(bar).type("amra")
        save("bar-avro", r.panel)
        assertEquals("আমরা ", r.type(" ").text)
        r.slide()
        assertTrue("a slide changes it: ${prefs.layout}", prefs.layout != Core.PHONETIC)
        prefs.layout = Core.ENGLISH
        r.open(bar)
        save("bar-english", r.panel)
        assertEquals("addresses stay as typed", "teh ", r.type("teh ").text)
        assertTrue("with their keys", r.keys.findKey { it.code == '/' } != null)
    }

    @Test fun emailBeginsInEnglishAndCanBeChanged() {
        prefs.layout = Core.PHONETIC
        val r = Rig().open(mail)
        assertEquals("ami", r.type("ami").text)
        val slides = generateSequence { r.slide() }.take(3).count { r.keys.findKey { k -> k.kind == Kind.EMOJI } != null }
        assertTrue("Bangla came by", slides > 0)
        assertEquals("only for that field", Core.PHONETIC, prefs.layout)
        r.open(password)
        r.slide()
        assertEquals("never in a password", "ami", r.type("ami").text.trim())
        assertEquals(Core.PHONETIC, prefs.layout)
    }

    @Test fun autocorrectIsOneTapAway() {
        prefs.layout = Core.PHONETIC
        val r = Rig().open(InputType.TYPE_CLASS_TEXT)
        save("auto-on", r.panel)
        assertEquals(true, r.keys.corrects)
        r.service.autocorrect()
        save("auto-said", r.panel)
        assertFalse(prefs.smart)
        assertEquals("আম্রা ", r.type("amra ").text)
        r.settle()
        r.open(InputType.TYPE_CLASS_TEXT)
        repeat(8) { r.settle() }
        save("auto-off", r.panel)
        r.service.autocorrect()
        assertEquals("আমরা ", r.type("amra ").text)
        prefs.layout = Core.ENGLISH
        assertEquals("the ", r.open(InputType.TYPE_CLASS_TEXT).type("teh ").text)
        r.service.autocorrect()
        assertEquals("teh ", r.open(InputType.TYPE_CLASS_TEXT).type("teh ").text)
        r.open(password)
        assertEquals("nothing to turn on or off", null, r.keys.corrects)
    }

    private val phone = InputType.TYPE_CLASS_PHONE
    private val plain = InputType.TYPE_CLASS_TEXT

    /** A search box that asks for a number and takes a name: nobody may be stuck on the number pad. */
    @Test fun namesInANumberField() {
        prefs.layout = Core.PHONETIC
        val r = Rig().open(phone, EditorInfo.IME_ACTION_SEARCH)
        // This box takes everything, as WhatsApp's does.
        r.edit.keyListener = null
        r.edit.filters = emptyArray()
        save("pad", r.panel)
        r.type("017 ")
        r.turn(Page.LETTERS)
        save("pad-letters", r.panel)
        r.type("amra ").type("17")
        r.turn(Page.PAD).type("5+")
        assertEquals("017 আমরা 175+", r.text)
        r.turn(Page.SYMBOLS)
        save("pad-symbols", r.panel)
        r.turn(Page.PAD).type("6").turn(Page.SYMBOLS).turn(Page.LETTERS)
        r.slide()
        assertEquals("the choice stays", Core.PROBHAT, prefs.layout)
        assertTrue(r.has(Page.PAD))
        // The next number field begins with numbers again, and leads to the same letters.
        r.open(phone)
        assertTrue(r.has(Page.LETTERS))
        r.turn(Page.LETTERS)
        assertEquals("ক", r.keys.findKey { it.code == 'k' }!!.label)
    }

    /** Every kind of number field has the way out, but not a PIN. */
    @Test fun everyNumberFieldLeadsToLetters() {
        val r = Rig()
        for (t in listOf(phone, InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME)) {
            for (l in listOf(Core.PHONETIC, Core.PROBHAT, Core.ENGLISH)) {
                prefs.layout = l
                r.open(t).turn(Page.LETTERS).turn(Page.PAD).turn(Page.SYMBOLS).turn(Page.MORE).turn(Page.SYMBOLS).turn(Page.LETTERS)
                assertTrue(r.has(Page.PAD))
                assertEquals(l, prefs.layout)
            }
        }
        r.open(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        assertFalse(r.has(Page.LETTERS))
        r.type("12")
        assertEquals("12", r.text)
    }

    /** The app's own button turns the box from numbers into text and back. */
    @Test fun theAppTurnsTheFieldAround() {
        prefs.layout = Core.PHONETIC
        val r = Rig().open(phone)
        r.become(plain).type("amra ")
        assertEquals("আমরা ", r.text)
        r.become(phone)
        assertTrue(r.has(Page.LETTERS))
        r.turn(Page.LETTERS).become(phone)
        assertTrue("the same field keeps its letters", r.has(Page.PAD))
        // English was for the address. The message is still in Avro.
        r.become(mail).become(plain)
        assertEquals(Core.PHONETIC, prefs.layout)
        r.type("ami")
        assertTrue(r.text.endsWith("আমি"))
    }

    /** Some apps start the same field again after every letter. The symbols must not run away. */
    @Test fun theSamePageAfterARestart() {
        prefs.layout = Core.ENGLISH
        val r = Rig().open(plain).turn(Page.SYMBOLS)
        r.type("1").become(plain).type("2").become(plain).type("%")
        assertEquals("12%", r.text)
        r.become(mail)
        assertTrue("another kind of field begins with letters", r.has(Page.SYMBOLS))
        r.become(plain).turn(Page.SYMBOLS).open(plain)
        assertTrue("and so does another field", r.has(Page.SYMBOLS))
    }

    /** The box starts again after every letter, as Android does itself whenever an app sets the text anew. */
    private fun Rig.restless(told: Boolean = false) = apply {
        edit.addTextChangedListener(object : android.text.TextWatcher {
            private var mine = false
            private var cursor = 0
            private var from = 0
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                if (!mine) cursor = a + c
            }
            override fun afterTextChanged(s: android.text.Editable) {
                if (mine) return
                mine = true
                // In our own app the keyboard hears of the cursor while it is still writing.
                if (told) service.onUpdateSelection(from, from, cursor, cursor, -1, -1)
                from = cursor
                edit.setText(s.toString())
                cut()
                edit.setSelection(cursor)
                mine = false
                val to = cursor
                android.os.Handler(Looper.getMainLooper()).post {
                    // Android 11 tells of the cursor at the start and back again before it starts the field anew.
                    if (told) for ((a, b) in listOf(to to 0, 0 to to)) service.onUpdateSelection(a, a, b, b, -1, -1)
                    again()
                }
            }
        })
    }

    @Test fun avroWhereTheAppSetsTheTextAnew() = listOf(false, true).forEach { told ->
        prefs.layout = Core.PHONETIC
        val r = Rig().open(plain).restless(told)
        r.type("amar sonar ")
        assertEquals("আমার সোনার ", r.text)
        r.type("bangl")
        r.erase()
        r.type("la ")
        assertEquals("আমার সোনার বাংলা ", r.text)
        // Bringing back what was typed before a correction, in one change too.
        r.type("amra ")
        r.erase()
        assertEquals("আমার সোনার বাংলা আম্রা", r.text)
        repeat(4) { r.erase() }
        // The app empties the box while a word is still open, as after sending.
        r.type("ami")
        r.edit.setText("")
        r.settle()
        r.type("k ")
        assertEquals("ক ", r.text)
    }

    @Test fun capsLockStaysWhenTheAppStartsTheFieldAgain() {
        prefs.layout = Core.ENGLISH
        val r = Rig().open(plain)
        // Quick enough to be a double tap.
        repeat(2) { r.press(wait = false) { it.kind == Kind.SHIFT } }
        r.become(plain)
        r.press { it.code == 'o' }
        r.become(plain)
        r.press { it.code == 'k' }
        assertEquals("OK", r.text)
    }

    /** Enter in a box of one line that names no action: a new line would be lost there, and the app waits for the key. */
    @Test fun enterReachesTheApp() {
        prefs.layout = Core.ENGLISH
        val r = Rig().open(plain, EditorInfo.IME_ACTION_NONE)
        r.type("a")
        r.press { it.kind == Kind.ENTER }
        assertEquals("a", r.text)
        assertEquals(listOf("key 66"), r.sent)
        // Of many lines: a line.
        r.open(plain or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_NONE).type("a")
        r.press { it.kind == Kind.ENTER }
        assertEquals("a\n", r.text)
        // An app may name an action of its own.
        r.open(plain)
        r.edit.setImeActionLabel("Go!", 77)
        r.become(plain)
        r.press { it.kind == Kind.ENTER }
        assertEquals("action 77", r.sent.last())
    }

    /** "No suggestions" is about dictionaries. Loose Avro still needs its words, but nothing is learnt or corrected in English. */
    @Test fun looseAvroWhereAnAppWantsNoSuggestions() {
        prefs.layout = Core.PHONETIC
        val quiet = plain or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val r = Rig().open(quiet).type("amra taka ")
        assertEquals("আমরা টাকা ", r.text)
        prefs.layout = Core.ENGLISH
        r.open(quiet).type("teh ")
        assertEquals("teh ", r.text)
        assertEquals("nothing to switch", null, r.keys.corrects)
        r.open(bar)
        assertEquals("nor here", null, r.keys.corrects)
        r.slide()
        assertEquals("but here", true, r.keys.corrects)
        r.open(plain)
        assertEquals(true, r.keys.corrects)
    }

    /** Whatever is typed, a box that keeps starting again ends with the same text as a quiet one. */
    @Test fun aRestlessBoxGetsTheSameText() {
        for ((layout, letters) in listOf(Core.PHONETIC to "amrkonishbt.,", Core.PROBHAT to "amrkoiSh/.".lowercase(), Core.ENGLISH to "teohiandm.,")) {
            prefs.layout = layout
            val dice = java.util.Random(layout + 5L)
            val calm = Rig().open(plain)
            val restless = Rig().open(plain).restless(told = layout != Core.PROBHAT)
            repeat(60) {
                val n = dice.nextInt(letters.length + 6)
                val where = dice.nextInt(calm.text.length + 1)
                for (r in listOf(calm, restless)) when {
                    n < letters.length -> r.type(letters[n].toString())
                    n < letters.length + 3 -> r.type(" ")
                    n < letters.length + 5 -> r.erase()
                    else -> r.select(where, where)
                }
                assertEquals("$layout, step $it", calm.text, restless.text)
            }
        }
    }

    /** Every button in the strip has its own place, on the narrowest phone too. */
    @Test @Config(qualifiers = "w320dp-h533dp-xhdpi") fun theStripFitsANarrowPhone() {
        prefs.layout = Core.PHONETIC
        val r = Rig().open(plain)
        r.keys.hears = true
        r.keys.showSwitcher(true)
        r.settle()
        val at = r.keys.toolPlaces()
        assertTrue("$at", at.size >= 7)
        for ((a, b) in at.zipWithNext()) assertTrue("$at", b - a >= 80)
        assertTrue(at.first() >= 40 && at.last() <= r.keys.width - 40)
        save("strip-narrow", r.panel)
    }

    /** The flick on a digit is for the digits the key itself does not write. */
    @Test fun theOtherKindOfDigit() {
        for ((digits, layout, other) in listOf(
            Triple(0, Core.PHONETIC, '1'), Triple(0, Core.ENGLISH, '১'),
            Triple(1, Core.ENGLISH, '1'), Triple(2, Core.PHONETIC, '১'), Triple(2, Core.PROBHAT, '১'),
        )) {
            prefs.digits = digits
            prefs.layout = layout
            val key = Rig().open(plain).keys.findKey { it.code == '1' }!!
            assertEquals("$digits $layout", other, key.up)
            assertEquals("$digits $layout", listOf(other.toString()), key.hold)
            assertTrue("$digits $layout", key.label != other.toString())
        }
    }

    /** Whatever a key can write in a password, by a tap, a flick or a hold. */
    @Test fun noBanglaInAPassword() {
        prefs.layout = Core.PHONETIC
        for (digits in 0..2) for (page in listOf(Page.LETTERS, Page.SYMBOLS, Page.MORE)) {
            for (k in Layouts.build(Core.ENGLISH, page, Core.PASSWORD, true, banglaDigits = digits == 1).flatten()) {
                val all = k.hold + listOfNotNull(k.upText) + k.up.toString() + k.code.toString()
                assertTrue("$page $all", all.none { w -> w.any { it in '\u0980'..'\u09ff' || it == '।' || it == '\u200c' || it == '\u200d' } })
            }
        }
    }

    /** The same over a selection, and after putting the cursor somewhere else. */
    @Test fun writingOverASelectionInARestlessBox() {
        prefs.layout = Core.PHONETIC
        val ends = listOf(false, true).map { restless ->
            val r = Rig().open(plain)
            if (restless) r.restless(told = true)
            r.type("amar sonar bangla ").select(0, 4).type("k").type("i ")
            val one = r.text
            r.select(one.length, one.length).type("ma").select(2, 2).type("o").erase()
            listOf(one, r.text)
        }
        assertTrue("${ends[0]}", ends[0][0].startsWith("কি"))
        assertEquals(ends[0], ends[1])
    }

    @Test fun aPasswordIsNeverRead() {
        prefs.layout = Core.PHONETIC
        for (type in listOf(password, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)) {
            val r = Rig().open(type).type("12").select(1, 1).type("3").become(type).type("4").select(0, 2)
            r.erase()
            r.select(0, 0).type("5")
            assertEquals("$type ${r.text}", 0, r.read)
        }
    }

    /** Games and terminals may never say what is in the field. The cursor still ends a word. */
    @Test fun aFieldThatNeverAnswers() {
        prefs.layout = Core.PHONETIC
        val r = Rig().apply { mute = true }.open(plain).type("ami ").type("ka").select(0, 0).type("k ")
        assertEquals("ক আমি কা", r.text)
    }
}
