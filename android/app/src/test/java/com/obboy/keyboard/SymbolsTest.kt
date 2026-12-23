package com.obboy.keyboard

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/** The two symbol pages, key for key where the owner asked for them. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class SymbolsTest {
    private inner class Rig(layout: Int, numberRow: Boolean = true, field: Int = Core.TEXT) : KeyboardView.Listener by Rig0 {
        var typed = ""
        private val core = Core().apply { layout(layout) }
        private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = KeyboardView(activity, core, this).apply {
            activity.setContentView(this)
            this.numberRow = numberRow
            slides = true
            startField(layout, field, KeyboardView.Action.SEND, false)
            measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), 0)
            layout(0, 0, measuredWidth, measuredHeight)
        }

        override fun text(s: String) { typed += s }
        override fun key(code: Char) { typed += "<$code>" }

        private fun touch(action: Int, x: Float, y: Float) {
            val t = SystemClock.uptimeMillis()
            MotionEvent.obtain(t, t, action, x, y, 0).let { view.dispatchTouchEvent(it); it.recycle() }
            shadowOf(Looper.getMainLooper()).idle()
        }

        fun press(k: Key, hold: Long = 0, flick: Boolean = false): String {
            typed = ""
            val (x, y) = k.box.centerX() to k.box.centerY()
            val end = if (flick) y - k.box.height() else y
            touch(MotionEvent.ACTION_DOWN, x, y)
            if (hold > 0) shadowOf(Looper.getMainLooper()).idleFor(hold, TimeUnit.MILLISECONDS)
            if (flick) touch(MotionEvent.ACTION_MOVE, x, end)
            touch(MotionEvent.ACTION_UP, x, end)
            return typed
        }

        fun turn(to: Page) = apply { view.findKey { it.kind == Kind.PAGE && it.page == to }?.let { press(it) } }

        val rows: List<List<Key>>
            get() {
                val all = ArrayList<Key>()
                view.findKey { all += it; false }
                return all.groupBy { it.box.top }.values.toList()
            }
        val shown get() = rows.map { r -> r.joinToString(" ") { if (it.kind == Kind.CHAR) name(it.label) else it.kind.name } }
        val corners get() = rows.map { r -> r.filter { it.hint.isNotEmpty() }.joinToString(" ") { name(it.label) + it.hint.trim('\u00a0') } }
    }

    private fun name(s: String) = when (s) { "\u200c" -> "SPLIT"; "\t" -> "TAB"; else -> s }

    private fun save(name: String, v: View) {
        val dir = File(System.getProperty("shots")!!).apply { mkdirs() }
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val second = "@ # ৳ % & * - + ( )"
    private val third = "PAGE ! \" ' : ; / ? BACKSPACE"
    private val last = "PAGE , SPACE . ENTER"

    @Test fun everyKeyIsWhereItWasAskedFor() {
        for (layout in listOf(Core.PHONETIC, Core.PROBHAT, Core.ENGLISH)) for (row in listOf(true, false)) {
            val r = Rig(layout, row).turn(Page.SYMBOLS)
            val digits = if (layout == Core.ENGLISH) "1 2 3 4 5 6 7 8 9 0" else "১ ২ ৩ ৪ ৫ ৬ ৭ ৮ ৯ ০"
            assertEquals("$layout", listOf(digits, second, third, last), r.shown)
            assertEquals("৳$ *★ -_ (< )>", r.corners[1])
            assertEquals(":ঃ", r.corners[2])
            assertEquals("", r.corners[3])
            if (row) save("symbols-$layout", r.view)
            r.turn(Page.MORE)
            assertEquals(
                listOf("~ ` | ঽ √ π ÷ × { }", "TAB £ $ ℅ ^ ° _ = [ ]", "PAGE SPLIT ® © ™ \\ < > BACKSPACE", last), r.shown,
            )
            assertEquals(listOf("ঽ৺ πΠ", "^→ °• =≠", "SPLITর\u200d্য", ""), r.corners)
            if (row) save("symbols-more-$layout", r.view)
        }
    }

    @Test fun everyKeyTypesWhatItShows() {
        val r = Rig(Core.ENGLISH).turn(Page.SYMBOLS)
        for (page in listOf(Page.SYMBOLS, Page.MORE)) {
            r.turn(page)
            for (k in r.rows.flatten().filter { it.kind == Kind.CHAR }) {
                val c = k.label
                assertEquals(c, r.press(k).removeSurrounding("<", ">").ifEmpty { "<>" })
                if (k.hint.isEmpty()) continue
                val second = k.hint.trim('\u00a0')
                assertEquals("flick on $c", second, r.press(k, flick = true))
                assertEquals("hold on $c", second, r.press(k, hold = 600))
            }
        }
    }

    /** ^ and ` belong to Avro's own rules: ^ writes a chandrabindu. */
    @Test fun avroKeepsItsTwoSigns() {
        val r = Rig(Core.PHONETIC).turn(Page.SYMBOLS).turn(Page.MORE)
        for (c in "^`") assertEquals("<$c>", r.press(r.view.findKey { it.code == c }!!))
        assertEquals("→", r.press(r.view.findKey { it.code == '^' }!!, flick = true))
    }

    /** No Bangla in a password, and nothing in it that cannot be seen. */
    @Test fun passwordsGetNothingBanglaOrInvisible() {
        val r = Rig(Core.ENGLISH, field = Core.PASSWORD)
        for (page in listOf(Page.SYMBOLS, Page.MORE)) {
            r.turn(page)
            for (k in r.rows.flatten().filter { it.kind == Kind.CHAR }) {
                val all = k.label + k.hint + k.hold.filter { k.code != '.' }.joinToString("")
                assertEquals(all, "", all.filter { it in '\u0964'..'\u09ff' || it in '\u200b'..'\u200d' || it == '\t' })
            }
        }
    }

    @Test @Config(qualifiers = "+night") fun picturesAtNight() {
        val r = Rig(Core.PHONETIC).turn(Page.SYMBOLS)
        save("symbols-night", r.view)
        save("symbols-more-night", r.turn(Page.MORE).view)
    }
}
