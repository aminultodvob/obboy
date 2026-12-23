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
import android.view.inputmethod.InputConnection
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
            val c: InputConnection = edit.onCreateInputConnection(info)
            for (f in listOf("mInputConnection", "mStartedInputConnection")) ReflectionHelpers.setField(InputMethodService::class.java, service, f, c)
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            settle()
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
                val b = keys.findKey { if (c == ' ') it.kind == Kind.SPACE else it.kind == Kind.CHAR && it.code == c }!!.box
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
}
