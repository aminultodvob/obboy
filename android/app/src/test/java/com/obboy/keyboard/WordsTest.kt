package com.obboy.keyboard

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.text.InputType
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Suggestions from the shipped word files, through the second thread, into a real EditText. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class WordsTest {
    private inner class Rig(type: Int = InputType.TYPE_CLASS_TEXT, ime: Int = 0, val layout: Int = Core.PHONETIC, smart: Boolean = true) {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val edit = EditText(activity).apply { inputType = type; imeOptions = ime }
        val info = EditorInfo()
        val connection: InputConnection
        val core = Core()
        val editor = Editor { connection }
        var strip = emptyList<String>()
        var next = false
        val words = Words(activity, core, ::apply)

        init {
            connection = edit.onCreateInputConnection(info)
            activity.setContentView(FrameLayout(activity).apply { addView(edit) })
            words.load()
            editor.begin(0, 0)
            core.assist(Fields.wantsWords(info), smart = smart, learn = true)
            core.layout(layout)
            core.field(Fields.kind(info), Fields.isPrivate(info), "")
            settle()
        }

        fun apply(r: Core.Result?) {
            r ?: return
            editor.apply(r)
            if (r.work) words.ask()
            strip = r.candidates
            next = r.next
        }

        fun settle() = apply {
            repeat(3) {
                Words.settle()
                shadowOf(Looper.getMainLooper()).idle()
            }
        }

        fun type(s: String) = apply {
            for (c in s) {
                apply(if (c == ' ') core.space() else core.key(c))
                settle()
            }
        }

        val text get() = edit.text.toString()
    }

    @Test fun offersAndTakesTheBestWord() {
        val r = Rig().type("amra")
        assertEquals("আম্রা", r.text)
        assertEquals("আমরা", r.strip[0])
        assertTrue("আম্রা" in r.strip && "amra" in r.strip)
        assertEquals("আমরা ", r.type(" ").text)
        assertTrue(r.next && r.strip.isNotEmpty())
        r.type("apni")
        r.apply(r.core.pick(r.strip.indexOf("apni")))
        assertEquals("আমরা apni ", r.text)
        assertEquals("the ", Rig(layout = Core.ENGLISH).type("teh ").text)
    }

    /** Whoever does what a lesson says must be told it is right. */
    @Test fun everyLessonCanBeDone() {
        val bad = ArrayList<String>()
        for (layout in listOf(Core.PHONETIC, Core.PROBHAT)) for (smart in listOf(true, false)) for (lesson in Lessons.of(layout)) for (line in lesson.lines) {
            val r = Rig(layout = layout, smart = smart)
            for ((i, t) in line.withIndex()) {
                val before = r.text
                r.type(t.keys + " ")
                if (Lessons.done(line, r.text) != i + 1) bad += "$layout smart=$smart ${t.keys}: ${t.word}, got ${r.text.removePrefix(before)}"
            }
        }
        assertEquals("", bad.joinToString("\n"))
    }

    @Test fun learnsKeepsAndForgets() {
        val a = Rig()
        repeat(3) { a.type("jhonTu ") }
        a.words.save()
        Words.settle()
        val file = File(a.activity.filesDir, "words")
        assertTrue(file.length() > 0)
        val b = Rig().type("jhontu")
        assertEquals("learnt words come back", "ঝন্টু", b.strip[0])
        Words.forget(b.activity)
        Words.settle()
        assertFalse(file.exists())
        assertTrue("ঝন্টু" != Rig().type("jhontu").strip[0])
        b.words.save()
        Words.settle()
        assertFalse("nothing comes back after forgetting", file.exists() && "ঝন্টু" in file.readText())
    }

    @Test fun nothingWherePrivacyOrTheAppSaysNo() {
        val text = InputType.TYPE_CLASS_TEXT
        for ((type, ime) in listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD to 0,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD to 0,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD to 0,
            text to EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS to 0,
            text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS to 0,
        )) {
            for (layout in listOf(Core.PHONETIC, Core.ENGLISH)) {
                val r = Rig(type, ime, layout).type("amra ")
                assertFalse("$type $ime", "আমরা" in r.strip || r.next)
                assertFalse("$type $ime ${r.text}", "আমরা" in r.text)
                assertEquals(null, Core.save(r.core.worker))
            }
        }
    }

    @Test @Config(qualifiers = LARGE) fun picturesOfSuggestions() {
        val sheet = listOf("amra" to Core.PHONETIC, "apni kemon " to Core.PHONETIC, "bishshobidyaloy" to Core.PHONETIC, "becaus" to Core.ENGLISH)
        for ((i, s) in sheet.withIndex()) {
            val r = Rig(layout = s.second).type(s.first)
            Themes.choose(r.activity, Themes.ALL[listOf(0, 8, 2, 10)[i]])
            val v = KeyboardView(r.activity, r.core, Rig0, Themes.current(r.activity))
            v.numberRow = false
            v.startField(s.second, Core.TEXT, KeyboardView.Action.SEND, false)
            v.measure(View.MeasureSpec.makeMeasureSpec(r.activity.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY), 0)
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            v.update(s.second, false, r.strip, r.next)
            shadowOf(Looper.getMainLooper()).idle()
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            val file = File(System.getProperty("shots")!!, "words-$i.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
