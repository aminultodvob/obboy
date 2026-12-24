package com.obboy.keyboard

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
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

/** Taps drawn key positions on the real view, with the real core, into a real EditText. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = SMALL)
class KeyboardTest {

    private inner class Rig(
        type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        ime: Int = EditorInfo.IME_NULL,
        initial: String = "",
    ) : KeyboardView.Listener {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val edit = EditText(activity).apply {
            inputType = type
            imeOptions = ime
            setText(initial)
            setSelection(initial.length)
        }
        val info = EditorInfo()
        val connection: InputConnection
        val core = Core()
        val editor = Editor { connection }
        val view = KeyboardView(activity, core, this).also {
            it.numberRow = true
            it.slides = true
        }
        var layout = Core.PHONETIC

        init {
            connection = edit.onCreateInputConnection(info)
            activity.setContentView(FrameLayout(activity).apply { addView(edit); addView(view) })
            shadowOf(Looper.getMainLooper()).idle()
            open()
            val m = activity.resources.displayMetrics
            view.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY), 0)
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }

        fun open() {
            editor.begin(edit.selectionStart, edit.selectionEnd)
            core.layout(layout)
            val r = core.field(Fields.kind(info), Fields.isPrivate(info), editor.textBefore(), Fields.capitals(info))!!
            view.startField(r.layout, Fields.kind(info), Fields.action(info), r.capital)
        }

        fun use(l: Int) = apply {
            layout = l
            apply(core.layout(l))
        }

        private fun apply(r: Core.Result?) {
            r ?: return
            editor.apply(r)
            view.update(r.layout, r.capital, r.candidates)
        }

        override fun key(code: Char) = apply(core.key(code))
        override fun text(s: String) = apply(core.text(s))
        override fun space() = apply(core.space())
        override fun enter() = apply(core.enter(true))
        override fun backspace() = apply(core.backspace(editor.hasSelection))
        override fun pick(index: Int) = apply(core.pick(index))
        override fun moveCursor(forward: Boolean): Boolean {
            if (!editor.step(forward) { core.step(it, back = !forward) }) return false
            apply(core.cursorMoved(editor.textBefore()))
            return true
        }
        override fun language(step: Int) { use(Core.beside(layout, step)) }
        override fun menu(choice: Int) { use(choice) }
        override fun nextKeyboard() = Unit
        override fun openEmoji() = Unit
        override fun openClips() = Unit
        override fun openThemes() = Unit
        override fun pasteFresh() = Unit
        override fun closeSearch() = Unit

        fun find(match: (Key) -> Boolean) = view.findKey(match) ?: error("no such key")
        fun of(c: Char) = find { it.kind == Kind.CHAR && it.code == c }
        fun of(k: Kind) = find { it.kind == k }

        fun send(action: Int, vararg at: Pair<Float, Float>, firstId: Int = 0) {
            val now = SystemClock.uptimeMillis()
            val props = Array(at.size) { MotionEvent.PointerProperties().apply { id = firstId + it } }
            val pos = Array(at.size) { MotionEvent.PointerCoords().apply { x = at[it].first; y = at[it].second } }
            val e = MotionEvent.obtain(now, now, action, at.size, props, pos, 0, 0, 1f, 1f, 0, 0, 0, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }

        fun tap(k: Key) {
            val p = k.box.centerX() to k.box.centerY()
            send(MotionEvent.ACTION_DOWN, p)
            send(MotionEvent.ACTION_UP, p)
        }

        fun flick(k: Key) {
            val x = k.box.centerX()
            val y = k.box.centerY()
            val up = y - 30 * activity.resources.displayMetrics.density
            send(MotionEvent.ACTION_DOWN, x to y)
            send(MotionEvent.ACTION_MOVE, x to up)
            send(MotionEvent.ACTION_UP, x to up)
        }

        fun type(s: String) = apply {
            for (c in s) when {
                c == ' ' -> tap(of(Kind.SPACE))
                c.isUpperCase() -> { tap(of(Kind.SHIFT)); tap(of(c.lowercaseChar())) }
                else -> tap(of(c))
            }
        }

        val text get() = edit.text.toString()
        val composing: String get() {
            val a = BaseInputConnection.getComposingSpanStart(edit.text)
            return if (a < 0) "" else text.substring(a, BaseInputConnection.getComposingSpanEnd(edit.text))
        }
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    @Test fun typesAvroByTappingKeys() {
        val r = Rig().type("amar sOnar bangla")
        assertEquals("আমার সোনার বাংলা", r.text)
        assertEquals("বাংলা", r.composing)
    }

    @Test fun everyLetterKeyWritesItsOwnLetter() {
        for (l in listOf(Core.PHONETIC, Core.PROBHAT, Core.ENGLISH)) {
            for (c in 'a'..'z') {
                val want = Core().run { layout(l); key(c)!!.let { it.commit + it.composing } }
                assertEquals("$l $c", want, Rig().use(l).type("$c").text)
            }
        }
    }

    @Test fun capitalsWhereTheFieldAsksForThem() {
        val text = InputType.TYPE_CLASS_TEXT
        fun typed(flag: Int) = Rig(text or flag).use(Core.ENGLISH).type("ana lee. ok").text
        assertEquals("a name", "Ana Lee. Ok", typed(InputType.TYPE_TEXT_FLAG_CAP_WORDS))
        assertEquals("a code", "ANA LEE. OK", typed(InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS))
        assertEquals("Ana lee. Ok", typed(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
        assertEquals("ana lee. ok", typed(0))
        assertEquals("the strongest wins", "Ana Lee. Ok", typed(InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
    }

    /** The strip as a finger meets it: words may change between the touch and the lift. */
    private fun stripTap(before: List<String>, after: List<String>, slide: Float = 0f): String {
        var picked = "nothing"
        val r = Rig()
        var now = before
        val view = KeyboardView(r.activity, r.core, object : KeyboardView.Listener by r {
            override fun pick(index: Int) { picked = now[index] }
            override fun openClips() { picked = "clips" }
            override fun openThemes() { picked = "themes" }
            override fun menu(choice: Int) { picked = "settings" }
        })
        val w = r.activity.resources.displayMetrics.widthPixels
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), 0)
        view.layout(0, 0, w, view.measuredHeight)
        view.update(Core.PHONETIC, false, before)
        // On the last of three words, where the tools for themes and settings are when there are none.
        val x = w * .86f
        fun send(action: Int, x: Float) {
            val t = SystemClock.uptimeMillis()
            MotionEvent.obtain(t, t, action, x, 20f, 0).let { view.dispatchTouchEvent(it); it.recycle() }
        }
        send(MotionEvent.ACTION_DOWN, x)
        now = after
        if (after != before) view.update(Core.PHONETIC, false, after)
        send(MotionEvent.ACTION_UP, x + slide)
        return picked
    }

    @Test fun aTapInTheStripTakesTheWordThatWasTouched() {
        val words = listOf("আমরা", "আমার", "amra")
        assertEquals("amra", stripTap(words, words))
        assertEquals("a finger is never quite still", "amra", stripTap(words, words, slide = 12f))
        assertEquals("it moved, and is still what was touched", "amra", stripTap(words, listOf("amra", "আমরা", "আমার")))
        assertEquals("it went: better nothing than the wrong word", "nothing", stripTap(words, listOf("আমরাও", "আমরাই", "amrao")))
        assertEquals("tools came in its place", "nothing", stripTap(words, emptyList()))
        assertEquals("words came in a tool's place", "nothing", stripTap(emptyList(), words))
        assertEquals("slid off, to take it back", "nothing", stripTap(words, words, slide = -300f))
    }

    @Test fun typesProbhat() {
        // আমি বাংলায় লিখি: v m i, b a L l a z, l i K i
        assertEquals("আমি বাংলা\u09df লিখি", Rig().use(Core.PROBHAT).type("vmi baLlaz liKi").text)
    }

    @Test fun probhatExtraKeys() {
        val r = Rig().use(Core.PROBHAT)
        listOf('k', '[', '/', ']', '<').forEach { r.tap(r.of(it)) }
        listOf('[', ']', '/', '<', ',').forEach { r.flick(r.of(it)) }
        assertEquals("কে্োৃ" + "ৈৌঁঞ?", r.text)
        val h = Rig().use(Core.PROBHAT).type("k")
        h.hold('z')
        h.type("n")
        h.hold('f')
        assertEquals("ক্যনৎ", h.text)
    }

    /** The places people know from the phones they have now. */
    @Test fun probhatKeysAreWherePeopleKnowThem() {
        val r = Rig().use(Core.PROBHAT)
        fun line(y: Char) = "qwertyuiop[]asdfghjklzxcvbnm</".filter { r.of(it).box.top == r.of(y).box.top }.toList().sortedBy { r.of(it).box.left }
        fun label(c: Char) = r.of(c).label.trim('\u00a0')
        assertEquals("দ ূ ী র ট এ ু ি ও প ে ো", line('q').joinToString(" ", transform = ::label))
        assertEquals("া স ড ত গ হ জ ক ল", line('a').joinToString(" ", transform = ::label))
        assertEquals("\u09df শ চ আ ব ন ম ৃ ্", line('z').joinToString(" ", transform = ::label))
        assertTrue(r.view.allLabels().none { '\u25cc' in it })
    }

    @Test fun flickGivesTheSecondLetter() {
        val r = Rig()
        r.flick(r.of('t'))
        r.type("aka")
        assertEquals("টাকা", r.text)
    }

    @Test fun twoThumbsCommitInOrder() {
        val r = Rig().use(Core.ENGLISH)
        val a = r.of('t').box.run { centerX() to centerY() }
        val b = r.of('h').box.run { centerX() to centerY() }
        r.send(MotionEvent.ACTION_DOWN, a)
        r.send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), a, b)
        r.send(MotionEvent.ACTION_POINTER_UP, a, b)
        r.send(MotionEvent.ACTION_UP, b, firstId = 1)
        assertEquals("th", r.text)
    }

    @Test fun shiftHeldWithTheOtherThumb() {
        val r = Rig().use(Core.ENGLISH)
        val s = r.of(Kind.SHIFT).box.run { centerX() to centerY() }
        r.send(MotionEvent.ACTION_DOWN, s)
        for (c in "ab") {
            val k = r.of(c).box.run { centerX() to centerY() }
            r.send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), s, k)
            r.send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), s, k)
        }
        r.send(MotionEvent.ACTION_UP, s)
        r.type("c")
        assertEquals("ABc", r.text)
    }

    private fun Rig.slideSpace(dp: Float) {
        val b = of(Kind.SPACE).box
        val to = b.centerX() + dp * activity.resources.displayMetrics.density
        send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
        send(MotionEvent.ACTION_MOVE, to to b.centerY())
        send(MotionEvent.ACTION_UP, to to b.centerY())
    }

    @Test fun slidingTheSpaceBarChangesTheLayout() {
        val r = Rig().type("ok ")
        r.slideSpace(60f)
        r.type("ok")
        r.slideSpace(-60f)
        r.type("k")
        assertEquals("অক okক", r.text)
        r.slideSpace(-60f)
        r.type("k")
        assertEquals("Probhat comes after Avro", "অক okকক", r.text)
        r.type("q")
        assertEquals("অক okককদ", r.text)
        // A small slip is still a space.
        r.slideSpace(15f)
        assertEquals("অক okককদ ", r.text)
    }

    @Test fun holdingTheSpaceBarMovesTheCursor() {
        val r = Rig().type("porIkkha")
        assertEquals("পরীক্ষা", r.text)
        val b = r.of(Kind.SPACE).box
        val d = r.activity.resources.displayMetrics.density
        r.send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
        idle(400)
        // One letter back is the whole of ক্ষা.
        r.send(MotionEvent.ACTION_MOVE, b.centerX() - 10 * d to b.centerY())
        r.send(MotionEvent.ACTION_UP, b.centerX() - 10 * d to b.centerY())
        r.type("k")
        assertEquals("পরীকক্ষা", r.text)
        // Far to the right stops at the end, and lifting types no space.
        r.send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
        idle(400)
        r.send(MotionEvent.ACTION_MOVE, b.centerX() + 90 * d to b.centerY())
        r.send(MotionEvent.ACTION_UP, b.centerX() + 90 * d to b.centerY())
        r.type("r")
        assertEquals("পরীকক্ষার", r.text)
    }

    @Test fun theExtraLanguageKey() {
        val r = Rig()
        assertEquals(null, r.view.findKey { it.kind == Kind.LANGUAGE })
        r.view.languageKey = true
        for (l in listOf(Core.ENGLISH, Core.PROBHAT, Core.PHONETIC)) {
            r.use(l)
            assertTrue(r.view.findKey { it.kind == Kind.LANGUAGE } != null)
            assertTrue("room for the space bar", r.of(Kind.SPACE).weight >= 2f)
        }
        r.tap(r.of(Kind.LANGUAGE))
        assertEquals(Core.PROBHAT, r.layout)
    }

    @Test fun theHeightFollowsTheSetting() {
        val v = Rig().view
        fun tall(t: Float): Int {
            v.tallness = t
            v.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            return v.measuredHeight
        }
        val usual = tall(1f)
        assertTrue(tall(.8f) < usual)
        assertTrue(tall(1.3f) > usual)
        assertTrue("the app stays visible", tall(1.3f) < v.resources.displayMetrics.heightPixels * .65)
    }

    @Test fun holdingTheFullStop() {
        val r = Rig().use(Core.ENGLISH)
        r.hold('.')
        r.hold('.', slideDp = 40f)
        r.hold('.', slideDp = -40f)
        r.hold('.', slideDp = 40f, upDp = 95f)
        assertEquals(",?!@", r.text)
        val b = Rig()
        b.hold('.')
        b.hold('.', slideDp = -260f, upDp = 95f)
        assertEquals(",.", b.text)
    }

    @Test fun aFlickThatEndsBeforeAnyMoveIsReported() {
        val r = Rig()
        val b = r.of('t').box
        r.send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
        r.send(MotionEvent.ACTION_UP, b.centerX() to b.centerY() - 40 * r.activity.resources.displayMetrics.density)
        r.type("aka")
        assertEquals("টাকা", r.text)
    }

    private fun Rig.hold(c: Char, slideDp: Float = 0f, upDp: Float = 0f) {
        val b = of(c).box
        send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
        idle(400)
        val d = activity.resources.displayMetrics.density
        val to = b.centerX() + slideDp * d to b.centerY() - upDp * d
        send(MotionEvent.ACTION_MOVE, to)
        send(MotionEvent.ACTION_UP, to)
    }

    @Test fun longPressTypesTheSymbolAndASlidePicksAConjunct() {
        val r = Rig()
        r.hold('a')
        r.hold('g', slideDp = 48f)
        // At the right edge the menu opens to the left.
        r.hold('l')
        r.hold('p', slideDp = -48f)
        // A symbol ends the word before it. A conjunct is part of its word.
        assertEquals("@গ্র)প্র", r.text)
    }

    @Test fun numberRowFollowsTheLayoutAndFlicksToTheOther() {
        val b = Rig().type("15.5")
        b.flick(b.of('7'))
        assertEquals("১৫.৫7", b.text)
        val e = Rig().use(Core.ENGLISH).type("15.5")
        e.flick(e.of('7'))
        assertEquals("15.5৭", e.text)
    }

    @Test fun numberRowCanBeTurnedOff() {
        val r = Rig()
        r.view.numberRow = false
        r.open()
        assertEquals(null, r.view.findKey { it.code == '7' })
    }

    @Test fun backspaceRepeatsWhileHeld() {
        val r = Rig(initial = "আমার সোনার বাংলা")
        val k = r.of(Kind.BACKSPACE).box.run { centerX() to centerY() }
        r.send(MotionEvent.ACTION_DOWN, k)
        idle(3000)
        r.send(MotionEvent.ACTION_UP, k)
        assertEquals("", r.text)
        idle(1000)
    }

    @Test fun gapsAndEdgesStillType() {
        val r = Rig().use(Core.ENGLISH)
        val a = r.of('a')
        r.send(MotionEvent.ACTION_DOWN, 1f to a.box.centerY())
        r.send(MotionEvent.ACTION_UP, 1f to a.box.centerY())
        assertEquals("a", r.text)
    }

    @Test fun ourOwnEchoesAreNotCursorMoves() {
        val e = Editor { null }
        val c = Core()
        e.begin(0, 0)
        val fake = Rig()
        val editor = Editor { fake.connection }.apply { begin(0, 0) }
        editor.apply(c.key('k')!!)
        editor.apply(c.key('a')!!)
        editor.apply(c.key('k')!!)
        // Late reports: 0 to 1, 1 to 2, 2 to 3.
        assertTrue(!editor.selectionChanged(0, 0, 1, 1))
        assertTrue(!editor.selectionChanged(1, 1, 2, 2))
        assertTrue(!editor.selectionChanged(2, 2, 3, 3))
        assertTrue("late news of a moment that has passed", !editor.selectionChanged(3, 3, 1, 1))
        fake.connection.setSelection(1, 1)
        assertTrue("a real move back", editor.selectionChanged(3, 3, 1, 1))
        fake.connection.setSelection(0, 3)
        fake.connection.commitText("", 1)
        assertTrue("an app clearing its field", editor.selectionChanged(1, 1, 0, 0))
    }

    @Test fun secretFieldsNeverCompose() {
        val r = Rig(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        r.type("ami")
        assertEquals("ami", r.text)
        assertEquals("", r.composing)
        assertTrue(Fields.isPrivate(r.info))
    }

    @Test fun numberFieldGetsAsciiDigits() {
        val r = Rig(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        r.type("15.5")
        assertEquals("15.5", r.text)
    }

    @Test fun englishCapitals() {
        val r = Rig(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES).use(Core.ENGLISH)
        listOf('h', 'i').forEach { r.tap(r.of(it)) }
        repeat(2) { r.tap(r.of(Kind.SPACE)) }
        r.tap(r.of('o'))
        assertEquals("Hi. O", r.text)
    }

    @Test fun fastTypingAcrossAFieldChange() {
        val r = Rig().type("am")
        r.edit.setText("")
        r.open()
        r.type("ki")
        assertEquals("কি", r.text)
    }

    // ---- Pictures ----

    private fun clipboardView(): View {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        var now = 3_000_000_000L + SystemClock.uptimeMillis()
        val store = ClipStore(activity) { now }
        listOf("https://obboy.example/post/42", "01700-000000", "মিটিং বিকাল ৪টায়, অফিসে। দেরি করবেন না।", "ধন্যবাদ ভাই, পেয়েছি", "আমার সোনার বাংলা, আমি তোমায় ভালোবাসি। চিরদিন তোমার আকাশ, তোমার বাতাস, আমার প্রাণে বাজায় বাঁশি")
            .forEach { now += 1000; store.add(copy(it, now)) }
        store.pin(store.all[1])
        val v = ClipView(activity, Themes.current(activity), store, NoHost)
        val m = activity.resources.displayMetrics
        activity.setContentView(FrameLayout(activity).apply { addView(v, FrameLayout.LayoutParams(m.widthPixels, (m.heightPixels * .47f).toInt())) })
        v.refresh()
        shadowOf(Looper.getMainLooper()).idle()
        return v
    }

    private fun shots(size: String) {
        val text = InputType.TYPE_CLASS_TEXT
        for (night in listOf("notnight", "night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            val views = mapOf(
                "phonetic" to Rig().type("bangl").view,
                "start" to Rig().view,
                "hints" to Rig().type("bangl").apply { view.living = true; view.update(layout, false, emptyList()) }.view,
                "probhat" to Rig(text, EditorInfo.IME_ACTION_SEND).use(Core.PROBHAT).view,
                "english" to Rig(text, EditorInfo.IME_ACTION_SEARCH).use(Core.ENGLISH).view,
                "symbols" to Rig().apply { tap(of(Kind.PAGE)) }.view,
                "more" to Rig().apply { tap(of(Kind.PAGE)); tap(of(Kind.PAGE)) }.view,
                "email" to Rig(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, EditorInfo.IME_ACTION_NEXT).view,
                "number" to Rig(InputType.TYPE_CLASS_NUMBER, EditorInfo.IME_ACTION_DONE).view,
                "flick" to Rig().apply {
                    val b = of('t').box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    send(MotionEvent.ACTION_MOVE, b.centerX() to b.top - b.height())
                }.view,
                "hold" to Rig().use(Core.PROBHAT).apply {
                    val b = of('/').box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    idle(400)
                }.view,
                "conjuncts" to Rig().apply {
                    val b = of('n').box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    idle(400)
                }.view,
                "stop" to Rig().apply {
                    val b = of('.').box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    idle(400)
                }.view,
                "stop-english" to Rig().use(Core.ENGLISH).apply {
                    val b = of('.').box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    idle(400)
                }.view,
                "slide" to Rig().apply {
                    val b = of(Kind.SPACE).box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    send(MotionEvent.ACTION_MOVE, b.centerX() + 24 * activity.resources.displayMetrics.density to b.centerY())
                }.view,
                "steer" to Rig().apply {
                    val b = of(Kind.SPACE).box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    idle(400)
                }.view,
                "chip" to Rig().apply { view.fresh = KeyboardView.Fresh("লিখিতের মানসিক দক্ষতা অংশের জন্যও একই ধাঁচে একটা বই") }.view,
                "menu" to Rig().apply {
                    view.languageKey = true
                    use(Core.PHONETIC)
                    view.startField(Core.PHONETIC, Core.TEXT, KeyboardView.Action.SEND, false)
                    view.setLanguageMenu(listOf("অভ্র", "প্রভাত", "English", "সেটিংস"))
                    val b = of(Kind.LANGUAGE).box
                    send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
                    idle(400)
                }.view,
            )
            val e = EmojiRig()
            val searching = Rig()
            var hits = emptyList<Emoji>()
            EmojiStore.search(listOf("হাসি")) { hits = it }
            for (i in 0..100) if (hits.isEmpty()) { Thread.sleep(20); idle(1) }
            searching.view.search = KeyboardView.Search("হাসি", hits)
            for ((name, v) in views + mapOf("emoji" to e.view, "search" to searching.view, "clips" to clipboardView())) {
                save("$size-$night-$name", v)
            }
        }
    }

    private class EmojiRig : EmojiView.Listener {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val picked = ArrayList<String>()
        val view = EmojiView(activity, Themes.current(activity), this)

        init {
            val m = activity.resources.displayMetrics
            val size = FrameLayout.LayoutParams(m.widthPixels, (m.heightPixels * .47f).toInt())
            activity.setContentView(FrameLayout(activity).apply { addView(view, size) })
            loaded()
            shadowOf(Looper.getMainLooper()).idle()
            view.open()
        }

        override fun emoji(s: String) { picked += s }
        override fun searchEmoji() = Unit

        fun touch(action: Int, x: Float, y: Float) {
            val now = SystemClock.uptimeMillis()
            MotionEvent.obtain(now, now, action, x, y, 0).run { view.dispatchTouchEvent(this); recycle() }
        }

        fun tap(at: Pair<Float, Float>) {
            touch(MotionEvent.ACTION_DOWN, at.first, at.second)
            touch(MotionEvent.ACTION_UP, at.first, at.second)
        }
    }

    @Test fun thePanelIsAsTallAsTheKeysAndNoMore() {
        val context = Robolectric.buildActivity(Activity::class.java).setup().get()
        val panel = panel(context)
        val screen = context.resources.displayMetrics.heightPixels
        panel.openDrawer(Drawer.Part.EMOJI)
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen, View.MeasureSpec.AT_MOST),
        )
        assertTrue("${panel.measuredHeight} of $screen", panel.measuredHeight in 1..screen / 2)
        assertEquals(panel.measuredHeight, panel.drawer.measuredHeight)
    }

    private fun panel(context: Activity) =
        Panel(context, ClipStore(context), NoHost) { KeyboardView(context, Core(), Rig0, it) }

    @Test fun calmThemesShowOnlyTheLetters() {
        val context = Robolectric.buildActivity(Activity::class.java).setup().get()
        fun signs(p: Palette, layout: Int, choice: Int = 0) = KeyboardView(context, Core().apply { layout(layout) }, Rig0, p).run {
            signs = choice
            startField(layout, Core.TEXT, KeyboardView.Action.SEND, false)
            ('a'..'z').map { c -> findKey { it.code == c }!!.hint }.count { it.isNotEmpty() }
        }
        val calm = Themes.CALM.first()
        val other = Themes.LIGHTS.first()
        assertEquals(0, signs(calm, Core.PHONETIC))
        // All but x, c and v offer a symbol.
        assertEquals(23, signs(calm, Core.PHONETIC, 1))
        assertEquals(23, signs(other, Core.PHONETIC))
        assertEquals(0, signs(other, Core.ENGLISH, 2))
        // Half of Probhat's letters are the second ones, so they stay.
        assertEquals(26, signs(calm, Core.PROBHAT))
        assertEquals(26, signs(other, Core.PROBHAT, 2))
        // Holding still offers what the corner no longer shows.
        val r = Rig()
        r.view.signs = 2
        r.hold('a')
        assertEquals("@", r.text)
    }

    @Test @Config(qualifiers = LARGE) fun picturesOfCalmThemes() {
        for (p in Themes.CALM) {
            Themes.choose(RuntimeEnvironment.getApplication(), p)
            save("calm-${p.id}", Rig().type("bangl").apply { view.update(layout, false, listOf("বাংলা", "বাংলাদেশ", "বাংলার"), false) }.view)
            save("calm-${p.id}-probhat", Rig().use(Core.PROBHAT).view)
            val r = Rig()
            val b = r.of('n').box
            r.send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
            idle(400)
            save("calm-${p.id}-hold", r.view)
        }
        for (i in 0..1) {
            Themes.choose(RuntimeEnvironment.getApplication(), Themes.CALM[i])
            save("calm-home-$i", Robolectric.buildActivity(MainActivity::class.java).setup().get().window.decorView)
            save("calm-gallery-$i", Robolectric.buildActivity(ThemesActivity::class.java).setup().get().window.decorView)
        }
    }

    @Test fun changingClothesKeepsWhatIsOpen() {
        val context = Robolectric.buildActivity(Activity::class.java).setup().get()
        val panel = panel(context)
        context.setContentView(FrameLayout(context).apply { addView(panel) })
        shadowOf(Looper.getMainLooper()).idle()
        panel.show(Panel.Layer.THEMES)
        for (p in Themes.ALL) {
            panel.dress(p)
            shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS)
            assertEquals(p, panel.palette)
            assertEquals(View.VISIBLE, panel.themes.visibility)
            assertEquals(View.INVISIBLE, panel.keys.visibility)
            assertEquals("the old look has gone", 2, panel.childCount)
        }
    }

    @Test @Config(qualifiers = "+night") fun aNewPhoneAtNightWearsKohl() {
        assertEquals("kohl", Themes.current(RuntimeEnvironment.getApplication()).id)
        save("home-new-night", Robolectric.buildActivity(MainActivity::class.java).setup().get().window.decorView)
    }

    @Test fun aNewPhoneByDayWearsMuslin() {
        assertEquals("muslin", Themes.current(RuntimeEnvironment.getApplication()).id)
        save("home-new-day", Robolectric.buildActivity(MainActivity::class.java).setup().get().window.decorView)
    }

    @Test fun aChosenThemeShowsAtOnceAndBothAreRemembered() {
        val context = RuntimeEnvironment.getApplication()
        fun named(id: String) = Themes.ALL.first { it.id == id }
        assertEquals("muslin", Themes.current(context).id)
        Themes.choose(context, named("lily"))
        assertEquals("lily", Themes.current(context).id)
        assertTrue(Prefs(context).autoTheme)
        // A dark one by day: it shows, so the keyboard stops following the phone.
        Themes.choose(context, named("jamdani"))
        assertEquals("jamdani", Themes.current(context).id)
        assertTrue(!Prefs(context).autoTheme)
        Themes.follow(context, true)
        assertEquals("lily", Themes.current(context).id)
        RuntimeEnvironment.setQualifiers("+night")
        assertEquals("jamdani", Themes.current(context).id)
        Themes.follow(context, false)
        RuntimeEnvironment.setQualifiers("+notnight")
        assertEquals("nothing changes when it stops following", "jamdani", Themes.current(context).id)
    }

    /** Measured on the painted keys, wherever on the ground they lie. */
    @Test @Config(qualifiers = LARGE) fun picturesOfThemes() {
        for (p in Themes.ALL) {
            Themes.choose(RuntimeEnvironment.getApplication(), p)
            val typing = Rig().type("bangl")
            val b = typing.of('g').box
            typing.send(MotionEvent.ACTION_DOWN, b.centerX() to b.centerY())
            save("theme-${p.id}", typing.view)
            save("theme-${p.id}-start", Rig().view)
            Prefs(RuntimeEnvironment.getApplication()).keyShapes = false
            save("theme-${p.id}-bare", Rig().view)
            Prefs(RuntimeEnvironment.getApplication()).keyShapes = true
        }
        val context = Robolectric.buildActivity(Activity::class.java).setup().get()
        for (id in listOf("moonlight", "dusk")) {
            Themes.choose(context, Themes.ALL.first { it.id == id })
            val panel = panel(context)
            context.setContentView(FrameLayout(context).apply { addView(panel) })
            panel.show(Panel.Layer.THEMES)
            shadowOf(Looper.getMainLooper()).idle()
            save("themes-$id", panel)
        }
    }

    private fun save(name: String, v: View) {
        shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS)
        keep(name, v)
    }

    private fun copy(s: String, at: Long, secret: Boolean = false) = ClipData.newPlainText("", s).apply {
        description.extras = PersistableBundle().apply { putBoolean(ClipStore.SENSITIVE, secret) }
        ReflectionHelpers.setField(description, "mTimeStamp", at)
    }

    @Test fun clipsStayForADayAndPinsForGood() {
        var now = 1_000_000_000L
        val context = RuntimeEnvironment.getApplication()
        val s = ClipStore(context) { now }
        s.load()
        settle()
        assertTrue(s.add(copy("one", now)))
        now += 1000
        assertTrue(s.add(copy("two", now)))
        assertEquals("two", s.fresh()!!.text)
        now += 1000
        assertTrue("secrets are never kept", !s.add(copy("pa55word", now, secret = true)))
        assertEquals(listOf("two", "one"), s.all.map { it.text })
        s.pin(s.all.last())
        assertEquals("pins come first", listOf("one", "two"), s.all.map { it.text })
        s.used(s.all.last())
        assertEquals(null, s.fresh())

        now += ClipStore.KEEP - 5000
        assertEquals(2, s.all.size)
        // Survives a restart of the keyboard.
        settle()
        val later = ClipStore(context) { now }
        later.load()
        settle()
        assertEquals(listOf("one", "two"), later.all.map { it.text })
        now += 10_000
        assertEquals("a day is over", listOf("one"), later.all.map { it.text })
        settle()
        assertTrue("gone from the disk too", "two" !in java.io.File(context.filesDir, "clips.json").readText())
    }

    @Test fun aRemovedClipStaysAwayAndTheSameTextIsNotListedTwice() {
        var now = 2_000_000_000L
        val s = ClipStore(RuntimeEnvironment.getApplication()) { now }
        val first = copy("one", now)
        s.add(first)
        s.remove(s.all.first())
        assertTrue(!s.add(first))
        now += 5
        s.add(copy("a", now)); now += 5
        s.add(copy("b", now)); now += 5
        s.add(copy("a", now))
        assertEquals(listOf("a", "b"), s.all.map { it.text })
        now -= 60_000
        assertTrue("the clock was set back", s.add(copy("c", now)))
    }

    @Test fun pastingLongTextWhileComposing() {
        val r = Rig().type("ami")
        val long = "অনেক লেখা ".repeat(2000)
        r.editor.paste(long)
        r.core.cursorMoved(r.editor.textBefore())
        r.type("ki")
        assertEquals("আমি" + long + "কি", r.text)
    }

    /** Gives the disk thread time, then runs what it posted. */
    private fun settle() = repeat(10) {
        ClipStore.settle()
        Thread.sleep(20)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun emojiTapHoldAndScroll() {
        val r = EmojiRig()
        val d = r.activity.resources.displayMetrics.density
        assertTrue("${EmojiStore.groups.map { it.size }}", EmojiStore.groups.size == 9)
        r.tap(r.view.find("😀")!!)
        assertEquals(listOf("😀"), r.picked)
        // The second tab is people. Hold a waving hand for its skin tones, slide to the third.
        r.tap(r.view.tab(r.activity.resources.getStringArray(R.array.emoji_groups)[2])!!)
        val hand = r.view.find("👋")!!
        r.touch(MotionEvent.ACTION_DOWN, hand.first, hand.second)
        idle(400)
        r.touch(MotionEvent.ACTION_UP, hand.first, hand.second)
        assertEquals("👋", r.picked.last())
        // A drag scrolls and types nothing.
        r.touch(MotionEvent.ACTION_DOWN, 100f, 180 * d)
        r.touch(MotionEvent.ACTION_MOVE, 100f, 120 * d)
        r.touch(MotionEvent.ACTION_UP, 100f, 60 * d)
        assertEquals(2, r.picked.size)
    }

    @Test @Config(qualifiers = LARGE) fun picturesOfSettings() {
        for ((look, theme) in listOf("bn-notnight" to "autumn", "night" to "new_moon", "en-night" to "dusk", "en-notnight" to "moonlight")) {
            RuntimeEnvironment.setQualifiers("+$look")
            Themes.choose(RuntimeEnvironment.getApplication(), Themes.ALL.first { it.id == theme })
            val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            save("home-$look", home.window.decorView)
            turnOn()
            save("home-$look-on", Robolectric.buildActivity(MainActivity::class.java).setup().get().window.decorView)
            for (part in SettingsActivity.Part.entries) {
                val ask = Intent(home, SettingsActivity::class.java).putExtra(SettingsActivity.PART, part.ordinal)
                if (part == SettingsActivity.Part.CLIPS) listOf("01700-000000", "মিটিং বিকাল ৪টায়, অফিসে। দেরি করবেন না।").forEach { ClipStore.of(home).add(copy(it, System.currentTimeMillis())) }
                val window = Robolectric.buildActivity(SettingsActivity::class.java, ask).setup().get().window
                save("settings-$look-${part.name.lowercase()}", window.decorView)
                if (part != SettingsActivity.Part.KEYS) continue
                val page = window.decorView.findViewById<ViewGroup>(R.id.page).getChildAt(0)
                page.background = Skin(Themes.current(page.context), 2f).drawable()
                save("settings-$look-all", page)
            }
        }
    }

    private fun turnOn() {
        val app = RuntimeEnvironment.getApplication()
        val name = android.content.ComponentName(app, ObboyService::class.java)
        val method = android.view.inputmethod.InputMethodInfo(name.packageName, name.className, "Obboy", null)
        shadowOf(app.getSystemService(android.view.inputmethod.InputMethodManager::class.java)).setEnabledInputMethodInfoList(listOf(method))
        android.provider.Settings.Secure.putString(app.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD, name.flattenToShortString())
    }

    @Test fun picturesSmall() = shots("small")

    @Test @Config(qualifiers = LARGE) fun picturesLarge() = shots("large")

    @Test @Config(qualifiers = WIDE) fun picturesLandscape() = shots("landscape")

    @Test @Config(qualifiers = LARGE) fun typesOnALargeScreen() = typesAvroByTappingKeys()

    @Test fun twoQuickCapitalsDoNotLockShift() {
        assertEquals("ABc", Rig().use(Core.ENGLISH).type("ABc").text)
    }

    @Test fun doubleTapLocksShift() {
        val r = Rig().use(Core.ENGLISH)
        repeat(2) { r.tap(r.of(Kind.SHIFT)) }
        listOf('a', 'b').forEach { r.tap(r.of(it)) }
        r.tap(r.of(Kind.SHIFT))
        r.type("c")
        assertEquals("ABc", r.text)
    }
}

/** Its own class, so it gets its own process: a native library loads once per process. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26], qualifiers = SMALL)
class OldestAndroidTest {
    @Test fun loadsAndTypes() {
        val c = Core()
        "kSh".forEach(c::key)
        assertEquals("ক্ষ ", c.space()!!.commit)
    }
}

/** Waits for the emoji thread. */
private fun loaded() {
    EmojiStore.load { }
    for (i in 0..1500) {
        if (EmojiStore.groups.isNotEmpty()) return
        Thread.sleep(20)
        shadowOf(Looper.getMainLooper()).idle()
    }
}

internal object NoHost : Panel.Host {
    override fun paste(c: Clip) = Unit
    override fun closeSheet() = Unit
    override fun backspace() = Unit
    override fun choose(p: Palette) = Unit
    override fun follow(on: Boolean) = Unit
    override fun makeTheme() = Unit
    override fun resize(percent: Int, settled: Boolean) = Unit
    override fun emoji(s: String) = Unit
    override fun face(s: String) = Unit
    override fun searchEmoji() = Unit
    override fun takesPictures(moving: Boolean) = true
    override fun wordsHere() = ""
    override fun picture(what: Thing, moving: Boolean, share: Boolean, done: () -> Unit) = done()
    override fun writeWords(moving: Boolean) = Unit
    override fun bringPictures(moving: Boolean) = Unit
    override fun leaveWords() = Unit
    override fun wordsReady() = Unit
    override fun wordsTouched() = Unit
    override fun use(t: ToolsView.Tool) = Unit
    override fun isOn(t: ToolsView.Tool) = when (t) {
        ToolsView.Tool.NUMBERS, ToolsView.Tool.CORRECTS -> true
        ToolsView.Tool.HAND, ToolsView.Tool.SHOTS -> false
        else -> null
    }
    override fun isHere(t: ToolsView.Tool) = true
    override fun go(way: EditView.Way, marking: Boolean) = Unit
    override fun edit(deed: EditView.Deed) = Unit
}

internal object Rig0 : KeyboardView.Listener {
    override fun key(code: Char) = Unit
    override fun text(s: String) = Unit
    override fun space() = Unit
    override fun enter() = Unit
    override fun backspace() = Unit
    override fun pick(index: Int) = Unit
    override fun language(step: Int) = Unit
    override fun moveCursor(forward: Boolean) = false
    override fun openEmoji() = Unit
    override fun openClips() = Unit
    override fun openThemes() = Unit
    override fun pasteFresh() = Unit
    override fun closeSearch() = Unit
    override fun menu(choice: Int) = Unit
    override fun nextKeyboard() = Unit
}

private const val SMALL = "w360dp-h640dp-xhdpi"
internal const val LARGE = "w412dp-h915dp-xxhdpi"
private const val WIDE = "w640dp-h360dp-land-xhdpi"
