package com.obboy.keyboard

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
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
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.io.File
import java.util.Random
import java.util.concurrent.TimeUnit

/** Conjuncts, wiping, one hand, forgiving targets, TalkBack and voice, on the real view and core. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class FeelTest {
    private inner class Rig(initial: String = "", start: Int = Core.PHONETIC) : KeyboardView.Listener, Voice.Host {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val edit = EditText(activity).apply { setText(initial); setSelection(initial.length) }
        val connection: InputConnection = edit.onCreateInputConnection(EditorInfo())
        val core = Core()
        val editor = Editor { connection }
        val speech = Voice(activity, this)
        var state = Voice.State.OFF
        var side = 0
        val view = KeyboardView(activity, core, this).also { it.numberRow = true; it.slides = true }
        val d = activity.resources.displayMetrics.density
        val text get() = edit.text.toString()

        init {
            activity.setContentView(FrameLayout(activity).apply { addView(edit); addView(view) })
            shadowOf(Looper.getMainLooper()).idle()
            editor.begin(edit.selectionStart, edit.selectionEnd)
            core.layout(start)
            core.field(Core.TEXT, false, editor.textBefore())
            view.startField(start, Core.TEXT, KeyboardView.Action.SEND, false)
            lay()
        }

        fun lay() {
            view.measure(View.MeasureSpec.makeMeasureSpec(activity.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY), 0)
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }

        private fun apply(r: Core.Result?) {
            r ?: return
            editor.apply(r)
            view.update(r.layout, false, r.candidates, r.next)
        }

        private var marking = false
        override fun key(code: Char) = apply(core.key(code))
        override fun text(s: String) = apply(core.text(s))
        override fun space() = apply(core.space())
        override fun enter() = Unit
        override fun backspace() = apply(core.backspace(editor.hasSelection))
        override fun pick(index: Int) = apply(core.pick(index))
        override fun moveCursor(forward: Boolean) = false
        override fun language(step: Int) = Unit
        override fun openEmoji() = Unit
        override fun openClips() = Unit
        override fun openThemes() = Unit
        override fun pasteFresh() = Unit
        override fun closeSearch() = Unit
        override fun menu(choice: Int) = Unit
        override fun nextKeyboard() = Unit
        override fun hand(which: Int) {
            side = which
            view.hand = which
        }
        override fun mark(words: Int): Boolean {
            if (!marking) apply(core.restore())
            marking = true
            return editor.mark { core.words(it, words) }
        }
        override fun wipe() {
            marking = false
            editor.endMark()
            if (editor.hasSelection) apply(core.backspace(true))
            apply(core.cursorMoved(editor.textBefore(), editor.after()))
        }
        override fun voice() = if (speech.on) speech.stop() else speech.start("bn-BD")
        override fun heard(words: String, done: Boolean) = apply(core.heard(words, done))
        override fun voice(state: Voice.State, level: Float) {
            this.state = state
            view.hear(state, level)
        }

        fun of(c: Char) = view.findKey { it.kind == Kind.CHAR && it.code == c }!!
        fun of(k: Kind) = view.findKey { it.kind == k }!!

        fun send(action: Int, x: Float, y: Float) {
            val now = SystemClock.uptimeMillis()
            MotionEvent.obtain(now, now, action, x, y, 0).run { view.dispatchTouchEvent(this); recycle() }
        }

        fun tap(x: Float, y: Float) {
            send(MotionEvent.ACTION_DOWN, x, y)
            send(MotionEvent.ACTION_UP, x, y)
        }

        fun type(s: String) = apply {
            for (c in s) of(c).box.let { tap(it.centerX(), it.centerY()) }
        }

        fun hold(c: Char, slide: Float) {
            val b = of(c).box
            send(MotionEvent.ACTION_DOWN, b.centerX(), b.centerY())
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS)
            send(MotionEvent.ACTION_MOVE, b.centerX() + slide * d, b.centerY())
            send(MotionEvent.ACTION_UP, b.centerX() + slide * d, b.centerY())
        }
    }

    @Test fun aHeldConjunctIsPartOfTheWord() {
        // In Avro the menu opens to the left of k, in Probhat there is room to its right.
        val r = Rig().type("r")
        r.hold('k', slide = -48f)
        r.type("a")
        assertEquals("রক্ষা", r.text)
        val p = Rig(start = Core.PROBHAT).type("r")
        p.hold('k', slide = 48f)
        p.type("a")
        assertEquals("রক্ষা", p.text)
    }

    @Test fun slidingFromBackspaceWipesWords() {
        for (last in listOf("", "ki")) {
            val r = Rig("আমার সোনার বাংলা ").type(last)
            val all = r.text
            val b = r.of(Kind.BACKSPACE).box
            val step = Feel.wipe.usual * r.d
            val y = b.centerY()
            fun at(n: Float) = b.centerX() - step * n
            // There and back leaves everything as it was, the first letter too.
            r.send(MotionEvent.ACTION_DOWN, at(0f), y)
            r.send(MotionEvent.ACTION_MOVE, at(2.5f), y)
            assertEquals(all, r.text)
            assertTrue(r.edit.selectionEnd > r.edit.selectionStart)
            r.send(MotionEvent.ACTION_MOVE, at(.2f), y)
            r.send(MotionEvent.ACTION_UP, at(.2f), y)
            assertEquals(all, r.text)
            assertEquals(all.length, r.edit.selectionEnd)
            assertEquals(all.length, r.edit.selectionStart)
            // Two words go.
            r.send(MotionEvent.ACTION_DOWN, at(0f), y)
            r.send(MotionEvent.ACTION_MOVE, at(1.5f), y)
            r.send(MotionEvent.ACTION_MOVE, at(2.5f), y)
            r.send(MotionEvent.ACTION_UP, at(2.5f), y)
            assertEquals(if (last.isEmpty()) "আমার " else "আমার সোনার ", r.text)
            r.type("k")
            assertTrue(r.text.endsWith(" ক"))
        }
    }

    @Test fun oneHandKeepsEveryKeyAndLeavesRoom() {
        val r = Rig()
        val wide = r.of('q').box.width()
        r.hand(2)
        assertTrue(r.of('q').box.left > r.view.width * .15f && r.of('q').box.width() < wide)
        r.type("ami")
        assertEquals("আমি", r.text)
        // The lower button moves the keys over, the upper one makes them wide again.
        val low = r.of('z').box.centerY()
        r.tap(20f, low)
        assertEquals(1, r.side)
        r.tap(r.view.width - 20f, r.of('1').box.centerY())
        assertEquals(0, r.side)
        assertEquals(wide, r.of('q').box.width(), .1f)
        assertEquals("আমি", r.text)
    }

    /**
     * Taps scattered around the middle of each key, as thumbs do. The likely letter must help, and
     * never for a tap near the middle of a key.
     */
    @Test fun forgivingTargetsHelp() {
        val bangla = File("../../testdata/golden_casual.tsv").readLines().filter { it.isNotBlank() && it[0] != '#' }
            .map { it.substringBefore('\t') }.filter { w -> w.all { it in 'a'..'z' } }
        val english = "the keyboard should feel like it knows what you want to say before you say it and never get in the way of a quick reply".split(' ')
        val all = ArrayList<String>()
        for ((layout, words) in listOf(Core.PHONETIC to bangla, Core.ENGLISH to english)) {
            val r = Rig(start = layout)
            fun right(likely: Int, scatter: Float): Double {
                Feel.likely.now = likely
                val dice = Random(7)
                var good = 0
                var n = 0
                repeat(6) {
                    for (w in words) {
                        r.core.field(Core.TEXT, false, "")
                        for (c in w) {
                            val b = r.of(c).hit
                            val x = b.centerX() + dice.nextGaussian().toFloat() * scatter * r.d
                            val y = b.centerY() + dice.nextGaussian().toFloat() * scatter * r.d
                            if (r.view.aim(x, y)?.code == c) good++
                            n++
                            r.core.key(c)
                        }
                    }
                }
                return good * 100.0 / n
            }
            for (scatter in listOf(7f, 9f, 11f, 13f)) {
                val before = right(0, scatter)
                val after = right(Feel.likely.usual, scatter)
                all += "layout $layout scatter $scatter dp: %.1f%% -> %.1f%%".format(before, after)
                // Careful taps have nothing to gain, and must lose next to nothing.
                assertTrue(all.last(), if (scatter < 8f) after > before - .5 else after > before)
            }
            Feel.likely.now = Feel.likely.usual
            for (k in ('a'..'z').map(r::of)) for (dx in listOf(-.25f, 0f, .25f)) for (dy in listOf(-.25f, .25f)) {
                assertEquals(k.code, r.view.aim(k.hit.centerX() + dx * k.hit.width(), k.hit.centerY() + dy * k.hit.height())?.code)
            }
        }
        File(System.getProperty("shots")!!).mkdirs()
        File(System.getProperty("shots")!!, "taps.txt").writeText(all.joinToString("\n") + "\n")
    }

    @Test fun talkBackReadsAndTypes() {
        val r = Rig()
        val nodes = r.view.accessibilityNodeProvider!!
        fun all(): Map<String, Int> = (0..200).mapNotNull { id -> nodes.createAccessibilityNodeInfo(id)?.let { it.contentDescription.toString() to id } }.toMap()
        fun press(name: String) = nodes.performAction(all()[name] ?: error("$name in ${all().keys}"), AccessibilityNodeInfo.ACTION_CLICK, null)
        press("k, ক")
        press("h, খ")
        assertEquals("খ", r.text)
        press("a, আ-কার")
        assertEquals("খা", r.text)
        press(r.activity.getString(R.string.erase))
        assertEquals("খ", r.text)
        assertTrue(nodes.createAccessibilityNodeInfo(all()["খ"]!!) != null)
        // What a held key offers is there without holding.
        val k = nodes.createAccessibilityNodeInfo(all()["g, গ"]!!)!!
        val conjunct = k.actionList.first { it.label == "ঙ্গ" }
        nodes.performAction(all()["g, গ"]!!, conjunct.id, null)
        assertEquals("খঙ্গ", r.text)
        val host = nodes.createAccessibilityNodeInfo(View.NO_ID)!!
        assertTrue(host.childCount > 30)
    }

    // ---- Voice ----

    private fun giveThePhoneEars() {
        val app = RuntimeEnvironment.getApplication()
        val name = ComponentName("com.google.example", "Speech")
        shadowOf(app.packageManager).run {
            addServiceIfNotPresent(name)
            addIntentFilterForService(name, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
    }

    private fun words(s: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(s)) }
    private fun ear() = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)

    @Test fun speechIsWrittenAsItIsHeard() {
        giveThePhoneEars()
        val r = Rig("আমি").apply { voice() }
        idle()
        assertTrue(r.speech.on)
        assertEquals("bn-BD", ear().lastRecognizerIntent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("nothing the person wrote goes along", null, ear().lastRecognizerIntent.extras!!.keySet().firstOrNull { k ->
            ear().lastRecognizerIntent.extras!!.getString(k)?.contains("আমি") == true
        })
        ear().triggerOnReadyForSpeech(Bundle())
        assertEquals(Voice.State.LISTENING, r.state)
        ear().triggerOnPartialResults(words("ভালো"))
        assertEquals("আমি ভালো", r.text)
        ear().triggerOnPartialResults(words("ভালো আছি"))
        ear().triggerOnResults(words("ভালো আছি"))
        assertEquals("আমি ভালো আছি ", r.text)
        // It goes on by itself after a pause, until nothing is said.
        idle()
        assertTrue(r.speech.on)
        ear().triggerOnPartialResults(words("তুমি"))
        r.voice()
        assertEquals("আমি ভালো আছি তুমি ", r.text)
        assertFalse(r.speech.on)
        assertEquals(Voice.State.OFF, r.state)
    }

    @Test fun silenceAndTroubleEndTheListening() {
        giveThePhoneEars()
        for ((error, state) in listOf(
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT to Voice.State.SILENT,
            SpeechRecognizer.ERROR_NETWORK to Voice.State.OFFLINE,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to Voice.State.NOT_ALLOWED,
        )) {
            val r = Rig("আমি").apply { voice() }
            idle()
            ear().triggerOnError(error)
            // Refused by one service, the other is asked too.
            if (state == Voice.State.NOT_ALLOWED) { idle(); ear().triggerOnError(error) }
            assertEquals(state, r.state)
            assertFalse(r.speech.on)
            assertEquals("আমি", r.text)
        }
        // A service that does not know Bangla: the next one is asked, and then none is left.
        val r = Rig().apply { voice() }
        idle()
        ear().triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        assertTrue(r.speech.on)
        idle()
        ear().triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        assertEquals(Voice.State.NO_LANGUAGE, r.state)
    }

    @Test fun aBrokenServiceIsPassedOver() {
        giveThePhoneEars()
        for (error in listOf(SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, SpeechRecognizer.ERROR_SERVER_DISCONNECTED)) {
            val r = Rig().apply { voice() }
            idle()
            val first = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
            repeat(3) { if (ShadowSpeechRecognizer.getLatestSpeechRecognizer() === first) { ear().triggerOnError(error); idle() } }
            assertTrue("still listening after $error", r.speech.on)
            assertTrue(ShadowSpeechRecognizer.getLatestSpeechRecognizer() !== first)
            ear().triggerOnReadyForSpeech(Bundle())
            ear().triggerOnResults(words("হ্যাঁ"))
            assertEquals("হ্যাঁ ", r.text)
            r.voice()
            Voice.forget()
        }
    }

    // ---- Pictures ----

    @Test @Config(qualifiers = "w412dp-h915dp-xxhdpi") fun pictures() {
        fun shot(name: String, theme: Int, act: Rig.() -> Unit) {
            val r = Rig()
            Themes.choose(r.activity, Themes.ALL[theme])
            val v = KeyboardView(r.activity, r.core, r, Themes.current(r.activity))
            v.numberRow = true
            v.slides = true
            v.hears = true
            v.startField(Core.PHONETIC, Core.TEXT, KeyboardView.Action.SEND, false)
            fun lay() {
                v.measure(View.MeasureSpec.makeMeasureSpec(r.activity.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY), 0)
                v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            }
            r.activity.setContentView(FrameLayout(r.activity).apply { addView(v) })
            shadowOf(Looper.getMainLooper()).idle()
            lay()
            shown = v
            r.act()
            lay()
            save(name, v)
        }
        shot("feel-tools", 0) {}
        shot("feel-chip", 2) { shown.fresh = "মিটিং বিকাল ৪টায়" }
        shot("feel-guess", 10) { shown.update(Core.PHONETIC, false, listOf("করে", "হয়", "আছেন"), true) }
        shot("feel-voice", 3) { shown.hear(Voice.State.LISTENING, 0f); shown.hear(Voice.State.LISTENING, .9f) }
        shot("feel-voice-trouble", 8) { shown.hear(Voice.State.SILENT, 0f) }
        shot("feel-hand", 11) { shown.hand = 2 }
        shot("feel-conjuncts", 1) {
            val b = shown.findKey { it.code == 'k' }!!.box
            val now = SystemClock.uptimeMillis()
            shown.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, b.centerX(), b.centerY(), 0))
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS)
            shown.dispatchTouchEvent(MotionEvent.obtain(now, now + 400, MotionEvent.ACTION_MOVE, b.centerX() + 48 * d, b.centerY(), 0))
        }
        val a = Robolectric.buildActivity(VoiceActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        save("feel-permission", a.window.decorView)
    }

    private lateinit var shown: KeyboardView

    private fun save(name: String, v: View) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val f = File(System.getProperty("shots")!!, "$name.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
